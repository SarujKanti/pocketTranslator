package com.skd.dictionary.utils

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import com.skd.dictionary.constant.StringConstant

/**
 * Says the tracing screen's lines in the recorded teacher voice: the letter on its own, then the
 * letter with each of its words ("अ से अजगर", "అ అంటే అమ్మ"). The lines were recorded by
 * tools/indic_audio/letter_lines.py and make_letters.py and are found by [ClipPlayer.slug] under
 * read/<language>/audio/letters/. When a line has no recording, [play] says nothing and returns
 * false, so the phone's own voice can say it instead.
 */
class LetterVoice(context: Context) {

    private val context = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var turn = 0

    /** Plays [lines] one after another, with a short gap; false if any of them has no recording. */
    fun play(language: String, lines: List<String>): Boolean {
        val folder = FOLDERS[language] ?: return false
        val paths = lines.map { "read/$folder/audio/letters/${ClipPlayer.slug(it)}.ogg" }
        if (lines.isEmpty() || paths.any { !exists(it) }) return false
        stop()
        val mine = ++turn
        playAt(paths, 0, mine)
        return true
    }

    private fun playAt(paths: List<String>, index: Int, mine: Int) {
        if (mine != turn || index >= paths.size) return
        val next = try {
            context.assets.openFd(paths[index]).use { file ->
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    setDataSource(file.fileDescriptor, file.startOffset, file.length)
                    prepare()
                }
            }
        } catch (e: Exception) {
            null
        } ?: return
        player = next
        next.setOnCompletionListener {
            it.release()
            if (player === it) player = null
            main.postDelayed({ playAt(paths, index + 1, mine) }, GAP_MS)
        }
        next.start()
    }

    private fun exists(path: String): Boolean = try {
        context.assets.openFd(path).close()
        true
    } catch (e: Exception) {
        false
    }

    /** Stops whatever is being said. */
    fun stop() {
        turn++
        main.removeCallbacksAndMessages(null)
        player?.let {
            try {
                it.stop()
            } catch (e: IllegalStateException) {
                // it had not started yet
            }
            it.release()
        }
        player = null
    }

    companion object {
        private const val GAP_MS = 350L
        private val FOLDERS = mapOf(StringConstant.HINDI to "hi", StringConstant.TELUGU to "te")
    }
}
