package io.github.m3rcury02.liftlog.ui.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.plan.ConversionPrompt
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
 * itself sends nothing: it opens the other app with the message in it. Without an AI app, the two
 * with a free version are offered from the Play Store (P82).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SendToAi(
    vm: PlanViewModel,
    message: () -> String,
    mode: PlanRequest.Mode?,
    say: (String) -> Unit,
    tag: String,
) {
    val context = LocalContext.current
    val apps = remember { Links.aiApps(context, vm.lastAiApp) }

    fun copied(text: String): Boolean = copyToClipboard(context, "Restbell message for the AI", text).also { vm.sentToAi(null, mode) }

    if (message().length > ConversionPrompt.FREE_LIMIT) {
        Muted(
            "It’s a long message, so ChatGPT may turn it into a file. That works too, but its free version takes only a few files a day.",
            Modifier.testTag("$tag-long"),
        )
    }
    apps.forEachIndexed { i, app ->
        val open = {
            val text = message()
            // An app that doesn't take messages gets opened, with the message copied.
            if (!app.takesText) copied(text)
            if (Links.openAiApp(context, app, text)) {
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
        "Copy the message instead",
        { if (copied(message())) say("Copied. Paste it into your AI app.") },
        Modifier.fillMaxWidth().testTag("$tag-copy"),
        icon = R.drawable.ms_content_copy,
    )
    if (apps.isEmpty()) {
        Muted("No AI app yet? Get one of these. Both have a free version.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Links.FREE_AI_APPS.forEach { (pkg, name) ->
                OutlineButton(
                    "Get $name",
                    { if (!Links.openStore(context, pkg)) say("The Play Store didn’t open.") },
                    Modifier.testTag("$tag-get-$pkg"),
                )
            }
        }
    }
}

/**
 * A short message for the chat that's already open (DECISIONS P82). That chat knows the
 * instructions and the plan, so nothing is sent twice, which counts on a free version. Sending
 * would start a new chat, so the message is copied and the AI app used last opened where it was left.
 */
@Composable
fun SendToSameChat(vm: PlanViewModel, message: () -> String, say: (String) -> Unit, tag: String) {
    val context = LocalContext.current
    val app = remember { Links.aiApps(context, vm.lastAiApp).firstOrNull { it.packageName == vm.lastAiApp } }
    BrandButton(
        if (app == null) "Copy the message" else "Copy the message and open ${app.name}",
        {
            copyToClipboard(context, "Restbell message for the AI", message())
            vm.sentToAi(app?.packageName, null)
            if (app == null || !Links.reopenAiApp(context, app)) say("Copied. Open your AI app and paste it into the same chat.")
        },
        Modifier.fillMaxWidth().testTag(tag),
        icon = if (app == null) R.drawable.ms_content_copy else R.drawable.ms_open_in_new,
    )
    Muted("In the same chat, long-press the message box, tap Paste and send it. Then copy the new answer and come back.")
}
