package com.skd.dictionary.utils

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener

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
    private val main = Handler(Looper.getMainLooper())

    /** How fast lines are said: 1 is as recorded, lower is slower and calmer (the quiz uses 0.85). */
    var pace = 1f
        set(value) {
            field = value
            tts?.setSpeechRate(0.9f * value)
        }

    /** What runs when the phone's voice has said the line, so a game goes on only after it. */
    private var afterSpeech: (() -> Unit)? = null
    private var utterance = 0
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
        for (name in listOf(POP, CHIME, BOOP, PAGE, SPARKLE, CLAP)) {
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
            context.assets.openFd(ReadLanguage.path("audio/clips/${slug(words)}.ogg")).use { file ->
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
            afterSpeech = then
            speak(words)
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
        if (pace != 1f) {
            try {
                player.playbackParams = PlaybackParams().setSpeed(pace).setPitch(1f)
            } catch (e: Exception) {
                // this phone can't change the speed: say it as recorded
            }
        }
        player.start()
    }

    /** Speaks the language the Read tab now shows, from the next line on. */
    fun setLanguage() {
        stopSpeaking()
        if (ttsReady) tts?.language = ReadLanguage.locale
    }

    /** Plays one of the little sounds: [POP], [CHIME], [BOOP], [PAGE] or [SPARKLE]. */
    fun sound(name: String) {
        soundIds[name]?.let { sounds.play(it, 0.9f, 0.9f, 1, 0, 1f) }
    }

    private fun speak(words: String) {
        val voice = tts ?: TextToSpeech(context) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (!ttsReady) {
                // No voice on this phone: the game must not wait for one
                waiting = null
                val then = afterSpeech
                afterSpeech = null
                then?.invoke()
            }
            if (ttsReady) {
                tts?.language = ReadLanguage.locale
                tts?.setSpeechRate(0.9f * pace)
                waiting?.let { speak(it) }
                waiting = null
            }
        }.also { voice ->
            tts = voice
            voice.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) = finished(id)
                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) = finished(id)
                override fun onError(id: String?, errorCode: Int) = finished(id)
            })
        }
        if (!ttsReady) {
            waiting = words
            return
        }
        utterance++
        voice.speak(words, TextToSpeech.QUEUE_FLUSH, null, "clip$utterance")
    }

    private fun finished(id: String?) {
        main.post {
            // Only the line said last goes on; one cut off by a newer line does not
            if (id == "clip$utterance") {
                val then = afterSpeech
                afterSpeech = null
                then?.invoke()
            }
        }
    }

    fun stopSpeaking() {
        media?.let {
            it.setOnCompletionListener(null)
            it.stop()
            it.release()
        }
        media = null
        afterSpeech = null
        waiting = null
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
        const val PAGE = "page"
        const val SPARKLE = "sparkle"
        const val CLAP = "clap"

        /**
         * The file name of the recording of [words], as make_clips.py names it. A line in another
         * script is named "u" and the start of the SHA-1 of its words, since its letters are not
         * a-z.
         */
        fun slug(words: String): String {
            if (words.any { it.code > 127 && it.isLetter() }) {
                val digest = java.security.MessageDigest.getInstance("SHA-1").digest(words.trim().toByteArray())
                return "u" + digest.take(8).joinToString("") { "%02x".format(it) }
            }
            return asciiSlug(words)
        }

        private fun asciiSlug(words: String): String = words.lowercase()
            .replace("'", "").replace("’", "")
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(80)
    }
}
