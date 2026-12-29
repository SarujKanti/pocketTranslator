package com.skd.dictionary.utils

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.View
import android.widget.Toast
import com.google.android.material.snackbar.Snackbar
import com.skd.dictionary.R
import java.util.Locale

/**
 * The phone's English voice, for lines said one after another. The voice is started the first time
 * something is said, and says once if the sound is off or very low.
 */
class Speaker(context: Context) {

    private val context = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready = false
    /** What to say once the voice has started up. */
    private var waiting: (() -> Unit)? = null
    /** Speech still queued from an earlier call carries an older number, and is ignored. */
    private var round = 0
    private var onLine: ((Int) -> Unit)? = null
    private var onEnd: (() -> Unit)? = null
    private var lastLine = 0
    private var volumeWarned = false
    private var volumeBar: Snackbar? = null

    /**
     * Says [lines] in turn, with [pause] milliseconds between them. [line] is called as each one
     * starts and [end] after the last. [on] is where a low-volume message can be shown.
     */
    fun say(on: View, lines: List<String>, pause: Long = PAUSE_MS, line: ((Int) -> Unit)? = null, end: (() -> Unit)? = null) {
        val engine = tts ?: return start { say(on, lines, pause, line, end) }
        if (!ready) {
            waiting = { say(on, lines, pause, line, end) }
            return
        }
        if (engine.setLanguage(Locale.US) < TextToSpeech.LANG_AVAILABLE) {
            Toast.makeText(context, context.getString(R.string.voice_missing, "English"), Toast.LENGTH_LONG).show()
            return
        }
        warnIfQuiet(on) { say(on, lines, pause, line, end) }
        round++
        onLine = line
        onEnd = end
        lastLine = lines.lastIndex
        lines.forEachIndexed { index, text ->
            val mode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            engine.speak(text, mode, null, "$round:$index")
            if (index < lines.lastIndex) engine.playSilentUtterance(pause, TextToSpeech.QUEUE_ADD, null)
        }
    }

    private fun start(then: () -> Unit) {
        waiting = then
        tts = TextToSpeech(context) { status ->
            if (status != TextToSpeech.SUCCESS) {
                Toast.makeText(context, R.string.speech_not_ready, Toast.LENGTH_SHORT).show()
                // Let the next tap try the voice again. Posted, as this can run before tts is set
                main.post { shutdown() }
                return@TextToSpeech
            }
            ready = true
            tts?.setSpeechRate(RATE)
            tts?.setOnUtteranceProgressListener(listener)
            waiting?.invoke()
            waiting = null
        }
    }

    private val listener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String) = follow(utteranceId) { index -> onLine?.invoke(index) }

        override fun onDone(utteranceId: String) = follow(utteranceId) { index -> if (index == lastLine) onEnd?.invoke() }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String) = Unit

        private fun follow(id: String, then: (Int) -> Unit) {
            val (of, index) = id.split(":").map { it.toInt() }
            main.post { if (of == round) then(index) }
        }
    }

    private fun warnIfQuiet(on: View, sayAgain: () -> Unit) {
        val audio = context.getSystemService(AudioManager::class.java) ?: return
        val level = VolumeLevel(
            audio.getStreamVolume(AudioManager.STREAM_MUSIC),
            audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        )
        if (!level.isLow) {
            volumeWarned = false
            return
        }
        if (volumeWarned) return
        volumeWarned = true
        val message = if (level.isMuted) R.string.volume_muted else R.string.volume_low
        volumeBar = Snackbar.make(on, message, VOLUME_BAR_MS)
            .setAction(R.string.turn_up) {
                audio.turnUp(level)
                sayAgain()
            }
            .also { it.show() }
    }

    fun stop() {
        round++
        waiting = null
        tts?.stop()
        volumeBar?.dismiss()
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
        ready = false
    }

    private companion object {
        const val RATE = 0.85f
        const val PAUSE_MS = 350L
        const val VOLUME_BAR_MS = 10_000
    }
}
