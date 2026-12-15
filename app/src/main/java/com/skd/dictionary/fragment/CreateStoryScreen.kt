package com.skd.dictionary.fragment

import com.skd.dictionary.utils.EmojiText
import androidx.appcompat.widget.AppCompatTextView
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.text.Spannable
import android.text.SpannableString
import android.text.style.BackgroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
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
    private val root: View,
    private val clips: ClipPlayer,
    private val onClose: () -> Unit,
) {
    private val context = root.context
    private val main = Handler(Looper.getMainLooper())

    /** Only the storyteller's waits, so stopping the story never cancels the picture timers. */
    private val tellTimer = Handler(Looper.getMainLooper())
    private val form: View = root.findViewById(R.id.createForm)
    private val making: View = root.findViewById(R.id.createMaking)
    private val story: View = root.findViewById(R.id.createStory)
    private val nameBox: EditText = root.findViewById(R.id.etCreateName)
    private val boy: TextView = root.findViewById(R.id.btnCreateBoy)
    private val girlButton: TextView = root.findViewById(R.id.btnCreateGirl)
    private val kindGrid: GridLayout = root.findViewById(R.id.createKinds)
    private val choiceRow: LinearLayout = root.findViewById(R.id.createChoices)
    private val pickLabel: View = root.findViewById(R.id.tvCreatePick)
    private val note: TextView = root.findViewById(R.id.tvCreateNote)
    private val picture: ImageView = root.findViewById(R.id.ivCreatePicture)
    private val pictureFrame: View = root.findViewById(R.id.createPictureFrame)
    private val emoji: TextView = root.findViewById(R.id.tvCreateEmoji)
    private val sparkles: FrameLayout = root.findViewById(R.id.createSparkles)
    private val pageText: TextView = root.findViewById(R.id.tvCreatePage)
    private val count: TextView = root.findViewById(R.id.tvCreateCount)
    private val tell: Button = root.findViewById(R.id.btnCreateTell)
    private val colours = listOf(R.drawable.bg_quiz_tile_1, R.drawable.bg_quiz_tile_2, R.drawable.bg_quiz_tile_3, R.drawable.bg_quiz_tile_4)
    private val baseOf = mutableMapOf<View, Int>()
    private var made = 0
    private val magic: View = root.findViewById(R.id.tvCreateMagic)
    private val painting: TextView = root.findViewById(R.id.tvCreatePainting)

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
        root.findViewById<View>(R.id.btnCreateBack).setOnClickListener { onClose() }
        boy.setOnClickListener { pickGirl(false) }
        girlButton.setOnClickListener { pickGirl(true) }
        // Boy in blue, girl in pink
        baseOf[boy] = R.drawable.bg_quiz_tile_4
        baseOf[girlButton] = R.drawable.bg_quiz_tile_3
        boy.setBackgroundResource(R.drawable.bg_quiz_tile_4)
        girlButton.setBackgroundResource(R.drawable.bg_quiz_tile_3)
        root.findViewById<View>(R.id.btnCreateMake).setOnClickListener { make() }
        root.findViewById<View>(R.id.btnCreatePrev).setOnClickListener { stopTelling(); showPage(page - 1, back = true) }
        root.findViewById<View>(R.id.btnCreateNext).setOnClickListener { stopTelling(); showPage(page + 1) }
        root.findViewById<View>(R.id.btnCreateNew).setOnClickListener { stopTelling(); stopPainting(); showStep(form) }
        tell.setOnClickListener { if (telling) stopTelling() else startTelling() }
        nameBox.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) hideKeyboard()
            false
        }
        kinds.forEach { k ->
            kindGrid.addView(tile("${k.emoji}\n${k.name}") { pickKind(k) }.apply {
                tag = k.id
                layoutParams = GridLayout.LayoutParams(
                    GridLayout.spec(GridLayout.UNDEFINED, 1f), GridLayout.spec(GridLayout.UNDEFINED, 1f)
                ).apply { width = 0; setMargins(gap, gap, gap, gap) }
            })
        }
    }

    private val gap get() = (5 * context.resources.displayMetrics.density).toInt()

    fun open(level: String) {
        this.level = level
        root.isVisible = true
        showStep(if (pages.isNotEmpty()) story else form)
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

    private fun showStep(step: View) {
        form.isVisible = step === form
        making.isVisible = step === making
        story.isVisible = step === story
        root.findViewById<ScrollView>(R.id.createScroll).scrollTo(0, 0)
        if (step === making) spin() else magic.animate().cancel()
    }

    private fun pickGirl(isGirl: Boolean) {
        girl = isGirl
        mark(boy, !isGirl)
        mark(girlButton, isGirl)
        clips.sound(ClipPlayer.POP)
        note.isVisible = false
    }

    private fun pickKind(k: StoryKind) {
        kind = k
        choice = null
        for (i in 0 until kindGrid.childCount) kindGrid.getChildAt(i).let { mark(it, it.tag == k.id) }
        choiceRow.removeAllViews()
        k.choices.forEach { c ->
            choiceRow.addView(tile("${c.emoji}\n${c.name}") { pickChoice(c) }.apply {
                tag = c.id
                textSize = 15f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { setMargins(gap, gap, gap, gap) }
            })
        }
        pickLabel.isVisible = true
        clips.sound(ClipPlayer.POP)
        note.isVisible = false
    }

    private fun pickChoice(c: StoryChoice) {
        choice = c
        for (i in 0 until choiceRow.childCount) choiceRow.getChildAt(i).let { mark(it, it.tag == c.id) }
        clips.sound(ClipPlayer.POP)
        note.isVisible = false
    }

    /** Each tile has its own bright colour; a picked one turns white with a thick violet edge, and grows. */

    private fun mark(view: View, on: Boolean) {
        view.setBackgroundResource(if (on) R.drawable.bg_create_picked else baseOf[view] ?: R.drawable.bg_game_choice)
        view.animate().scaleX(if (on) 1.08f else 1f).scaleY(if (on) 1.08f else 1f).setDuration(180)
            .setInterpolator(android.view.animation.OvershootInterpolator(3f)).start()
    }

    private fun tile(text: String, onTap: () -> Unit) = TextView(context, null, 0, R.style.CreateTile).apply {
        this.text = EmojiText.of(text)
        val base = colours[made++ % colours.size]
        baseOf[this] = base
        setBackgroundResource(base)
        setOnClickListener { onTap() }
    }

    private fun make() {
        val name = StoryMaker.cleanName(nameBox.text.toString())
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
            note.setText(missing)
            note.isVisible = true
            clips.sound(ClipPlayer.BOOP)
            note.animate().translationX(12f).setDuration(60).withEndAction {
                note.animate().translationX(0f).setDuration(60).start()
            }.start()
            return
        }
        hideKeyboard()
        nameBox.setText(name)
        showStep(making)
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
                    showStep(form)
                    note.setText(R.string.create_try_again)
                    note.isVisible = true
                    return@post
                }
                pages = made
                showStep(story)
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
        picture.setImageBitmap(bitmap)
        painting.isVisible = painted[index] == null && System.currentTimeMillis() < paintingUntil
        emoji.isVisible = bitmap == null
        emoji.text = if (index == 1) c.emoji else k.emoji
        pageText.setText(pages[index], TextView.BufferType.SPANNABLE)
        count.text = context.getString(R.string.book_page_count, index + 1, pages.size)
        root.findViewById<View>(R.id.btnCreatePrev).alpha = if (index > 0) 1f else 0.35f
        root.findViewById<View>(R.id.btnCreateNext).alpha = if (index < pages.lastIndex) 1f else 0.35f
        // Effects: the page slides in, the picture drifts slowly closer, and sparkles fall
        val from = (if (back) -1 else 1) * pictureFrame.width.coerceAtLeast(300) * 0.3f
        listOf(pictureFrame, pageText).forEach {
            it.alpha = 0f
            it.translationX = from
            it.animate().alpha(1f).translationX(0f).setDuration(350).start()
        }
        picture.animate().cancel()
        picture.alpha = 1f
        picture.scaleX = 1f
        picture.scaleY = 1f
        picture.animate().scaleX(1.08f).scaleY(1.08f).setDuration(9000).start()
        if (index > 0 || back) clips.sound(ClipPlayer.PAGE)
        sparkle()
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
                painting.isVisible = false
            }
        }) { index, bitmap ->
            main.post {
                if (mine != ask || !isOpen || index !in pages.indices) return@post
                painted[index] = bitmap
                if (index == page) fadeIn(bitmap)
            }
        }
        main.postDelayed({ if (mine == ask) painting.isVisible = false }, LivePainter.GIVE_UP_MS)
        pulse()
    }

    private fun stopPainting() {
        painter.stop()
        paintingUntil = 0L
        painting.isVisible = false
    }

    private fun fadeIn(bitmap: Bitmap) {
        painting.isVisible = false
        picture.animate().alpha(0f).setDuration(250).withEndAction {
            picture.setImageBitmap(bitmap)
            emoji.isVisible = false
            picture.animate().alpha(1f).setDuration(500).start()
            sparkle()
            clips.sound(ClipPlayer.SPARKLE)
        }.start()
    }

    /** The "Painting your picture" label breathes gently while it waits. */
    private fun pulse() {
        if (!painting.isVisible && System.currentTimeMillis() >= paintingUntil) return
        painting.animate().alpha(0.55f).setDuration(700).withEndAction {
            painting.animate().alpha(1f).setDuration(700).withEndAction { pulse() }.start()
        }.start()
    }

    private fun sparkle() {
        val w = sparkles.width.takeIf { it > 0 } ?: return
        val h = sparkles.height
        repeat(6) { i ->
            val star = AppCompatTextView(context).apply {
                text = listOf("✨", "⭐", "🌟")[i % 3]
                textSize = 22f
                gravity = Gravity.CENTER
                x = Random.nextInt(0, (w - 60).coerceAtLeast(1)).toFloat()
                y = -40f
                alpha = 0f
            }
            sparkles.addView(star, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT))
            star.animate().alpha(1f).translationYBy(h * (0.4f + Random.nextFloat() * 0.5f)).rotation(Random.nextFloat() * 180f)
                .setStartDelay(i * 90L).setDuration(1100)
                .withEndAction { star.animate().alpha(0f).setDuration(300).withEndAction { sparkles.removeView(star) }.start() }
                .start()
        }
    }

    private fun spin() {
        magic.rotation = 0f
        magic.animate().rotationBy(360f).scaleX(1.15f).scaleY(1.15f).setDuration(1400).withEndAction {
            if (making.isVisible) spin()
        }.start()
    }

    // --- Tell my story: the phone reads the story aloud, a sentence at a time, lighting it up ---

    private fun startTelling() {
        if (pages.isEmpty()) return
        telling = true
        tell.setText(R.string.create_stop)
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
        val span = SpannableString(text)
        if (index in sentences.indices) {
            span.setSpan(BackgroundColorSpan(ContextCompat.getColor(context, R.color.read_highlight)), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        pageText.text = span
    }

    fun stopTelling() {
        if (!telling) return
        telling = false
        tellTimer.removeCallbacksAndMessages(null)
        storyVoice.stop()
        tts?.stop()
        tell.setText(R.string.create_tell)
        if (page in pages.indices) pageText.text = pages[page]
    }

    private fun hideKeyboard() {
        val keyboard = context.getSystemService(InputMethodManager::class.java)
        keyboard?.hideSoftInputFromWindow(nameBox.windowToken, 0)
        nameBox.clearFocus()
    }

    private fun read(file: String): String? = try {
        context.assets.open("read/en/create/$file").bufferedReader().use { it.readText() }
    } catch (e: Exception) {
        null
    }
}
