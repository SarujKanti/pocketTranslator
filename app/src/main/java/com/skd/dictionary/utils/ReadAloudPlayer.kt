package com.skd.dictionary.utils

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.io.FileNotFoundException
import java.util.Locale

/**
 * Reads a story or poem aloud and says which part is being heard, so the screen can light it up.
 *
 * Every text in the app comes with a recording (made by the scripts in tools/read_aloud/), which
 * plays from the app with no network: a warm storyteller's voice with a voice for each character,
 * or a poem said in rhythm. Most also come "with music": a story over soft music and small sound
 * effects, or a poem sung to a tune. A text
 * added later without a recording is read by the phone's own voice instead: the most natural
 * English voice it has, a little slower and warmer than normal.
 */
class ReadAloudPlayer(context: Context, private val listener: Listener) {

    interface Listener {
        /** [part] is now being read; null before the first part and after the last. */
        fun onPart(part: SpokenPart?)
        fun onPlayingChanged(playing: Boolean)
        fun onFinished()
        /** Where a recording is, every little while it plays; for lighting up the word sung. */
        fun onTick(positionMs: Int) {}
    }

    private val context = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    private var parts: List<SpokenPart> = emptyList()
    /** The parts of the loaded text, the title first. */
    val spokenParts: List<SpokenPart> get() = parts
    private var current = -1
    var isPlaying = false
        private set

    // A recording, when the text has one
    private var media: MediaPlayer? = null
    private var mediaEnded = false

    // Otherwise the phone's voice
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsTexts: List<String> = emptyList()
    private var startWhenReady = false

    /** Where to stop when only one part is played, or -1. */
    private var stopAtMs = -1

    private val tick = object : Runnable {
        override fun run() {
            val player = media ?: return
            val position = player.currentPosition
            if (stopAtMs in 0..position) {
                stopAtMs = -1
                pause()
                return
            }
            show(ReadAloudTiming.partAt(parts, position))
            listener.onTick(position)
            if (isPlaying) main.postDelayed(this, TICK_MS)
        }
    }

    /** True while one part is spoken by the phone's voice, to stop after it. */
    private var onlyOne = false

    /**
     * Gets [text] ready to read, stopping anything being read. [folder] is "story" or "poem" and
     * [name] the text's file name without ".txt"; [title] is read first. With [music], the
     * version with music plays when there is one.
     */
    fun load(folder: String, name: String, title: String, text: String, music: Boolean = false) {
        stop()
        val base = ReadLanguage.path("audio/$folder/$name")
        val withMusic = music && exists("${base}_music.ogg")
        val audio = if (withMusic) "${base}_music.ogg" else "$base.ogg"
        // A sung poem keeps its own time; a story with music keeps the reading's
        val timing = (if (withMusic) readText("${base}_music.timing") else null) ?: readText("$base.timing")
        val recorded = timing?.let { ReadAloudTiming.parse(it) }.orEmpty()
        val player = if (recorded.isNotEmpty()) openRecording(audio) else null
        if (player != null) {
            media = player
            parts = recorded
        } else {
            // Read by the phone: the title, then each sentence or line
            val ranges = ReadAloudTiming.split(text, poem = folder == "poem")
            parts = listOf(SpokenPart(0, 0, -1, -1)) +
                ranges.map { SpokenPart(0, 0, it.first, it.last + 1) }
            ttsTexts = listOf(title) + ranges.map { text.substring(it.first, it.last + 1) }
            startVoice()
        }
        current = -1
    }

    /** True when [folder]/[name] has a version with music to switch to. */
    fun hasMusic(folder: String, name: String) = exists(ReadLanguage.path("audio/$folder/${name}_music.ogg"))

    // A class's recordings are in the app or, once downloaded, in its Play download pack
    private fun exists(path: String) = ContentPacks.exists(context, path)

    private fun readText(path: String): String? = try {
        ContentPacks.open(context, path)?.bufferedReader()?.use { it.readText() }
    } catch (e: FileNotFoundException) {
        null
    }

    private fun openRecording(path: String): MediaPlayer? = try {
        MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            val downloaded = if (ContentPacks.inApp(context, path)) null else ContentPacks.file(context, path)
            if (downloaded != null) {
                java.io.FileInputStream(downloaded).use { setDataSource(it.fd) }
            } else {
                context.assets.openFd(path).use { file ->
                    setDataSource(file.fileDescriptor, file.startOffset, file.length)
                }
            }
            setOnCompletionListener { finish() }
            prepare()
        }
    } catch (e: Exception) {
        null
    }

    fun toggle() = if (isPlaying) pause() else play()

    fun play() {
        if (isPlaying) return
        stopAtMs = -1
        onlyOne = false
        media?.let { player ->
            if (mediaEnded) {
                player.seekTo(0)
                mediaEnded = false
            }
            player.start()
            setPlaying(true)
            main.post(tick)
            return
        }
        if (!ttsReady) {
            startWhenReady = true
            setPlaying(true)
            return
        }
        setPlaying(true)
        speakFrom(if (current in parts.indices) current else 0)
    }

    fun pause() {
        if (!isPlaying) return
        startWhenReady = false
        media?.pause()
        tts?.stop()
        setPlaying(false)
    }

    /**
     * Moves to part [index] of [spokenParts], playing on from there if it was playing; used to
     * turn the pages of a story book.
     */
    fun seekToPart(index: Int) {
        val part = parts.getOrNull(index) ?: return
        media?.let { player ->
            player.seekTo(part.startMs)
            mediaEnded = false
            show(index)
            return
        }
        show(index)
        if (isPlaying && ttsReady) speakFrom(index)
    }

    /** Plays part [index] alone, then stops: a child taps a line of a poem to sing it again. */
    fun playPart(index: Int) {
        val part = parts.getOrNull(index) ?: return
        media?.let { player ->
            main.removeCallbacks(tick)
            player.seekTo(part.startMs)
            mediaEnded = false
            show(index)
            player.start()
            setPlaying(true)
            stopAtMs = part.endMs
            main.post(tick)
            return
        }
        val engine = tts ?: return
        if (!ttsReady) return
        onlyOne = true
        setPlaying(true)
        show(index)
        engine.speak(ttsTexts.getOrElse(index) { "" }, TextToSpeech.QUEUE_FLUSH, null, "$PART$index")
    }

    /** From the beginning, playing at once. */
    fun restart() {
        pause()
        media?.seekTo(0)
        mediaEnded = false
        show(-1)
        play()
    }

    /** Stops and forgets the text; the voice of the phone stays ready for the next one. */
    fun stop() {
        pause()
        main.removeCallbacks(tick)
        media?.release()
        media = null
        mediaEnded = false
        parts = emptyList()
        ttsTexts = emptyList()
        show(-1)
    }

    fun release() {
        stop()
        tts?.shutdown()
        tts = null
        ttsReady = false
    }

    private fun finish() {
        mediaEnded = true
        main.removeCallbacks(tick)
        setPlaying(false)
        show(-1)
        listener.onFinished()
    }

    private fun setPlaying(playing: Boolean) {
        if (isPlaying == playing) return
        isPlaying = playing
        listener.onPlayingChanged(playing)
    }

    private fun show(index: Int) {
        if (index == current && index != -1) return
        current = index
        listener.onPart(parts.getOrNull(index))
    }

    // ---- The phone's own voice, for a text without a recording ----

    private fun startVoice() {
        if (tts != null) return
        tts = TextToSpeech(context) { status ->
            main.post {
                if (status != TextToSpeech.SUCCESS) return@post
                val engine = tts ?: return@post
                ttsReady = true
                chooseVoice(engine)
                engine.setSpeechRate(VOICE_RATE)
                engine.setPitch(VOICE_PITCH)
                engine.setOnUtteranceProgressListener(progress)
                if (startWhenReady) {
                    startWhenReady = false
                    speakFrom(0)
                }
            }
        }
    }

    /** Reads in the language the Read tab now shows, from the next text on. */
    fun setLanguage() {
        stop()
        tts?.let { chooseVoice(it) }
    }

    /** The most natural voice the phone has in the language being read, preferring one that needs no network. */
    private fun chooseVoice(engine: TextToSpeech) {
        val wanted = ReadLanguage.locale
        engine.language = wanted
        val voices: Set<Voice> = try { engine.voices } catch (e: Exception) { null } ?: return
        val best = voices
            .filter { it.locale.language == wanted.language }
            .filter { it.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true }
            .maxWithOrNull(
                compareBy<Voice>(
                    { !it.isNetworkConnectionRequired },
                    { it.quality },
                    { it.locale.country in PREFERRED_COUNTRIES }
                )
            )
        if (best != null) engine.voice = best
    }

    private fun speakFrom(index: Int) {
        val engine = tts ?: return
        ttsTexts.forEachIndexed { i, words ->
            if (i < index) return@forEachIndexed
            val mode = if (i == index) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            engine.speak(words, mode, null, "$PART$i")
            val pause = if (i == 0) TITLE_PAUSE_MS else PART_PAUSE_MS
            engine.playSilentUtterance(pause, TextToSpeech.QUEUE_ADD, "$GAP$i")
        }
    }

    private val progress = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            val index = utteranceId?.removePrefix(PART)?.toIntOrNull() ?: return
            if (utteranceId.startsWith(PART)) main.post { if (isPlaying) show(index) }
        }

        override fun onDone(utteranceId: String?) {
            if (onlyOne && utteranceId?.startsWith(PART) == true) main.post {
                onlyOne = false
                setPlaying(false)
            }
            if (utteranceId == "$GAP${ttsTexts.lastIndex}") main.post {
                if (isPlaying) {
                    current = -1
                    finish()
                }
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            main.post { setPlaying(false) }
        }
    }

    private companion object {
                const val TICK_MS = 80L
        const val VOICE_RATE = 0.85f
        const val VOICE_PITCH = 1.05f
        const val TITLE_PAUSE_MS = 700L
        const val PART_PAUSE_MS = 350L
        const val PART = "read_part_"
        const val GAP = "read_gap_"
        val PREFERRED_COUNTRIES = setOf("US", "GB", "IN")
    }
}
