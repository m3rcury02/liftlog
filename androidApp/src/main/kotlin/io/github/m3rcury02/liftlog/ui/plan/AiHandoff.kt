package io.github.m3rcury02.liftlog.ui.plan

import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.ui.common.BrandButton
import io.github.m3rcury02.liftlog.ui.common.Links
import io.github.m3rcury02.liftlog.ui.common.Muted
import io.github.m3rcury02.liftlog.ui.common.OutlineButton
import io.github.m3rcury02.liftlog.ui.common.TonalButton
import io.github.m3rcury02.liftlog.ui.common.copyToClipboard
import io.github.m3rcury02.liftlog.ui.common.readClipboard

/**
 * An AI chat app on this phone (DECISIONS P72). [takesText]: it accepts shared text, so the
 * message arrives typed in; otherwise Restbell copies it and opens the app.
 */
data class AiApp(val pkg: String, val name: String, val takesText: Boolean)

/**
 * The AI apps Restbell offers by name. Restbell still has no internet: these only open another
 * app, when the user taps. The manifest's `<queries>` lists the same packages, so Android lets
 * Restbell see whether they're installed; nothing about them leaves the phone.
 */
object AiApps {
    val KNOWN =
        listOf(
            "com.openai.chatgpt" to "ChatGPT",
            "com.google.android.apps.bard" to "Gemini",
            "com.anthropic.claude" to "Claude",
            "com.facebook.stella" to "Meta AI",
            "ai.perplexity.app.android" to "Perplexity",
            "com.deepseek.chat" to "DeepSeek",
            "ai.x.grok" to "Grok",
        )

    /** Offered to get one when none is installed: both have a free version. */
    val SUGGESTED = KNOWN.take(2)

    private fun shareIntent(text: String) = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)

    /** The known AI apps that are installed and can be opened, [first] (the last one used) first. */
    fun installed(context: Context, first: String? = null): List<AiApp> {
        val pm = context.packageManager
        return KNOWN.mapNotNull { (pkg, name) ->
            val enabled =
                try {
                    pm.getApplicationInfo(pkg, 0).enabled
                } catch (_: PackageManager.NameNotFoundException) {
                    false
                }
            if (!enabled) return@mapNotNull null
            val takesText = pm.queryIntentActivities(shareIntent("").setPackage(pkg), 0).isNotEmpty()
            if (!takesText && pm.getLaunchIntentForPackage(pkg) == null) null else AiApp(pkg, name, takesText)
        }.sortedBy { if (it.pkg == first) 0 else 1 }
    }

    fun named(pkg: String?): String? = KNOWN.firstOrNull { it.first == pkg }?.second

    /** Hands [text] to [app]: typed into a new message, or copied with the app opened. False if it can't open. */
    fun send(context: Context, app: AiApp, text: String): Boolean {
        if (app.takesText) {
            try {
                context.startActivity(shareIntent(text).setPackage(app.pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: ActivityNotFoundException) {
                // Fall through: copy and open instead.
            } catch (_: SecurityException) {
            }
        }
        copyToClipboard(context, "Restbell message for the AI", text)
        return open(context, app.pkg)
    }

    /** Opens [pkg] where the user left it, which for a chat app is usually the same chat. */
    fun open(context: Context, pkg: String): Boolean {
        val launch = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return try {
            context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    /** The app's Play Store page, in the Play Store app or else the browser. */
    fun get(context: Context, pkg: String): Boolean =
        Links.open(context, Uri.parse("market://details?id=$pkg")) ||
            Links.open(context, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
}

/**
 * Buttons that send a new message to the AI (DECISIONS P72): one per AI app on the phone (at
 * most three, the one used last first), any other app through the share sheet, or Copy. With no
 * AI app, the share sheet leads and two free ones are offered from the Play Store. [onSent] gets
 * the package the message went to, or null (share sheet, Copy).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SendToAi(
    message: () -> String,
    lastApp: String?,
    say: (String) -> Unit,
    onSent: (String?) -> Unit,
    tag: String = "send",
) {
    val context = LocalContext.current
    val apps = remember(lastApp) { AiApps.installed(context, lastApp).take(3) }
    apps.forEachIndexed { i, app ->
        val label = if (app.takesText) "Send to ${app.name}" else "Copy and open ${app.name}"
        val onClick = {
            if (AiApps.send(context, app, message())) {
                onSent(app.pkg)
                if (!app.takesText) say("Copied. In ${app.name}, long-press the message box and tap Paste.")
            } else {
                say("${app.name} didn’t open. Use Copy instead.")
            }
        }
        val modifier = Modifier.fillMaxWidth().testTag("$tag-${app.pkg}")
        if (i ==
            0
        ) {
            BrandButton(label, onClick, modifier, icon = R.drawable.ms_share)
        } else {
            TonalButton(label, onClick, modifier, icon = R.drawable.ms_share)
        }
    }
    val share = {
        if (Links.shareText(context, message(), "Send to an AI app")) onSent(null) else say("No app on this phone can take the message.")
    }
    if (apps.isEmpty()) {
        BrandButton("Send to an AI app", share, Modifier.fillMaxWidth().testTag(tag), icon = R.drawable.ms_share)
    } else {
        OutlineButton("Another app", share, Modifier.fillMaxWidth().testTag(tag), icon = R.drawable.ms_open_in_new)
    }
    TonalButton(
        "Copy the message instead",
        {
            if (copyToClipboard(context, "Restbell message for the AI", message())) say("Copied. Paste it into your AI app.")
            onSent(null)
        },
        Modifier.fillMaxWidth().testTag("$tag-copy"),
        icon = R.drawable.ms_content_copy,
    )
    if (apps.isEmpty()) {
        Muted("No AI app yet? Get one: both have a free version.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AiApps.SUGGESTED.forEach { (pkg, name) ->
                OutlineButton("Get $name", {
                    if (!AiApps.get(context, pkg)) say("The Play Store didn’t open.")
                }, Modifier.testTag("get-$pkg"))
            }
        }
    }
}

/**
 * A short message for the chat the lifter already has open (DECISIONS P72): the AI needs the
 * earlier messages, and the share sheet would start a new chat. So it's copied, and the AI app
 * used last is opened where it was left.
 */
@Composable
fun SendToSameChat(message: String, lastApp: String?, say: (String) -> Unit, onSent: () -> Unit, tag: String) {
    val context = LocalContext.current
    val installed = remember(lastApp) { lastApp != null && AiApps.installed(context).any { it.pkg == lastApp } }
    val name = if (installed) AiApps.named(lastApp) else null
    if (name != null && lastApp != null) {
        BrandButton(
            "Copy the message and open $name",
            {
                copyToClipboard(context, "Restbell message for the AI", message)
                if (AiApps.open(context, lastApp)) {
                    onSent()
                    say("Copied. In $name, long-press the message box and tap Paste.")
                } else {
                    say("Copied. Open $name and paste it into the same chat.")
                }
            },
            Modifier.fillMaxWidth().testTag(tag),
            icon = R.drawable.ms_open_in_new,
        )
    } else {
        BrandButton(
            "Copy the message",
            {
                if (copyToClipboard(context, "Restbell message for the AI", message)) say("Copied. Paste it into the same AI chat.")
                onSent()
            },
            Modifier.fillMaxWidth().testTag(tag),
            icon = R.drawable.ms_content_copy,
        )
        Muted("Then paste it into the same AI chat and send it.")
    }
}

/**
 * Checks the AI's answer without a tap (DECISIONS P72). When Restbell gets the focus back while
 * it waits for an answer ([PlanViewModel.askedAt]), and something was copied since it asked that
 * may hold a plan, [onAnswer] gets it. The clipboard's own description (no text, no "pasted"
 * notice) is looked at first; the text is read only for a clip that is new.
 */
@Composable
fun AnswerWatcher(vm: PlanViewModel, onAnswer: (String) -> Unit) {
    val focused = LocalWindowInfo.current.isWindowFocused
    val context = LocalContext.current
    val latest = rememberUpdatedState(onAnswer)
    LaunchedEffect(focused) {
        if (!focused || vm.askedAt == null) return@LaunchedEffect
        val copiedAt =
            context.getSystemService(ClipboardManager::class.java).primaryClipDescription
                ?.takeIf { it.hasMimeType("text/*") }
                ?.timestamp ?: return@LaunchedEffect
        vm.newAnswer(copiedAt) { readClipboard(context) }?.let { latest.value(it) }
    }
}
