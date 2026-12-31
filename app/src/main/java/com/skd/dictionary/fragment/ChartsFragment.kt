package com.skd.dictionary.fragment

import android.animation.AnimatorInflater
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.LruCache
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import com.skd.dictionary.R
import com.skd.dictionary.utils.Alphabets
import com.skd.dictionary.utils.AppSettings
import com.skd.dictionary.utils.Chart
import com.skd.dictionary.utils.ChartPicture
import com.skd.dictionary.utils.ChartProgress
import com.skd.dictionary.utils.Charts
import com.skd.dictionary.utils.VolumeLevel
import com.skd.dictionary.utils.turnUp
import com.skd.dictionary.view.WaveView
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** What the Charts screen asks of the activity. */
interface ChartsHost {
    /** A chart was opened or closed, so the title bar may name it. */
    fun chartChanged()
}

/**
 * Classroom charts: a card for each kind of thing, and behind each card the class's pictures of
 * that kind. A tap on a picture says its name and wins its star; Play All says them in turn.
 * Back goes from a chart to the cards.
 */
class ChartsFragment : Fragment(R.layout.fragment_charts) {

    private val english = Alphabets.all[0]

    /** The chart being looked at, or [LIST] for the cards. */
    private var open = LIST
    private var classIndex = 0
    private var onScreen = false
    /** The cards still have to be made: their pictures are only drawn once the screen is looked at. */
    private var stale = false

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    /** What to say once the phone's voice has started up. */
    private var waiting: (() -> Unit)? = null
    /** Speech still queued from an earlier Play All carries an older number, and is ignored. */
    private var round = 0
    private var playing = false
    private var volumeWarned = false
    private var volumeBar: Snackbar? = null

    /** The open chart's pictures. */
    private var shown: List<ChartPicture> = emptyList()
    private val adapter = PictureAdapter()
    /** Pictures already drawn, kept for when their cards come round again. */
    private val bitmaps = object : LruCache<Int, Bitmap>(KEPT_BYTES) {
        override fun sizeOf(key: Int, value: Bitmap) = value.byteCount
    }
    /** The drawings are detailed, so they are drawn away from the screen's own thread. */
    private val painters = Executors.newFixedThreadPool(2)
    private val screenThread = Handler(Looper.getMainLooper())

    /** The name of the open chart, or null on the cards. */
    val openTitle: Int? get() = Charts.all.getOrNull(open)?.title

    private val back = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            stop()
            show(LIST)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        savedInstanceState?.let { open = it.getInt(KEY_OPEN, LIST) }
        classIndex = AppSettings(requireContext()).classIndex
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, back)
        view.findViewById<RecyclerView>(R.id.rvChart).apply {
            layoutManager = GridLayoutManager(context, columns())
            itemAnimator = null
        }
        view.findViewById<View>(R.id.btnPlayAll).setOnClickListener { if (playing) stop() else playAll() }
        // The cards are sized from the room there is for them, again whenever that changes
        view.findViewById<View>(R.id.svCharts).addOnLayoutChangeListener { scroller, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop) scroller.post { sizeCards() }
        }
        show(open)
    }

    /** Back to the cards, with the class's own pictures; called as the screen is opened from Home. */
    fun showList(forClass: Int) {
        classIndex = forClass
        val view = view ?: return
        show(LIST)
        view.findViewById<View>(R.id.svCharts).scrollTo(0, 0)
    }

    /** Goes quiet, and leaves Back alone, when another screen covers this one. */
    fun setOnScreen(on: Boolean) {
        onScreen = on
        back.isEnabled = on && open != LIST
        if (!on) stop()
        else if (stale) view?.let { showCards(it.findViewById(R.id.llCharts)) }
    }

    private fun show(which: Int) {
        val view = view ?: return
        open = if (Charts.all.getOrNull(which) in Charts.chartsFor(classIndex)) which else LIST
        back.isEnabled = onScreen && open != LIST
        val chart = Charts.all.getOrNull(open)
        view.findViewById<View>(R.id.llChartsHeading).isVisible = chart == null
        view.findViewById<View>(R.id.svCharts).isVisible = chart == null
        view.findViewById<View>(R.id.llPlayHeader).isVisible = chart != null
        val grid = view.findViewById<RecyclerView>(R.id.rvChart)
        grid.isVisible = chart != null
        if (chart == null) {
            shown = emptyList()
            grid.adapter = null
            showCards(view.findViewById(R.id.llCharts))
        } else {
            shown = Charts.pictures(chart, classIndex)
            adapter.rowHeight = 0
            grid.adapter = adapter
            // The rows are sized once the grid knows its own height
            grid.doOnLayout { grid.post { sizeRows(grid) } }
        }
        showDone()
        (activity as? ChartsHost)?.chartChanged()
    }

    /** How many pictures have been heard: on the open chart, or on all of them. */
    private fun showDone() {
        val view = view ?: return
        val context = requireContext()
        val heard = ChartProgress.heard(context)
        val chart = Charts.all.getOrNull(open)
        if (chart == null) {
            val all = Charts.chartsFor(classIndex).flatMap { Charts.pictures(it, classIndex) }
            view.findViewById<TextView>(R.id.tvChartsDone).text =
                getString(R.string.chart_done, ChartProgress.count(all, heard), all.size)
        } else {
            val stars = ChartProgress.count(shown, heard)
            view.findViewById<ProgressBar>(R.id.pbStars).apply {
                max = shown.size
                progress = stars
                progressTintList = ColorStateList.valueOf(color(chart.color))
                progressBackgroundTintList = ColorStateList.valueOf(ColorUtils.setAlphaComponent(color(chart.color), 0x33))
            }
            view.findViewById<TextView>(R.id.tvPlayHint).contentDescription =
                "${getString(R.string.chart_stars_hint)} $stars/${shown.size}"
        }
    }

    // ── The kinds ──

    private val cardColumns: Int
        get() = if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) 3 else 2

    /** Two cards across on an upright screen, three on a sideways one. */
    private fun showCards(box: LinearLayout) {
        box.removeAllViews()
        stale = !onScreen
        if (stale) return
        val columns = cardColumns
        val gap = dp(if (isShort) 4 else 6)
        Charts.chartsFor(classIndex).chunked(columns).forEach { line ->
            val row = LinearLayout(requireContext())
            box.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0))
            line.forEach { chart ->
                row.addView(chartCard(chart, row), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                    setMargins(gap, gap, gap, gap)
                })
            }
            // A short last row keeps its cards the width of the others
            repeat(columns - line.size) {
                row.addView(View(requireContext()), LinearLayout.LayoutParams(0, 0, 1f).apply { setMargins(gap, 0, gap, 0) })
            }
        }
        sizeCards()
    }

    /**
     * Six cards share the whole height between them. A class with more keeps its cards nearly that
     * size and lets the next row peek in at the foot, so the child can see there is more below.
     */
    private fun sizeCards() {
        val view = view ?: return
        val scroller = view.findViewById<View>(R.id.svCharts)
        val box = view.findViewById<LinearLayout>(R.id.llCharts)
        val room = scroller.height - box.paddingTop - box.paddingBottom
        if (room <= 0 || box.childCount == 0) return
        val fits = SIX / cardColumns
        val height = if (box.childCount <= fits) room / box.childCount else (room / (fits + PEEK)).toInt()
        for (i in 0 until box.childCount) {
            val row = box.getChildAt(i)
            if (row.layoutParams.height == height) continue
            row.layoutParams = row.layoutParams.apply { this.height = height }
        }
    }

    private val isShort get() = resources.configuration.screenHeightDp < SHORT_SCREEN_DP

    /** One of the kinds, with its first picture to show what is inside. */
    private fun chartCard(chart: Chart, row: ViewGroup): View {
        val context = requireContext()
        val title = getString(chart.title)
        val pictures = Charts.pictures(chart, classIndex)
        val color = color(chart.color)
        val card = layoutInflater.inflate(R.layout.item_chart_card, row, false)
        card.background = framed(color, ColorUtils.blendARGB(color(R.color.chart_card_bg), color, 0.06f))
        card.clipToOutline = true
        card.findViewById<View>(R.id.flChartPicture).background = rounded(panel(color), 18)
        card.findViewById<ImageView>(R.id.ivChartPicture).apply {
            showPicture(this, pictures.first().drawing)
            if (isShort) setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        card.findViewById<TextView>(R.id.tvChartName).apply {
            text = title
            setTextColor(color)
            // "Professions" shrinks to fit a narrow card
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                this, dp(11), resources.getDimensionPixelSize(R.dimen.chart_name_size), 1, TypedValue.COMPLEX_UNIT_PX
            )
        }
        card.findViewById<ImageView>(R.id.ivChartPlay).imageTintList = ColorStateList.valueOf(color)
        val heard = ChartProgress.count(pictures, ChartProgress.heard(context))
        card.findViewById<TextView>(R.id.tvChartBadge).text = starred("★ $heard/${pictures.size}", STAR_GOLD)
        card.findViewById<TextView>(R.id.tvChartWords).apply {
            text = getString(R.string.chart_words, pictures.size)
            // A short screen gives this line to the picture
            isVisible = !isShort
        }
        card.findViewById<ProgressBar>(R.id.pbChart).apply {
            max = pictures.size
            progress = heard
            progressTintList = ColorStateList.valueOf(color)
            progressBackgroundTintList = ColorStateList.valueOf(ColorUtils.setAlphaComponent(color, 0x33))
        }
        card.contentDescription = "$title, $heard/${pictures.size}"
        card.stateListAnimator = AnimatorInflater.loadStateListAnimator(card.context, R.animator.press_sink)
        card.setOnClickListener {
            show(Charts.all.indexOf(chart))
            say(title)
        }
        return card
    }

    // ── One chart's pictures ──

    private fun columns(): Int {
        val config = resources.configuration
        return when {
            config.smallestScreenWidthDp < 600 -> 2
            config.orientation == Configuration.ORIENTATION_LANDSCAPE -> 4
            else -> 3
        }
    }

    /**
     * Makes the rows just tall enough that the next one always peeks in at the foot, so the child
     * can see there is more to scroll to.
     */
    private fun sizeRows(grid: RecyclerView) {
        // The screen may have been rebuilt, as on a rotation, while this was waiting its turn
        if (!isAdded) return
        val room = grid.height - grid.paddingTop
        if (room <= 0) return
        val cardWidth = (grid.width - grid.paddingLeft - grid.paddingRight) / columns()
        val wanted = minOf(cardWidth * TALL, dp(TALLEST).toFloat())
        val whole = (room / wanted - PEEK).roundToInt().coerceAtLeast(1)
        adapter.rowHeight = (room / (whole + PEEK)).toInt()
        adapter.notifyDataSetChanged()
    }

    private inner class Holder(card: View) : RecyclerView.ViewHolder(card) {
        val letter: TextView = card.findViewById(R.id.tvWordLetter)
        val speaker: ImageView = card.findViewById(R.id.ivWordSpeaker)
        val picture: ImageView = card.findViewById(R.id.ivWordImage)
        val name: TextView = card.findViewById(R.id.tvWordName)
        val star: TextView = card.findViewById(R.id.tvWordStar)
        val foot: View = card.findViewById(R.id.llWordFoot)
        val wave: WaveView = card.findViewById(R.id.cardWave)
    }

    private inner class PictureAdapter : RecyclerView.Adapter<Holder>() {

        var rowHeight = 0

        override fun getItemCount() = if (rowHeight == 0) 0 else shown.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val card = LayoutInflater.from(parent.context).inflate(R.layout.item_chart_word, parent, false)
            card.clipToOutline = true
            card.stateListAnimator = AnimatorInflater.loadStateListAnimator(card.context, R.animator.press_sink)
            return Holder(card)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = shown[position]
            val card = holder.itemView
            // Neighbouring cards differ in colour
            val color = color(Charts.all[CARD_COLOURS[position % CARD_COLOURS.size]].color)
            val params = card.layoutParams as ViewGroup.MarginLayoutParams
            params.height = rowHeight - params.topMargin - params.bottomMargin
            card.layoutParams = params
            card.background = framed(color, ColorUtils.blendARGB(color(R.color.chart_card_bg), color, 0.09f))

            holder.letter.text = item.name.take(1)
            holder.letter.setTextColor(color)
            holder.speaker.imageTintList = ColorStateList.valueOf(color)
            holder.picture.background = rounded(panel(color), 18).apply { setStroke(dp(2), color(R.color.chart_card_bg)) }
            showPicture(holder.picture, item.drawing)
            holder.name.text = item.name
            holder.foot.background = GradientDrawable().apply {
                setColor(color(R.color.chart_card_bg))
                val round = dp(18).toFloat()
                cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, round, round, round, round)
            }
            holder.wave.ringColor = color
            star(holder, item.id in ChartProgress.heard(requireContext()))
            card.contentDescription = item.name

            card.setOnClickListener {
                stop()
                ChartProgress.add(requireContext(), item.id)
                star(holder, true)
                showDone()
                say(item.name)
            }
        }

        private fun star(holder: Holder, won: Boolean) {
            holder.star.text = if (won) "★" else "☆"
            holder.star.setTextColor(if (won) STAR_GOLD else color(R.color.chart_star_off))
        }
    }

    /**
     * Puts a vector picture into [into], drawn at the size a card needs. It is left empty for the
     * moment that takes; a card that has moved on to another picture ignores the late one.
     */
    private fun showPicture(into: ImageView, @DrawableRes drawing: Int) {
        into.tag = drawing
        val ready = bitmaps.get(drawing)
        into.setImageBitmap(ready)
        if (ready != null) return
        val context = requireContext().applicationContext
        val side = minOf(resources.displayMetrics.widthPixels / 2, LARGEST_PICTURE)
        painters.execute {
            // Scrolled past before its turn came
            if (into.tag != drawing) return@execute
            val vector = ContextCompat.getDrawable(context, drawing) ?: return@execute
            val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            vector.setBounds(0, 0, side, side)
            vector.draw(Canvas(bitmap))
            screenThread.post {
                bitmaps.put(drawing, bitmap)
                if (into.tag == drawing) into.setImageBitmap(bitmap)
            }
        }
    }

    private fun color(res: Int) = ContextCompat.getColor(requireContext(), res)

    /** The pale panel a picture sits on. */
    private fun panel(color: Int) = ColorUtils.blendARGB(color(R.color.chart_panel_base), color, 0.13f)

    /** A coloured edge round [fill], thicker along the bottom like a card standing on it. */
    private fun framed(edge: Int, fill: Int) = LayerDrawable(arrayOf(rounded(edge, 22), rounded(fill, 20))).apply {
        setLayerInset(1, dp(2), dp(2), dp(2), dp(5))
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    /** [text] with its first character, a star, in [color]. */
    private fun starred(text: String, color: Int) = SpannableString(text).apply {
        setSpan(ForegroundColorSpan(color), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    // ── Speaking ──

    private fun say(text: String): Unit = whenReady({ say(text) }) { engine ->
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, text)
    }

    /** Says every picture's name in turn, scrolling to each. */
    private fun playAll() {
        if (shown.isEmpty()) return
        setPlaying(true)
        whenReady({ playAll() }) { engine ->
            round++
            var mode = TextToSpeech.QUEUE_FLUSH
            shown.forEachIndexed { index, item ->
                engine.speak(item.name, mode, null, "$round:$index")
                mode = TextToSpeech.QUEUE_ADD
                engine.playSilentUtterance(PAUSE_MS, TextToSpeech.QUEUE_ADD, null)
            }
        }
    }

    /** Runs [then] with the voice, starting it first if need be and calling [again] once it is up. */
    private fun whenReady(again: () -> Unit, then: (TextToSpeech) -> Unit) {
        val engine = tts
        if (engine == null) {
            startVoice(again)
            return
        }
        if (!ttsReady) {
            waiting = again
            return
        }
        if (engine.setLanguage(english.locales.first()) < TextToSpeech.LANG_AVAILABLE) {
            Toast.makeText(requireContext(), getString(R.string.voice_missing, english.name), Toast.LENGTH_LONG).show()
            setPlaying(false)
            return
        }
        warnIfQuiet(again)
        then(engine)
    }

    private fun startVoice(then: () -> Unit) {
        waiting = then
        tts = TextToSpeech(requireContext()) { status ->
            if (status != TextToSpeech.SUCCESS) {
                context?.let { Toast.makeText(it, R.string.speech_not_ready, Toast.LENGTH_SHORT).show() }
                setPlaying(false)
                return@TextToSpeech
            }
            ttsReady = true
            tts?.setSpeechRate(SPEECH_RATE)
            tts?.setOnUtteranceProgressListener(listener)
            val next = waiting
            waiting = null
            if (isAdded && onScreen) next?.invoke()
        }
    }

    /** Moves the grid along with Play All. */
    private val listener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String) = follow(utteranceId) { index ->
            val grid = view?.findViewById<RecyclerView>(R.id.rvChart) ?: return@follow
            grid.smoothScrollToPosition(index)
            (grid.findViewHolderForAdapterPosition(index) as? Holder)?.wave?.splash()
        }

        override fun onDone(utteranceId: String) = follow(utteranceId) { index ->
            if (index == shown.lastIndex) setPlaying(false)
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String) = Unit

        private fun follow(id: String, then: (Int) -> Unit) {
            val parts = id.split(":")
            val of = parts[0].toIntOrNull() ?: return
            val index = parts.getOrNull(1)?.toIntOrNull() ?: return
            view?.post { if (of == round && playing) then(index) }
        }
    }

    private fun setPlaying(on: Boolean) {
        playing = on
        val button = view?.findViewById<TextView>(R.id.btnPlayAll) ?: return
        button.setText(if (on) R.string.chart_stop else R.string.chart_play_all)
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(if (on) R.drawable.ic_stop_circle else R.drawable.ic_play_circle, 0, 0, 0)
    }

    private fun stop() {
        round++
        waiting = null
        tts?.stop()
        volumeBar?.dismiss()
        setPlaying(false)
    }

    /** Says once that the sound is off or very low, with a button to turn it up. */
    private fun warnIfQuiet(sayAgain: () -> Unit) {
        val audio = context?.getSystemService(AudioManager::class.java) ?: return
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
        volumeBar = Snackbar.make(view ?: return, message, VOLUME_BAR_MS)
            .setAction(R.string.turn_up) {
                audio.turnUp(level)
                sayAgain()
            }
            .also { it.show() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_OPEN, open)
    }

    override fun onPause() {
        stop()
        super.onPause()
    }

    override fun onDestroy() {
        painters.shutdownNow()
        super.onDestroy()
    }

    override fun onDestroyView() {
        tts?.shutdown()
        tts = null
        ttsReady = false
        super.onDestroyView()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val LIST = -1
        /** The chart whose colour each card takes, in turn: pink, amber, orange, blue, indigo, green. */
        val CARD_COLOURS = intArrayOf(0, 4, 3, 2, 5, 1)
        const val SHORT_SCREEN_DP = 700
        /** A picture card is about this much taller than it is wide, up to [TALLEST] dp. */
        const val TALL = 1.3f
        const val TALLEST = 320
        /** How much of the next row shows below the last whole one. */
        const val PEEK = 0.3f
        /** How many cards fill the screen: the kinds every class has. */
        const val SIX = 6
        const val KEPT_BYTES = 32 * 1024 * 1024
        const val LARGEST_PICTURE = 640
        val STAR_GOLD = 0xFFE59500.toInt()
        const val PAUSE_MS = 500L
        const val SPEECH_RATE = 0.85f
        const val VOLUME_BAR_MS = 10_000
        const val KEY_OPEN = "chart_open"
    }
}
