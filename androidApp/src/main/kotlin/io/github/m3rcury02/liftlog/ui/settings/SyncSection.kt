package io.github.m3rcury02.liftlog.ui.settings

import android.content.Context
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.engine.Dates
import io.github.m3rcury02.liftlog.sync.Access
import io.github.m3rcury02.liftlog.sync.SyncManager
import io.github.m3rcury02.liftlog.sync.SyncProblem
import io.github.m3rcury02.liftlog.sync.SyncState
import io.github.m3rcury02.liftlog.ui.WorkoutViewModel
import io.github.m3rcury02.liftlog.ui.common.Body
import io.github.m3rcury02.liftlog.ui.common.LiftCard
import io.github.m3rcury02.liftlog.ui.common.Muted
import io.github.m3rcury02.liftlog.ui.theme.Lift
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import java.time.Instant
import java.time.ZoneId
import java.util.Date

/** Signing in with Google, with Google's own screen when it needs one. The outcome is in [SyncManager.state]. */
@Composable
fun rememberGoogleSignIn(sync: SyncManager): () -> Unit {
    val scope = rememberCoroutineScope()
    val screen =
        rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { sync.answer(it.data) }
    return remember(sync) {
        {
            scope.launch {
                val access = sync.google.request(null)
                if (access is Access.Ask) {
                    screen.launch(IntentSenderRequest.Builder(access.screen.intentSender).build())
                } else {
                    sync.signIn(access)
                }
            }
        }
    }
}

/** What the user gets by signing in, and the button. */
@Composable
internal fun SignInCard(state: SyncState, onSignIn: () -> Unit) {
    LiftCard {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Back up and sync", style = MaterialTheme.typography.titleMedium)
            Body(
                "Keeps your plans and every set you log in your own Google Drive, and brings them to any phone you sign in on. " +
                    "It’s your choice: Restbell works the same without it.",
            )
            GoogleButton(onSignIn, enabled = !state.busy)
            SignInOutcome(state)
            Muted("Restbell gets one hidden folder of its own in your Drive and can’t see your other files.")
        }
    }
}

/** Under the button: that it's working, or why it didn't. */
@Composable
fun SignInOutcome(state: SyncState) {
    val text = if (state.busy) "Getting your log from Google Drive…" else state.problem?.let(::explain) ?: return
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (state.busy) Lift.colors.muted else Lift.colors.warn,
        modifier = Modifier.testTag("sync-outcome").semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** Google's button as its branding rules draw it; only the font is the phone's own. */
@Composable
fun GoogleButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val fill = if (dark) Color(0xFF131314) else Color.White
    val ink = if (dark) Color(0xFFE3E3E3) else Color(0xFF1F1F1F)
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("google-sign-in"),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = fill,
                contentColor = ink,
                disabledContainerColor = fill,
                disabledContentColor = ink.copy(alpha = 0.5f),
            ),
        border = BorderStroke(1.dp, if (dark) Color(0xFF8E918F) else Color(0xFF747775)),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.google_g), null, Modifier.size(20.dp), alpha = if (enabled) 1f else 0.5f)
            Spacer(Modifier.width(10.dp))
            Text(
                "Sign in with Google",
                style = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
            )
        }
    }
}

/** The signed-in state in one line, and the details under it. */
internal fun syncTitle(s: SyncState): String =
    when {
        s.busy -> "Syncing with Google Drive…"
        s.problem != null -> "Not synced"
        s.lastSync == null -> "Not synced yet"
        else -> "Backed up to Google Drive"
    }

internal fun syncDetail(context: Context, s: SyncState): String =
    listOfNotNull(
        s.problem?.takeIf { !s.busy }?.let(::explain),
        s.lastSync?.let { "Last synced ${whenText(context, it)}." },
        s.account,
    ).joinToString("\n")

private fun whenText(context: Context, ms: Long): String {
    val d = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
    val day = Dates.day(LocalDate(d.year, d.monthValue, d.dayOfMonth), WorkoutViewModel.systemToday())
    val time = DateFormat.getTimeFormat(context).format(Date(ms))
    return "${if (day == "Today" || day == "Yesterday") day.lowercase() else "on $day"} at $time"
}

internal fun explain(p: SyncProblem): String =
    when (p) {
        SyncProblem.OFFLINE -> "No connection. Restbell tries again by itself."
        SyncProblem.SIGN_IN -> "Google needs you to sign in again. Leave Google Drive ticked when it asks."
        SyncProblem.DRIVE_FULL -> "Your Google Drive is full. Make some room there, then try again."
        SyncProblem.NEWER -> "Another phone has a newer Restbell. Update Restbell on this phone."
        SyncProblem.DAMAGED ->
            "The copy in Google Drive can’t be read, so nothing was changed. The log on this phone is fine. " +
                "To make a new copy, delete the one in Google Drive and sign in again."
        SyncProblem.NOT_SET_UP -> "Signing in with Google isn’t ready in this version of Restbell yet."
        SyncProblem.NO_PLAY_SERVICES -> "Signing in needs Google Play services, which this phone doesn’t have. Export a backup instead."
        SyncProblem.OTHER -> "Google Drive didn’t answer as it should. Try again in a while."
    }

@Composable
internal fun DeleteCopyDialog(onCancel: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Delete the copy in Google Drive?") },
        text = {
            Text(
                "Your log stays on this phone, but there’s no backup of it any more. This phone is signed out. " +
                    "Sign out on your other phones first, or they make a new copy.",
            )
        },
        confirmButton = {
            TextButton(onClick = onDelete, modifier = Modifier.testTag("confirm-delete-copy")) {
                Text("Delete", color = Lift.colors.warn, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}
