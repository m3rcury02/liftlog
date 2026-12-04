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

    /** The share sheet with [text], e.g. to send the plan prompt to ChatGPT or Gemini. */
    fun shareText(context: Context, text: String, title: String): Boolean =
        try {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
}
