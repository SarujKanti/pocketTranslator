package com.skd.dictionary.utils

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Says the short lines of the quiz and the balloon game, and plays their little sounds.
 * Each line was recorded in the app's storyteller voice by tools/read_aloud/make_clips.py and
 * is found by [slug]; a line with no recording is said by the phone's own voice.
 */
class ClipPlayer(context: Context) {

    private val context = context.applicationContext
    private var media: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var waiting: String? = null
    private val sounds = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()
    private val soundIds = mutableMapOf<String, Int>()

    init {
        for (name in listOf(POP, CHIME, BOOP)) {
            try {
                context.assets.openFd("$CLIPS/$name.ogg").use { soundIds[name] = sounds.load(it, 1) }
            } catch (e: Exception) {
                // no sound: the game still works
            }
        }
    }

    /** Says [words], stopping anything said before; [then] runs when it is over. */
    fun say(words: String, then: (() -> Unit)? = null) {
        stopSpeaking()
        val player = try {
            context.assets.openFd("$CLIPS/${slug(words)}.ogg").use { file ->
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
        }
        if (player == null) {
            speak(words)
            then?.invoke()
            return
        }
        media = player
        player.setOnCompletionListener {
            if (media === it) {
                it.release()
                media = null
                then?.invoke()
            }
        }
        player.start()
    }

    /** Plays one of the little sounds: [POP], [CHIME] or [BOOP]. */
    fun sound(name: String) {
        soundIds[name]?.let { sounds.play(it, 0.9f, 0.9f, 1, 0, 1f) }
    }

    private fun speak(words: String) {
        val voice = tts ?: TextToSpeech(context) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                tts?.language = Locale.US
                tts?.setSpeechRate(0.9f)
                waiting?.let { speak(it) }
                waiting = null
            }
        }.also { tts = it }
        if (!ttsReady) {
            waiting = words
            return
        }
        voice.speak(words, TextToSpeech.QUEUE_FLUSH, null, "clip")
    }

    fun stopSpeaking() {
        media?.let {
            it.setOnCompletionListener(null)
            it.stop()
            it.release()
        }
        media = null
        tts?.stop()
    }

    fun release() {
        stopSpeaking()
        tts?.shutdown()
        tts = null
        sounds.release()
    }

    companion object {
        private const val CLIPS = "read/en/audio/clips"
        const val POP = "pop"
        const val CHIME = "chime"
        const val BOOP = "boop"

        /** The file name of the recording of [words], as make_clips.py names it. */
        fun slug(words: String): String = words.lowercase()
            .replace("'", "").replace("’", "")
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(80)
    }
}
