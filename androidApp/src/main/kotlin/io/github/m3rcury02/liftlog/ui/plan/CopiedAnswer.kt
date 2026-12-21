package io.github.m3rcury02.liftlog.ui.plan

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import io.github.m3rcury02.liftlog.plan.ConversionPrompt
import io.github.m3rcury02.liftlog.timer.TimerPrefs
import io.github.m3rcury02.liftlog.ui.common.readClipboard

/**
 * Picks up the AI's answer when the lifter comes back to Restbell with it copied, so there's
 * nothing to paste (DECISIONS P77). The clipboard can hold anything, so its content is read only
 * when an answer is expected: a message was sent to an AI in the last [WINDOW_MS], and the text was
 * copied after that. Each copied text is read once, and dropped at once unless it has a plan in it.
 */
class CopiedAnswer(private val context: Context, private val prefs: TimerPrefs, private val now: () -> Long = System::currentTimeMillis) {
    /** The copied answer, or null. An answer is handed out once. */
    fun take(): String? {
        val sent = prefs.aiSentAt
        if (sent == 0L || now() - sent !in 0..WINDOW_MS) return null
        // The description says what kind of clip it is and when it was copied, without reading it.
        val clip = context.getSystemService(ClipboardManager::class.java).primaryClipDescription ?: return null
        val isText = clip.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) || clip.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)
        if (!isText || clip.timestamp <= sent || clip.timestamp == prefs.aiClipSeen) return null
        prefs.aiClipSeen = clip.timestamp
        val text = readClipboard(context)?.takeIf(ConversionPrompt::isAnswer) ?: return null
        prefs.aiSentAt = 0
        return text
    }

    private companion object {
        const val WINDOW_MS = 24 * 60 * 60 * 1000L
    }
}
