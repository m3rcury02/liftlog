package io.github.m3rcury02.liftlog.sync

import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import io.github.m3rcury02.liftlog.data.SyncRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Whether and how the log is kept in Google Drive. */
data class SyncState(
    /** The signed-in address; null when not signed in. */
    val account: String? = null,
    /** Epoch ms of the last sync that worked. */
    val lastSync: Long? = null,
    val busy: Boolean = false,
    /** Why the last try didn't work. */
    val problem: SyncProblem? = null,
) {
    /** The user believes there's a backup, and there may not be one. Being offline for a while is normal. */
    fun needsAttention(now: Long): Boolean =
        account != null && !busy && problem != null &&
            (problem !in PASSING || lastSync == null || now - lastSync > PATIENCE_MS)

    private companion object {
        val PASSING = setOf(SyncProblem.OFFLINE, SyncProblem.OTHER)
        const val PATIENCE_MS = 3 * 24 * 60 * 60 * 1000L
    }
}

/**
 * Backup and sync through the user's own Google Drive (DECISIONS P87): optional, off until they
 * sign in, and never in the way of logging or the rest timer.
 *
 * A sync reads every copy in the folder, merges them with the phone ([SyncRepository]), adds the
 * outcome as a new file and only then deletes the ones it read. Two phones doing this at once
 * leave two files, which the next sync merges: no upload can overwrite another.
 */
class SyncManager(
    private val context: Context,
    private val repository: () -> SyncRepository,
    val google: GoogleAccess,
    private val drive: DriveFolder = GoogleDriveFolder(),
    private val clock: () -> Long = System::currentTimeMillis,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val prefs = context.getSharedPreferences("sync", Context.MODE_PRIVATE)
    private val lock = Mutex()
    private val now = MutableStateFlow(SyncState(prefs.getString(ACCOUNT, null), prefs.getLong(LAST_SYNC, 0).takeIf { it > 0 }))
    val state: StateFlow<SyncState> = now.asStateFlow()

    /** The app was opened: look for what another phone logged, unless that was just done. */
    fun opened() {
        val s = state.value
        if (s.account == null) return
        if (s.problem != null || s.lastSync == null || clock() - s.lastSync !in 0..FRESH_MS) syncNow()
    }

    /** The app was left: upload soon, also if the app is closed or the phone is offline now. */
    fun left() {
        if (state.value.account != null) SyncJob.schedule(context)
    }

    fun syncNow(): Job = scope.launch { sync() }

    /** What the user did on Google's screen, or that no screen was needed. Signs in and syncs. */
    fun signIn(access: Access): Job =
        scope.launch {
            when (access) {
                is Access.Granted -> signedIn(access.token)
                is Access.Failed -> now.update { it.copy(problem = access.problem) }
                Access.Cancelled, is Access.Ask -> Unit
            }
        }

    fun answer(data: Intent?): Job = signIn(google.answer(data))

    private suspend fun signedIn(token: String) {
        val ok =
            working {
                val account = drive.account(token)
                // What was synced with one account says nothing about another one.
                if (prefs.getString(LAST_ACCOUNT, null) != account) repository().forget()
                prefs.edit {
                    putString(ACCOUNT, account)
                    putString(LAST_ACCOUNT, account)
                    remove(LAST_SYNC)
                }
                now.update { it.copy(account = account, lastSync = null) }
            }
        if (ok) sync()
    }

    /** Stop syncing on this phone. The log stays here and in Google Drive. */
    fun signOut() {
        SyncJob.cancel(context)
        prefs.edit {
            remove(ACCOUNT)
            remove(LAST_SYNC)
        }
        now.value = SyncState()
    }

    /** Delete everything Restbell has in Google Drive, and sign out so it isn't made again. */
    fun deleteCopy(): Job =
        scope.launch {
            working {
                withToken { t -> drive.list(t).forEach { drive.delete(t, it) } }
                repository().forget()
                prefs.edit { remove(LAST_ACCOUNT) }
                // Before the next sync gets its turn, or that one would put the copy back.
                signOut()
            }
        }

    /** Returns false when it's worth trying again later. */
    suspend fun sync(): Boolean {
        val ok =
            working {
                // Asked here and not before: it may have waited behind a deletion that signed out.
                if (state.value.account == null) return@working
                withToken(::exchange)
                val t = clock()
                // Signed out meanwhile: don't leave a trace of it.
                if (state.value.account != null) {
                    prefs.edit { putLong(LAST_SYNC, t) }
                    now.update { it.copy(lastSync = t) }
                }
            }
        if (state.value.account == null) {
            now.value = SyncState()
            return true
        }
        return ok || state.value.problem !in setOf(SyncProblem.OFFLINE, SyncProblem.OTHER)
    }

    private suspend fun exchange(token: String) {
        var tries = 0
        while (true) {
            val ids = drive.list(token)
            val files = ids.map { drive.read(token, it) }
            // Another phone replaced a file between the two calls: look again.
            if (files.any { it == null } && ++tries < 3) continue
            val copies = files.filterNotNull().map(::read)
            val doc = repository().merge(copies, clock())
            val nothingYet = ids.isEmpty() && doc.plans.isEmpty() && doc.log.isEmpty()
            if (nothingYet || (ids.size == 1 && copies.singleOrNull() == doc)) return
            val content = pack(doc)
            // Never replace a good copy with one that can't be read back.
            if (read(content) != doc) throw SyncException(SyncProblem.OTHER, "the new copy doesn't read back")
            drive.add(token, content)
            ids.forEach { drive.delete(token, it) }
            return
        }
    }

    private suspend fun withToken(use: suspend (String) -> Unit) {
        val token = token()
        try {
            use(token)
        } catch (_: TokenExpired) {
            google.drop(token)
            try {
                use(token())
            } catch (_: TokenExpired) {
                throw SyncException(SyncProblem.SIGN_IN)
            }
        }
    }

    private suspend fun token(): String =
        when (val a = google.request(state.value.account ?: throw SyncException(SyncProblem.SIGN_IN))) {
            is Access.Granted -> a.token
            is Access.Failed -> throw SyncException(a.problem)
            is Access.Ask, Access.Cancelled -> throw SyncException(SyncProblem.SIGN_IN)
        }

    /** One thing at a time, with its outcome in [state]. */
    private suspend fun working(what: suspend () -> Unit): Boolean =
        lock.withLock {
            now.update { it.copy(busy = true) }
            val problem =
                try {
                    what()
                    null
                } catch (e: CancellationException) {
                    now.update { it.copy(busy = false) }
                    throw e
                } catch (e: SyncException) {
                    e.problem
                } catch (_: TokenExpired) {
                    SyncProblem.SIGN_IN
                } catch (_: Exception) {
                    SyncProblem.OTHER
                }
            now.update { it.copy(busy = false, problem = problem) }
            problem == null
        }

    companion object {
        private const val ACCOUNT = "account"
        private const val LAST_ACCOUNT = "last_account"
        private const val LAST_SYNC = "last_sync"
        private const val FRESH_MS = 10 * 60 * 1000L

        fun pack(doc: SyncDoc): ByteArray =
            ByteArrayOutputStream().also { out ->
                GZIPOutputStream(out).use { it.write(SyncCodec.encode(doc).toByteArray()) }
            }.toByteArray()

        /** Anything unreadable stops the sync before the phone or the copy is touched. */
        fun read(file: ByteArray): SyncDoc {
            val text =
                try {
                    GZIPInputStream(file.inputStream()).use { it.readBytes().decodeToString() }
                } catch (e: IOException) {
                    throw SyncException(SyncProblem.DAMAGED, e.message)
                }
            return when (val r = SyncCodec.parse(text)) {
                is SyncRead.Ok -> r.doc
                SyncRead.Newer -> throw SyncException(SyncProblem.NEWER)
                is SyncRead.Damaged -> throw SyncException(SyncProblem.DAMAGED, r.why)
            }
        }
    }
}
