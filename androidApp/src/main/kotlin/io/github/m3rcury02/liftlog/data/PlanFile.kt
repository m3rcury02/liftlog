package io.github.m3rcury02.liftlog.data

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Reads a plan someone sent as a file (DECISIONS P78). The file comes from another app, so it's
 * only read, never trusted: it goes through the same checks as a pasted answer.
 */
object PlanFile {
    /** A plan is a few dozen kB. Far more than this isn't one, and shouldn't fill the memory. */
    const val MAX_BYTES = 2_000_000

    sealed interface Result

    data class Text(val text: String) : Result

    data class Failed(val message: String) : Result

    suspend fun read(resolver: ContentResolver, uri: Uri): Result =
        withContext(Dispatchers.IO) {
            // Only what another app shares: a file:// address could point at Restbell's own files.
            if (uri.scheme != ContentResolver.SCHEME_CONTENT) return@withContext Failed(CANT_OPEN)
            try {
                val bytes = resolver.openInputStream(uri)?.use { it.readUpTo(MAX_BYTES + 1) }
                when {
                    bytes == null -> Failed(CANT_OPEN)
                    bytes.size > MAX_BYTES -> Failed("That file is too big to be a plan.")
                    else -> Text(bytes.toString(Charsets.UTF_8))
                }
            } catch (_: IOException) {
                Failed(CANT_OPEN)
            } catch (_: RuntimeException) {
                // No permission, or the other app's own error, which Android passes on to us.
                Failed(CANT_OPEN)
            }
        }

    private fun java.io.InputStream.readUpTo(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (out.size() < max) {
            val n = read(buffer, 0, minOf(buffer.size, max - out.size()))
            if (n < 0) break
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    private const val CANT_OPEN = "Couldn’t open that file."
}
