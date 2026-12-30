// Throwback32 file, GPL-3.0-or-later; see LICENSE.
package dev.armbat

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * A second launcher icon that shares this app's own log, for problems that leave
 * no crash report (no sound, a freeze).
 */
class ShareLogActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = runCatching {
            val process = ProcessBuilder("logcat", "-d", "-v", "time", "-t", "4000")
                .redirectErrorStream(true)
                .start()
            val lines = process.inputStream.bufferedReader().readLines()
            val audio = lines.filter { line -> WORDS.any { line.contains(it, ignoreCase = true) } }
            // The launch lines scroll out of the tail, so the ones about saves get a part of their own.
            val saves = lines.filter { line -> SAVE_WORDS.any { line.contains(it) } }
            "=== saves ===\n" + saves.takeLast(150).joinToString("\n").takeLast(LIMIT / 3) +
                "\n=== audio ===\n" + audio.takeLast(150).joinToString("\n").takeLast(LIMIT / 3) +
                "\n=== last lines ===\n" + lines.joinToString("\n").takeLast(LIMIT)
        }.getOrElse { "could not read the log: $it" }
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, "Share log"))
        finish()
    }

    private companion object {
        const val LIMIT = 60_000
        val SAVE_WORDS = listOf("saves:", "preferences:", "storage:", "guest world ends", "process:")
        val WORDS = listOf("opensles", "sound", "AudioTrack", "AudioFlinger", "aaudio")
    }
}
