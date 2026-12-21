package io.github.m3rcury02.liftlog.ui.plan

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.plan.PlanRequest
import io.github.m3rcury02.liftlog.ui.common.BrandButton
import io.github.m3rcury02.liftlog.ui.common.Links
import io.github.m3rcury02.liftlog.ui.common.Muted
import io.github.m3rcury02.liftlog.ui.common.OutlineButton
import io.github.m3rcury02.liftlog.ui.common.TonalButton
import io.github.m3rcury02.liftlog.ui.common.copyToClipboard

/**
 * The ways to get a message to an AI, shortest first (DECISIONS P77): one button per AI app on
 * the phone, the last used on top; any other app through the share sheet; or a copy. Restbell
 * itself sends nothing: it opens the other app with the message in it.
 *
 * [copy] is what the copy button copies, when that differs from [message].
 */
@Composable
fun SendToAi(
    vm: PlanViewModel,
    message: () -> String,
    mode: PlanRequest.Mode?,
    say: (String) -> Unit,
    copy: () -> String = message,
    copyLabel: String = "Copy the message instead",
    tag: String,
) {
    val context = LocalContext.current
    val apps = remember { Links.aiApps(context, vm.lastAiApp) }

    fun copied(text: String): Boolean = copyToClipboard(context, "Restbell message for the AI", text).also { vm.sentToAi(null, mode) }

    apps.forEachIndexed { i, app ->
        val open = {
            val text = message()
            // An app that doesn't take messages gets opened, with the message copied.
            if (!app.takesText) copied(text)
            if (Links.openAiApp(
                    context,
                    app,
                    text,
                )
            ) {
                vm.sentToAi(app.packageName, mode)
            } else {
                say("${app.name} didn’t open. Copy the message instead.")
            }
        }
        val label = if (app.takesText) "Send to ${app.name}" else "Copy it and open ${app.name}"
        val modifier = Modifier.fillMaxWidth().testTag("$tag-${app.packageName}")
        if (i == 0) {
            BrandButton(label, open, modifier, icon = R.drawable.ms_open_in_new)
        } else {
            TonalButton(label, open, modifier, icon = R.drawable.ms_open_in_new)
        }
    }
    val share = {
        if (Links.shareText(context, message(), "Send to an AI app")) {
            vm.sentToAi(null, mode)
        } else {
            say("No app on this phone can take the message.")
        }
    }
    val modifier = Modifier.fillMaxWidth().testTag("$tag-send")
    if (apps.isEmpty()) {
        BrandButton("Send to an AI app", share, modifier, icon = R.drawable.ms_share)
    } else {
        OutlineButton("Another app", share, modifier, icon = R.drawable.ms_share)
    }
    TonalButton(
        copyLabel,
        { if (copied(copy())) say("Copied. Paste it into your AI app.") },
        Modifier.fillMaxWidth().testTag("$tag-copy"),
        icon = R.drawable.ms_content_copy,
    )
    if (apps.isEmpty()) Muted("No AI app? Install ChatGPT or Gemini from the Play Store. Both have a free version.")
}
