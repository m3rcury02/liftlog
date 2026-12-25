package io.github.m3rcury02.liftlog.sync

import io.github.m3rcury02.liftlog.backup.Backup
import io.github.m3rcury02.liftlog.backup.BackupCodec
import io.github.m3rcury02.liftlog.backup.BackupExercise
import io.github.m3rcury02.liftlog.backup.BackupLogEntry
import io.github.m3rcury02.liftlog.backup.BackupPlan
import io.github.m3rcury02.liftlog.backup.BackupSettings
import io.github.m3rcury02.liftlog.plan.LiftPlan
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What the lifter's phones share through their Google Drive (DECISIONS P87). Every part carries
 * `changed`, the epoch ms of its latest change, so two copies can be merged part by part. A log
 * entry is only ever taken away because it's listed in [deleted], never because it's missing.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class SyncDoc(
    @EncodeDefault val format: String = FORMAT,
    /** The plan in use. */
    val active: SyncActive? = null,
    /** Every plan, removed ones too. */
    val plans: List<SyncPlan> = emptyList(),
    /** Every exercise ever seen. `archived` isn't used here: it follows from the plans. */
    val exercises: List<SyncExercise> = emptyList(),
    val log: List<SyncEntry> = emptyList(),
    val deleted: List<SyncDeleted> = emptyList(),
) {
    /** As a backup, to run it past the same strict checks as a file the user imports. */
    fun toBackup(): Backup {
        val inUse = plans.firstOrNull { it.id == active?.plan }
        val others = plans.filter { it != inUse }
        return Backup(
            format = if (others.isEmpty()) Backup.FORMAT else Backup.FORMAT_PLANS,
            settings = inUse?.settings ?: BackupSettings(),
            exercises = exercises.map { it.exercise },
            plan = inUse?.plan,
            planId = inUse?.id?.takeIf { others.isNotEmpty() },
            otherPlans = others.map { BackupPlan(it.id, it.settings, it.removed, it.plan) },
            log = log.map { e -> e.entry.copy(plan = e.entry.plan.takeIf { it != inUse?.id }) },
        )
    }

    companion object {
        const val FORMAT = "liftlog-sync/1"
    }
}

@Serializable
data class SyncActive(val plan: Long, val changed: Long)

@Serializable
data class SyncPlan(
    /** Epoch ms when the plan was added: what identifies it, as in backups (P74). */
    val id: Long,
    val changed: Long,
    val settings: BackupSettings = BackupSettings(),
    val removed: Boolean = false,
    /** Exercise id → fields changed by hand (DECISIONS P9). */
    @SerialName("hand_edits") val handEdits: Map<String, Set<String>> = emptyMap(),
    val plan: LiftPlan,
)

@Serializable
data class SyncExercise(val changed: Long, val exercise: BackupExercise)

/** One lift in one workout. The entry's `plan` always says which plan, the one in use too. */
@Serializable
data class SyncEntry(val changed: Long, val entry: BackupLogEntry) {
    val key: EntryKey get() = EntryKey(entry.exercise, entry.date, entry.day, entry.plan)
}

/** An entry the lifter deleted. */
@Serializable
data class SyncDeleted(val exercise: String, val date: String, val day: String, val plan: Long? = null, val changed: Long) {
    val key: EntryKey get() = EntryKey(exercise, date, day, plan)

    constructor(key: EntryKey, changed: Long) : this(key.exercise, key.date, key.day, key.plan, changed)
}

data class EntryKey(val exercise: String, val date: String, val day: String, val plan: Long?)

/** What reading a copy gave. Anything but [Ok] must be left alone: never merged, never replaced. */
sealed interface SyncRead {
    data class Ok(val doc: SyncDoc) : SyncRead

    /** Written by a later version of the app. */
    data object Newer : SyncRead

    data class Damaged(val why: String) : SyncRead
}

/** Reads and writes the shared copy, as strictly as a backup. */
object SyncCodec {
    private val json =
        Json {
            ignoreUnknownKeys = false
            explicitNulls = false
            encodeDefaults = false
        }

    fun encode(doc: SyncDoc): String = json.encodeToString(SyncDoc.serializer(), doc)

    fun parse(text: String): SyncRead {
        val doc =
            try {
                val root = json.parseToJsonElement(text) as? JsonObject ?: return SyncRead.Damaged("It isn't a JSON object.")
                val format = (root["format"] as? JsonPrimitive)?.content
                if (format != SyncDoc.FORMAT) {
                    return if (format?.startsWith("liftlog-sync/") == true) SyncRead.Newer else SyncRead.Damaged("format is $format.")
                }
                json.decodeFromJsonElement(SyncDoc.serializer(), root)
            } catch (e: SerializationException) {
                return SyncRead.Damaged(e.message.orEmpty())
            } catch (e: IllegalArgumentException) {
                return SyncRead.Damaged(e.message.orEmpty())
            }
        return problem(doc)?.let { SyncRead.Damaged(it) } ?: SyncRead.Ok(doc)
    }

    private fun problem(doc: SyncDoc): String? {
        if (doc.plans.isNotEmpty() && doc.plans.none { it.id == doc.active?.plan }) return "The plan in use isn't there."
        val keys = doc.log.map { it.key } + doc.deleted.map { it.key }
        if (keys.toSet().size != keys.size) return "An entry is there twice."
        return BackupCodec.parse(BackupCodec.encode(doc.toBackup())).errors.firstOrNull()?.toString()
    }
}
