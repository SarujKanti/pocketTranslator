package com.skd.dictionary.utils

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * The storyteller voice for Create my story: a natural Piper voice that runs on the phone itself
 * with sherpa-onnx, so the child's name never leaves the phone and nothing is needed from the
 * internet. One thread makes the next sentence while another plays the one before, so the story
 * flows with only a short breath between sentences.
 */
class StoryVoice(private val context: Context) {

    private val main = Handler(Looper.getMainLooper())
    private val maker = Executors.newSingleThreadExecutor()
    private val player = Executors.newSingleThreadExecutor()
    @Volatile private var run = 0
    @Volatile private var tts: OfflineTts? = null
    @Volatile private var broken = false
    /** True once the download of the voice pack has been asked for. */
    @Volatile private var asked = false
    @Volatile private var track: AudioTrack? = null

    /** False once the voice could not be loaded on this phone; the caller then uses the phone's own voice. */
    val works get() = !broken

    /**
     * Reads [sentences] in order. [onSentence] runs (on the main thread) as each one starts,
     * [onDone] when the last one has been heard, and [onFail] if the voice can't load here.
     */
    fun speak(sentences: List<String>, onSentence: (Int) -> Unit, onDone: () -> Unit, onFail: () -> Unit) {
        val id = ++run
        val ready = LinkedBlockingQueue<Pair<Int, FloatArray>>()
        maker.execute {
            val voice = load()
            if (voice == null) {
                ready.put(FAILED to FloatArray(0))
                return@execute
            }
            for ((i, text) in sentences.withIndex()) {
                if (id != run) break
                val samples = try {
                    louder(voice.generate(text.trim(), 0, SPEED).samples)
                } catch (e: Throwable) {
                    FloatArray(0)
                }
                ready.put(i to samples)
            }
            ready.put(END to FloatArray(0))
        }
        player.execute {
            while (id == run) {
                val (index, samples) = ready.poll(200, TimeUnit.MILLISECONDS) ?: continue
                when (index) {
                    FAILED -> { main.post { if (id == run) onFail() }; return@execute }
                    END -> {
                        sleepWhilePlaying(id)
                        main.post { if (id == run) onDone() }
                        return@execute
                    }
                }
                if (samples.isEmpty()) continue
                val out = trackFor(tts?.sampleRate() ?: return@execute) ?: return@execute
                main.post { if (id == run) onSentence(index) }
                if (out.playState != AudioTrack.PLAYSTATE_PLAYING) out.play()
                write(out, samples, id)
                write(out, FloatArray((out.sampleRate * PAUSE_SECONDS).toInt()), id)
            }
        }
    }

    /** Stops the reading at once. */
    fun stop() {
        run++
        track?.let {
            try {
                it.pause()
                it.flush()
            } catch (e: Exception) {
                // already stopped
            }
        }
    }

    fun release() {
        stop()
        player.execute {
            track?.release()
            track = null
        }
        maker.execute {
            tts?.release()
            tts = null
        }
        maker.shutdown()
        player.shutdown()
    }

    private fun load(): OfflineTts? {
        tts?.let { return it }
        if (broken) return null
        // The voice is a Play download pack (story_voice) in the Play Store app, and inside a preview
        val inApp = ContentPacks.inApp(context, ContentPacks.VOICE_FILE)
        val downloaded = if (inApp) null else ContentPacks.file(context, ContentPacks.VOICE_FILE)
        if (!inApp && downloaded == null) {
            // Not on the phone yet: fetch it for next time and use the phone's own voice now
            if (!asked) {
                asked = true
                ContentPacks.download(context, listOf(ContentPacks.VOICE))
            }
            return null
        }
        return try {
            val data = unpackPronunciation()
            val config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(
                        model = downloaded?.absolutePath ?: ContentPacks.VOICE_FILE,
                        tokens = if (downloaded != null) File(data.parentFile, "tokens.txt").absolutePath else "tts/tokens.txt",
                        dataDir = data.absolutePath,
                        lengthScale = LENGTH_SCALE,
                    ),
                    numThreads = 2,
                    debug = false,
                    provider = "cpu",
                ),
                maxNumSentences = 1,
            )
            // Files from a download pack are read from disk, not from the app
            OfflineTts(if (downloaded != null) null else context.assets, config).also { tts = it }
        } catch (e: Throwable) {
            // No library for this phone, or the voice is missing: fall back quietly
            broken = true
            null
        }
    }

    /** The pronunciation files must be real files, so they are copied out of the app once. */
    private fun unpackPronunciation(): File {
        val root = File(context.filesDir, "tts-$VOICE_VERSION")
        val done = File(root, ".done")
        if (done.isFile) return File(root, "espeak-ng-data")
        val files = context.assets.open("tts/espeak-files.txt").bufferedReader().readLines().filter { it.isNotBlank() }
        for (name in files) {
            val target = File(root, name)
            target.parentFile?.mkdirs()
            context.assets.open("tts/$name").use { input -> target.outputStream().use { input.copyTo(it) } }
        }
        // A downloaded voice is read from disk, and then its letters list must be on disk too
        context.assets.open("tts/tokens.txt").use { input -> File(root, "tokens.txt").outputStream().use { input.copyTo(it) } }
        done.writeText("ok")
        return File(root, "espeak-ng-data")
    }

    private fun trackFor(rate: Int): AudioTrack? {
        track?.let { if (it.sampleRate == rate) return it }
        return try {
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                .setSampleRate(rate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            val size = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(format)
                .setBufferSizeInBytes(size.coerceAtLeast(4096))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
                .also { track = it }
        } catch (e: Exception) {
            null
        }
    }

    /** Writes in small pieces, so a stop takes effect at once. */
    private fun write(out: AudioTrack, samples: FloatArray, id: Int) {
        var at = 0
        while (at < samples.size && id == run) {
            val n = minOf(CHUNK, samples.size - at)
            val wrote = out.write(samples, at, n, AudioTrack.WRITE_BLOCKING)
            if (wrote <= 0) return
            at += wrote
        }
    }

    /** Lets the last sentence finish before saying the story is over. */
    private fun sleepWhilePlaying(id: Int) {
        val out = track ?: return
        write(out, FloatArray(out.sampleRate / 2), id)
    }

    companion object {
        private const val VOICE_VERSION = "hfc-female-2"
        private const val FAILED = -1
        private const val END = -2
        private const val CHUNK = 2048
        /** A little slower than normal, like a grown-up reading at bedtime */
        private const val SPEED = 0.9f
        private const val LENGTH_SCALE = 1.08f
        private const val PAUSE_SECONDS = 0.35f

        /** The voice is quiet as made; bring each sentence up to a clear, even loudness. */
        fun louder(samples: FloatArray): FloatArray {
            var peak = 0f
            for (s in samples) peak = maxOf(peak, abs(s))
            if (peak <= 0f) return samples
            val gain = (0.85f / peak).coerceAtMost(4f)
            return FloatArray(samples.size) { (samples[it] * gain).coerceIn(-1f, 1f) }
        }
    }
}
