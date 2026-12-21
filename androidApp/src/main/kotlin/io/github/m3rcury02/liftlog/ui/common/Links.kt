package io.github.m3rcury02.liftlog.ui.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Hand-offs to other apps. Restbell itself has no internet permission; these only open another
 * app, and only when the user taps (DECISIONS P66, P67).
 */
object Links {
    /** A YouTube search for how to do [exerciseName]. Only the name leaves the app. */
    fun howToUri(exerciseName: String): Uri =
        Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode("$exerciseName exercise proper form"))

    /** Opens [uri] in whatever app handles it. False when no app can. */
    fun open(context: Context, uri: Uri): Boolean =
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }

    /** An AI app on this phone. [takesText]: it accepts a message from another app; else it's only opened. */
    data class AiApp(val packageName: String, val name: String, val takesText: Boolean)

    /** Known AI apps, by package. The manifest's `queries` must list them too, or Android hides them. */
    private val AI_APPS =
        listOf(
            "com.openai.chatgpt" to "ChatGPT",
            "com.google.android.apps.bard" to "Gemini",
            "com.anthropic.claude" to "Claude",
            "ai.perplexity.app.android" to "Perplexity",
            "com.deepseek.chat" to "DeepSeek",
            "ai.x.grok" to "Grok",
        )

    private fun message(text: String) = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)

    /** The AI apps installed here, with [last] (the one used last) first. */
    fun aiApps(context: Context, last: String?): List<AiApp> {
        val pm = context.packageManager
        return AI_APPS
            .mapNotNull { (pkg, name) ->
                val takesText = pm.resolveActivity(message("").setPackage(pkg), 0) != null
                if (takesText || pm.getLaunchIntentForPackage(pkg) != null) AiApp(pkg, name, takesText) else null
            }.sortedByDescending { it.packageName == last }
    }

    /** Opens [app] with [text] ready to send, or just opens it when it takes no messages. */
    fun openAiApp(context: Context, app: AiApp, text: String): Boolean =
        try {
            val intent =
                if (app.takesText) {
                    message(text).setPackage(app.packageName)
                } else {
                    context.packageManager.getLaunchIntentForPackage(app.packageName)
                }
            intent?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } != null
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }

    /** The share sheet with [text], e.g. to send the plan prompt to ChatGPT or Gemini. */
    fun shareText(context: Context, text: String, title: String): Boolean =
        try {
            context.startActivity(Intent.createChooser(message(text), title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
}
