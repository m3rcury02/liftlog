package io.github.m3rcury02.liftlog.sync

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** What asking Google for access gave. */
sealed interface Access {
    data class Granted(val token: String) : Access

    /** Google's own screen has to be shown: choosing the account, or agreeing. */
    data class Ask(val screen: PendingIntent) : Access

    data class Failed(val problem: SyncProblem) : Access

    /** The user closed Google's screen. */
    data object Cancelled : Access
}

/** Google sign-in: an access token for Restbell's own folder in the user's Drive, and nothing more. */
interface GoogleAccess {
    /** [account]: the signed-in address, or null to let the user choose one. */
    suspend fun request(account: String?): Access

    /** What the user did on Google's screen. */
    fun answer(data: Intent?): Access

    /** Drop a token that no longer works, so the next request gets a new one. */
    suspend fun drop(token: String)
}

/** Through Google Play services, which keep the sign-in and the tokens; Restbell stores neither. */
class PlayServicesAccess(private val context: Context) : GoogleAccess {
    private val client by lazy { Identity.getAuthorizationClient(context) }

    override suspend fun request(account: String?): Access {
        val b = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(APP_FOLDER)))
        if (account != null) b.setAccount(Account(account, "com.google")) else b.setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT)
        return outcome { client.authorize(b.build()).await() }
    }

    override fun answer(data: Intent?): Access =
        if (data == null) {
            Access.Cancelled
        } else {
            try {
                access(client.getAuthorizationResultFromIntent(data))
            } catch (e: ApiException) {
                failed(e)
            }
        }

    override suspend fun drop(token: String) {
        runCatching { client.clearToken(ClearTokenRequest.builder().setToken(token).build()).await() }
    }

    private inline fun outcome(ask: () -> AuthorizationResult): Access =
        try {
            access(ask())
        } catch (e: ApiException) {
            failed(e)
        }

    private fun access(r: AuthorizationResult): Access {
        val screen = r.pendingIntent
        val token = r.accessToken
        return when {
            r.hasResolution() && screen != null -> Access.Ask(screen)
            // The user can sign in and still leave the Drive permission off.
            token == null || APP_FOLDER !in r.grantedScopes -> Access.Failed(SyncProblem.SIGN_IN)
            else -> Access.Granted(token)
        }
    }

    private fun failed(e: ApiException): Access =
        when (e.statusCode) {
            CommonStatusCodes.CANCELED -> Access.Cancelled
            CommonStatusCodes.NETWORK_ERROR, CommonStatusCodes.TIMEOUT -> Access.Failed(SyncProblem.OFFLINE)
            CommonStatusCodes.SIGN_IN_REQUIRED, CommonStatusCodes.INVALID_ACCOUNT -> Access.Failed(SyncProblem.SIGN_IN)
            CommonStatusCodes.DEVELOPER_ERROR -> Access.Failed(SyncProblem.NOT_SET_UP)
            CommonStatusCodes.API_NOT_CONNECTED -> Access.Failed(SyncProblem.NO_PLAY_SERVICES)
            else -> Access.Failed(SyncProblem.OTHER)
        }

    private suspend fun <T> Task<T>.await(): T =
        suspendCancellableCoroutine { c ->
            addOnSuccessListener { c.resume(it) }
            addOnFailureListener { c.resumeWithException(it) }
            addOnCanceledListener { c.cancel() }
        }

    private companion object {
        /** Google's name for "its own configuration data in your Google Drive"; not a sensitive scope. */
        const val APP_FOLDER = "https://www.googleapis.com/auth/drive.appdata"
    }
}
