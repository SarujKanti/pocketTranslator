package com.skd.dictionary.fragment

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.isVisible
import com.skd.dictionary.ui.CreateActions
import com.skd.dictionary.ui.CreateStep
import com.skd.dictionary.ui.CreateStory
import com.skd.dictionary.ui.CreateTile
import com.skd.dictionary.ui.CreateUi
import com.skd.dictionary.R
import com.skd.dictionary.utils.ClipPlayer
import com.skd.dictionary.utils.LivePainter
import com.skd.dictionary.utils.StoryChoice
import com.skd.dictionary.utils.StoryKind
import com.skd.dictionary.utils.StoryMaker
import com.skd.dictionary.utils.StoryVoice
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.random.Random

/**
 * "Create my story": the child types their name, picks boy or girl, a kind of story and what it
 * is about, and gets their own three-page picture book, which the phone can read aloud.
 *
 * The story is written by a free story writer when the phone is online. Only the choices go out;
 * the name is put in on the phone. If the writer can't be reached, or its story does not pass
 * [StoryMaker.check], a story from the app's own book is used, so the child always gets one.
 */
class CreateStoryScreen(
    private val root: ComposeView,
    private val clips: ClipPlayer,
    private val onClose: () -> Unit,
) {
    private val context = root.context
    private val main = Handler(Looper.getMainLooper())

    /** Only the storyteller's waits, so stopping the story never cancels the picture timers. */
    private val tellTimer = Handler(Looper.getMainLooper())
    /** What the screen shows; drawn with Compose ([CreateStory]). */
    private val ui = CreateUi()

    /** Paints a new picture for each page with a free picture maker; the ready-made ones stay until then. */
    private val painter = LivePainter()
    private val painted = mutableMapOf<Int, Bitmap>()
    private var paintingUntil = 0L

    private val kinds: List<StoryKind> = read("choices.txt")?.let { StoryMaker.parseKinds(it) }.orEmpty()
    private val templates = read("templates.txt")?.let { StoryMaker.parseTemplates(it) }.orEmpty()

    private var level = "nursery"
    private var girl: Boolean? = null
    private var kind: StoryKind? = null
    private var choice: StoryChoice? = null
    private var pages: List<String> = emptyList()
    private var page = 0
    /** Changes whenever a new story is asked for, so an old answer coming late is not shown. */
    private var ask = 0

    /** The natural storyteller voice that runs on the phone; the phone's own voice is only a fallback */
    private val storyVoice = StoryVoice(context)
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var telling = false
    private var sentence = 0
    private var sentences: List<String> = emptyList()

    val isOpen get() = root.isVisible

    init {
        ui.kinds += kinds.map { CreateTile(it.id, it.emoji, it.name) }
        root.setContent {
            CreateStory(
                ui,
                CreateActions(
                    onBack = onClose,
                    onGirl = ::pickGirl,
                    onKind = { id -> kinds.firstOrNull { it.id == id }?.let(::pickKind) },
                    onChoice = { id -> kind?.choices?.firstOrNull { it.id == id }?.let(::pickChoice) },
                    onMake = ::make,
                    onPrevious = { stopTelling(); showPage(page - 1, back = true) },
                    onNext = { stopTelling(); showPage(page + 1) },
                    onTell = { if (telling) stopTelling() else startTelling() },
                    onNew = { stopTelling(); stopPainting(); showStep(CreateStep.FORM) },
                ),
            )
        }
    }

    fun open(level: String) {
        this.level = level
        root.isVisible = true
        showStep(if (pages.isNotEmpty()) CreateStep.STORY else CreateStep.FORM)
    }

    fun close() {
        stopTelling()
        ask++
        stopPainting()
        hideKeyboard()
        root.isVisible = false
    }

    fun release() {
        close()
        storyVoice.release()
        painter.stop()
        tts?.shutdown()
        tts = null
        main.removeCallbacksAndMessages(null)
        tellTimer.removeCallbacksAndMessages(null)
    }

    private fun showStep(step: CreateStep) {
        ui.step = step
    }

    private fun pickGirl(isGirl: Boolean) {
        girl = isGirl
        ui.girl = isGirl
        clips.sound(ClipPlayer.POP)
        ui.note = null
    }

    private fun pickKind(k: StoryKind) {
        kind = k
        choice = null
        ui.kind = k.id
        ui.choice = null
        ui.choices.clear()
        ui.choices += k.choices.map { CreateTile(it.id, it.emoji, it.name) }
        clips.sound(ClipPlayer.POP)
        ui.note = null
    }

    private fun pickChoice(c: StoryChoice) {
        choice = c
        ui.choice = c.id
        clips.sound(ClipPlayer.POP)
        ui.note = null
    }

    private fun make() {
        val name = StoryMaker.cleanName(ui.name)
        val k = kind
        val c = choice
        val g = girl
        val missing = when {
            name.isEmpty() -> R.string.create_need_name
            g == null -> R.string.create_need_boy_girl
            k == null -> R.string.create_need_kind
            c == null -> R.string.create_need_choice
            else -> 0
        }
        if (missing != 0) {
            ui.note = context.getString(missing)
            ui.noteShake++
            clips.sound(ClipPlayer.BOOP)
            return
        }
        hideKeyboard()
        ui.name = name
        showStep(CreateStep.MAKING)
        val mine = ++ask
        val prompt = StoryMaker.prompt(k!!, c!!, g!!, level)
        Thread {
            // One more try if the writer is busy, then the app's own story
            val written = (1..2).firstNotNullOfOrNull { attempt ->
                if (attempt > 1) Thread.sleep(2500)
                if (mine != ask) return@firstNotNullOfOrNull null
                try { fetch(StoryMaker.url(prompt, Random.nextInt(1, 1_000_000))) } catch (e: Exception) { null }
            }
            val checked = written?.let { StoryMaker.check(it) }
            main.post {
                if (mine != ask || !isOpen) return@post
                // The child's own name must be in the story from its first page
                val named = checked?.let { StoryMaker.named(it, name) }?.takeIf { name in it.first() }
                val made = when {
                    named != null -> named
                    else -> templates["${k.id} ${c.id}"]?.let { StoryMaker.fromBook(it, name, g) }.orEmpty()
                }
                if (made.isEmpty()) {
                    showStep(CreateStep.FORM)
                    ui.note = context.getString(R.string.create_try_again)
                    return@post
                }
                pages = made
                showStep(CreateStep.STORY)
                clips.sound(ClipPlayer.CHIME)
                startPainting(k, c, g)
                showPage(0)
            }
        }.start()
    }

    /** Asks the story writer; gives its answer, or null if it doesn't answer well within the time. */
    private fun fetch(address: String): String? {
        val connection = URL(address).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 40_000
            connection.setRequestProperty("Accept", "text/plain")
            if (connection.responseCode != 200) null
            else connection.inputStream.bufferedReader().use { it.readText().take(6000) }
        } finally {
            connection.disconnect()
        }
    }

    private fun showPage(index: Int, back: Boolean = false) {
        if (index !in pages.indices) return
        page = index
        val k = kind ?: return
        val c = choice ?: return
        val g = girl ?: return
        val bitmap = painted[index] ?: readyMade(k, c, g, index)
        ui.picture = bitmap?.asImageBitmap()
        ui.painting = painted[index] == null && System.currentTimeMillis() < paintingUntil
        ui.emoji = if (index == 1) c.emoji else k.emoji
        ui.words = pages[index]
        ui.lit = null
        ui.count = context.getString(R.string.book_page_count, index + 1, pages.size)
        ui.canBack = index > 0
        ui.canNext = index < pages.lastIndex
        // Effects: the page slides in, the picture drifts slowly closer, and sparkles fall
        ui.turnedBack = back
        ui.turned++
        if (index > 0 || back) clips.sound(ClipPlayer.PAGE)
        ui.sparkles++
        if (index == pages.lastIndex) main.postDelayed({ if (page == pages.lastIndex) clips.sound(ClipPlayer.SPARKLE) }, 500)
    }

    private fun readyMade(k: StoryKind, c: StoryChoice, g: Boolean, index: Int): Bitmap? = try {
        context.assets.open(StoryMaker.picture(k, c, g, index)).use { BitmapFactory.decodeStream(it) }
    } catch (e: Exception) {
        null
    }

    /**
     * Asks for a new picture for every page. Only the fixed choices go out (kind of story, what it is
     * about, boy or girl), never the name. A picture that arrives fades in over the ready-made one;
     * one that doesn't come in time is simply not shown.
     */
    private fun startPainting(k: StoryKind, c: StoryChoice, g: Boolean) {
        painted.clear()
        paintingUntil = System.currentTimeMillis() + LivePainter.GIVE_UP_MS
        val prompts = (0 until pages.size).map { StoryMaker.picturePrompt(k, c, g, it) }
        val mine = ask
        painter.paint(prompts, onDone = {
            main.post {
                if (mine != ask) return@post
                paintingUntil = 0L
                ui.painting = false
            }
        }) { index, bitmap ->
            main.post {
                if (mine != ask || !isOpen || index !in pages.indices) return@post
                painted[index] = bitmap
                if (index == page) fadeIn(bitmap)
            }
        }
        main.postDelayed({ if (mine == ask) ui.painting = false }, LivePainter.GIVE_UP_MS)
    }

    private fun stopPainting() {
        painter.stop()
        paintingUntil = 0L
        ui.painting = false
    }

    /** A new picture fades in over the ready-made one, with falling stars. */
    private fun fadeIn(bitmap: Bitmap) {
        ui.painting = false
        ui.picture = bitmap.asImageBitmap()
        ui.sparkles++
        clips.sound(ClipPlayer.SPARKLE)
    }

    // --- Tell my story: the phone reads the story aloud, a sentence at a time, lighting it up ---

    private fun startTelling() {
        if (pages.isEmpty()) return
        telling = true
        ui.telling = true
        if (storyVoice.works) tellPage() else startPhoneVoice()
    }

    /** Reads the open page with the storyteller voice, then turns to the next page. */
    private fun tellPage() {
        if (!telling) return
        sentences = StoryMaker.sentencesOf(pages[page])
        sentence = 0
        storyVoice.speak(
            sentences,
            onSentence = { if (telling) { sentence = it; lightUp(it) } },
            onDone = {
                if (!telling) return@speak
                if (page < pages.lastIndex) {
                    showPage(page + 1)
                    tellTimer.postDelayed({ tellPage() }, 700)
                } else {
                    stopTelling()
                    clips.sound(ClipPlayer.CHIME)
                }
            },
            onFail = { if (telling) startPhoneVoice() },
        )
    }

    /** The phone's own voice, only if the storyteller voice can't run on this phone. */
    private fun startPhoneVoice() {
        sentences = StoryMaker.sentencesOf(pages[page])
        sentence = 0
        val voice = tts
        if (voice == null) {
            tts = TextToSpeech(context) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                main.post {
                    if (!ttsReady) return@post stopTelling()
                    tts?.let { setUpVoice(it) }
                    if (telling) speakNext()
                }
            }
        } else if (ttsReady) {
            speakNext()
        }
    }

    private fun setUpVoice(voice: TextToSpeech) {
        val india = Locale("en", "IN")
        voice.language = if (voice.isLanguageAvailable(india) >= TextToSpeech.LANG_AVAILABLE) india else Locale.US
        // The clearest English voice on the phone itself: the story, with the child's name, never
        // goes out to a voice on the internet
        try {
            voice.voices?.filter { v ->
                v.locale.language == "en" && !v.isNetworkConnectionRequired &&
                    v.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true
            }?.sortedWith(
                compareByDescending<Voice> { it.quality }
                    .thenBy { when (it.locale.country) { "IN" -> 0; "US" -> 1; "GB" -> 2; else -> 3 } }
                    .thenBy { if ("female" in it.name.lowercase(Locale.ROOT) || "-f" in it.name) 0 else 1 }
            )?.firstOrNull()?.let { voice.voice = it }
        } catch (e: Exception) {
            // keep the language's own voice
        }
        // Slow and warm, like a grown-up reading at bedtime
        voice.setSpeechRate(0.78f)
        voice.setPitch(1.0f)
        voice.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) {
                // A little breath between sentences
                main.post { if (telling && id == "s$sentence") { sentence++; tellTimer.postDelayed({ speakNext() }, 380) } }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                main.post { stopTelling() }
            }
        })
    }

    private fun speakNext() {
        if (!telling) return
        if (sentence >= sentences.size) {
            // The page is over: on to the next one, or the end
            if (page < pages.lastIndex) {
                showPage(page + 1)
                sentences = StoryMaker.sentencesOf(pages[page])
                sentence = 0
                tellTimer.postDelayed({ speakNext() }, 700)
            } else {
                stopTelling()
                clips.sound(ClipPlayer.CHIME)
            }
            return
        }
        lightUp(sentence)
        tts?.speak(sentences[sentence].trim(), TextToSpeech.QUEUE_FLUSH, null, "s$sentence")
    }

    private fun lightUp(index: Int) {
        val text = pages[page]
        val start = sentences.take(index).sumOf { it.length }
        val end = (start + sentences.getOrElse(index) { "" }.trimEnd().length).coerceAtMost(text.length)
        ui.lit = if (index in sentences.indices && start < end) start until end else null
    }

    fun stopTelling() {
        if (!telling) return
        telling = false
        tellTimer.removeCallbacksAndMessages(null)
        storyVoice.stop()
        tts?.stop()
        ui.telling = false
        ui.lit = null
    }

    private fun hideKeyboard() {
        val keyboard = context.getSystemService(InputMethodManager::class.java)
        keyboard?.hideSoftInputFromWindow(root.windowToken, 0)
        root.clearFocus()
    }

    private fun read(file: String): String? = try {
        context.assets.open("read/en/create/$file").bufferedReader().use { it.readText() }
    } catch (e: Exception) {
        null
    }
}
