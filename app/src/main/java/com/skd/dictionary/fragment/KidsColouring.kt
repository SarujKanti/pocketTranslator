package com.skd.dictionary.fragment

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.AppCompatImageButton
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.widget.ImageViewCompat
import androidx.core.widget.TextViewCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.skd.dictionary.R
import com.skd.dictionary.utils.ClipPlayer
import com.skd.dictionary.utils.ColourName
import com.skd.dictionary.utils.ColourNames
import com.skd.dictionary.utils.KidRecord
import com.skd.dictionary.utils.Sketch
import com.skd.dictionary.utils.Sketches
import com.skd.dictionary.utils.SpellStep
import com.skd.dictionary.utils.Spelling
import com.skd.dictionary.utils.TvSupport
import com.skd.dictionary.view.ConfettiView
import com.skd.dictionary.view.CrayonView
import com.skd.dictionary.view.SketchView
import java.util.Locale

/**
 * The Colouring screen of Nursery, LKG and UKG. On top, one card: twenty colours to hear and spell
 * (Nursery and LKG each have their own twenty), or for UKG the colours two paints make. Below,
 * "Colour Items": the class's pictures to colour with a finger. The opened page is laid over [parent].
 */
class KidsColouring(
    private val parent: FrameLayout,
    private val clips: ClipPlayer,
    /** A page was opened or closed. */
    private val onChanged: () -> Unit,
    private val warnIfQuiet: () -> Unit,
) {
    private val context = parent.context
    private val density = context.resources.displayMetrics.density
    /** The class whose screen this is: "nursery", "lkg" or "ukg". */
    var level = "nursery"

    private val sketches get() = Sketches.all(context, level)
    private val mixing get() = level == "ukg"
    private val names get() = if (level == "lkg") ColourNames.MORE else ColourNames.ALL
    private val medium = ResourcesCompat.getFont(context, R.font.inter_600)

    private var page: View? = null
    private var sketchView: SketchView? = null
    private var openName: String? = null

    val isOpen get() = page != null

    private fun dp(v: Float) = (v * density).toInt()
    private fun dp(v: Int) = (v * density).toInt()
    private fun colour(id: Int) = ContextCompat.getColor(context, id)

    private fun label(words: CharSequence, size: Float, colourId: Int = R.color.text_primary, strong: Boolean = true) =
        AppCompatTextView(context).apply {
            text = words
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            setTextColor(colour(colourId))
            if (strong) typeface = medium
        }

    /** A soft white card that darkens a little when pressed. */
    private fun card(view: View, radius: Int = 22) {
        val shape = GradientDrawable().apply {
            setColor(colour(R.color.surface))
            cornerRadius = dp(radius).toFloat()
        }
        view.background = RippleDrawable(ColorStateList.valueOf(0x1F000000), shape, null)
        view.elevation = dp(2).toFloat()
        view.isClickable = true
        view.isFocusable = true
    }

    // ── The two sections ──

    fun hub() = Hub()

    /** The grid for [hub]: pictures two to a row on a phone, more on wider screens. */
    fun hubLayout(): GridLayoutManager {
        val columns = (context.resources.configuration.screenWidthDp / 170).coerceIn(2, 6)
        return GridLayoutManager(context, columns).apply {
            spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int) = if (position < FIRST_PICTURE) columns else 1
            }
        }
    }

    inner class Hub : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        override fun getItemCount() = FIRST_PICTURE + sketches.size

        override fun getItemViewType(position: Int) = when (position) {
            0, 2 -> TYPE_HEADING
            1 -> if (mixing) TYPE_MIX else TYPE_NAMES
            else -> TYPE_PICTURE
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val view = when (viewType) {
                TYPE_HEADING -> heading()
                TYPE_NAMES -> namesCard()
                TYPE_MIX -> mixCard()
                else -> pictureCard()
            }
            return object : RecyclerView.ViewHolder(view) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (getItemViewType(position)) {
                TYPE_HEADING -> {
                    val box = holder.itemView as LinearLayout
                    val (title, about) = when {
                        position != 0 -> R.string.colour_items_title to R.string.colour_items_about
                        mixing -> R.string.colour_mix_title to R.string.colour_mix_about
                        level == "lkg" -> R.string.colour_names_title to R.string.colour_more_about
                        else -> R.string.colour_names_title to R.string.colour_names_about
                    }
                    (box.getChildAt(0) as TextView).setText(title)
                    (box.getChildAt(1) as TextView).setText(about)
                }
                TYPE_PICTURE -> {
                    val box = holder.itemView as LinearLayout
                    val sketch = sketches[position - FIRST_PICTURE]
                    (box.getChildAt(0) as SketchView).show(sketch)
                    (box.getChildAt(1) as TextView).text = sketch.title
                    box.contentDescription = sketch.title
                    box.setOnClickListener { openSketch(sketch.name) }
                }
            }
        }

        private fun heading() = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), dp(10), dp(6), dp(6))
            layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
            addView(label("", 21f))
            addView(label("", 13f, R.color.text_secondary, strong = false))
        }

        private fun namesCard() = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            card(this)
            setPadding(dp(16), dp(16), dp(16), dp(14))
            // All twenty colours in two rows, as a paint box shows them
            names.chunked(10).forEach { line ->
                val row = LinearLayout(context)
                line.forEach { c ->
                    row.addView(Swatch(c.argb), LinearLayout.LayoutParams(0, dp(24), 1f).apply {
                        setMargins(dp(2), dp(2), dp(2), dp(2))
                    })
                }
                addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            }
            addView(cardName(R.string.colour_names_card), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
            layoutParams = cardAcross()
            setOnClickListener { openNames() }
        }

        /** Three mixes as a taste of what is inside. */
        private fun mixCard() = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            card(this)
            setPadding(dp(16), dp(16), dp(16), dp(14))
            ColourNames.MIXES.take(3).forEach { mix ->
                val row = LinearLayout(context).apply { gravity = Gravity.CENTER }
                row.addView(Swatch(mix.first.argb), LinearLayout.LayoutParams(dp(30), dp(30)))
                row.addView(sign("+", 20f), LinearLayout.LayoutParams(dp(40), WRAP_CONTENT))
                row.addView(Swatch(mix.second.argb), LinearLayout.LayoutParams(dp(30), dp(30)))
                row.addView(sign("=", 20f), LinearLayout.LayoutParams(dp(40), WRAP_CONTENT))
                row.addView(Swatch(mix.makes.argb), LinearLayout.LayoutParams(dp(30), dp(30)))
                addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(6) })
            }
            addView(cardName(R.string.colour_mix_card), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(6) })
            layoutParams = cardAcross()
            setOnClickListener { openNames() }
        }

        private fun cardName(words: Int) = label(context.getString(words), 18f).apply {
            setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_chevron_right, 0)
            TextViewCompat.setCompoundDrawableTintList(this, ColorStateList.valueOf(colour(R.color.text_secondary)))
            gravity = Gravity.CENTER_VERTICAL
        }

        private fun cardAcross() = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            setMargins(dp(5), dp(2), dp(5), dp(8))
        }

        private fun pictureCard() = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            card(this)
            setPadding(dp(8), dp(8), dp(8), dp(10))
            val picture = SketchView(context, coloured = true).apply {
                background = GradientDrawable().apply {
                    setColor(Color.WHITE)
                    cornerRadius = dp(16).toFloat()
                }
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            addView(picture, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(label("", 15f).apply {
                gravity = Gravity.CENTER
                maxLines = 1
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })
            layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                setMargins(dp(5), dp(5), dp(5), dp(5))
            }
        }
    }

    /** One pot of paint. */
    private inner class Swatch(argb: Int) : View(context) {
        init {
            background = paintOf(argb, radius = 99)
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
    }

    private fun sign(words: String, size: Float) = label(words, size, R.color.text_secondary).apply {
        gravity = Gravity.CENTER
    }

    /** [argb] as glossy paint, with an edge so white and cream still show. */
    private fun paintOf(argb: Int, radius: Int) = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(blend(argb, Color.WHITE, 0.22f), argb),
    ).apply {
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), 0x33000000)
    }

    private fun blend(from: Int, to: Int, by: Float): Int {
        fun mix(shift: Int) = ((from shr shift and 255) * (1 - by) + (to shr shift and 255) * by).toInt()
        return Color.rgb(mix(16), mix(8), mix(0))
    }

    // ── Pages ──

    private fun show(content: View) {
        page?.let(parent::removeView)
        val frame = FrameLayout(context).apply {
            setBackgroundResource(R.drawable.bg_app)
            isClickable = true
            addView(content, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
        parent.addView(frame, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        page = frame
        onChanged()
    }

    /** Back from the open page to the two sections. */
    fun close() {
        val open = page ?: return
        stop()
        if (openName != null) KidRecord.end(context)
        parent.removeView(open)
        page = null
        sketchView = null
        openName = null
        onChanged()
    }

    // ── Colour Names ──

    private var spellingViews = mapOf<String, TextView>()
    private var colourCards = mapOf<String, View>()
    private var spoken: String? = null

    /** A blue ring round the card of the colour being said. */
    private fun ring(card: View, on: Boolean) {
        val shape = (card.background as RippleDrawable).getDrawable(0) as GradientDrawable
        shape.setStroke(if (on) dp(3) else 0, ACCENT)
        card.isSelected = on
    }

    fun openNames() {
        close()
        val spellings = mutableMapOf<String, TextView>()
        val cards = mutableMapOf<String, View>()
        spellingViews = spellings
        colourCards = cards
        spoken = null
        val shown = names
        val grid = RecyclerView(context).apply {
            // A mix needs the width of two colour cards
            val each = if (mixing) 360 else 180
            val columns = (context.resources.configuration.screenWidthDp / each).coerceIn(if (mixing) 1 else 2, if (mixing) 3 else 5)
            layoutManager = GridLayoutManager(context, columns)
            clipToPadding = false
            setPadding(dp(11), dp(8), dp(11), dp(12))
            itemAnimator = null
            adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                override fun getItemCount() = if (mixing) ColourNames.MIXES.size else shown.size
                override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                    object : RecyclerView.ViewHolder(if (mixing) mixedCard() else colourCard()) {}

                override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                    val mix = if (mixing) ColourNames.MIXES[position] else null
                    val c = mix?.makes ?: shown[position]
                    val box = holder.itemView as LinearLayout
                    if (mix == null) {
                        box.getChildAt(0).background = paintOf(c.argb, radius = 18)
                        (box.getChildAt(1) as TextView).text = c.name
                    } else {
                        // The two paints, then the colour they make
                        val row = box.getChildAt(0) as LinearLayout
                        listOf(mix.first, mix.second, mix.makes).forEachIndexed { i, paint ->
                            val pot = row.getChildAt(i * 2) as LinearLayout
                            pot.getChildAt(0).background = paintOf(paint.argb, radius = 99)
                            (pot.getChildAt(1) as TextView).text = paint.name
                        }
                    }
                    val spelling = box.getChildAt(box.childCount - 1) as TextView
                    spelling.text = c.spelled
                    // A card taken over from another colour no longer stands for it
                    spellings.values.remove(spelling)
                    cards.values.remove(box)
                    spellings[c.name] = spelling
                    cards[c.name] = box
                    ring(box, c.name == spoken)
                    box.contentDescription = mix?.said ?: c.name
                    box.setOnClickListener { say(c, mix?.said) }
                }
            }
        }
        show(grid)
    }

    private fun colourCard() = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        card(this)
        setPadding(dp(8), dp(8), dp(8), dp(10))
        addView(View(context), LinearLayout.LayoutParams(MATCH_PARENT, dp(86)))
        addView(label("", 18f).apply {
            gravity = Gravity.CENTER
            maxLines = 1
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })
        addView(label("", 14f, R.color.text_secondary).apply {
            gravity = Gravity.CENTER
            maxLines = 1
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(this, 8, 14, 1, TypedValue.COMPLEX_UNIT_SP)
        }, LinearLayout.LayoutParams(MATCH_PARENT, dp(28)))
        layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            setMargins(dp(5), dp(5), dp(5), dp(5))
        }
    }

    private fun mixedCard() = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        card(this)
        setPadding(dp(10), dp(14), dp(10), dp(10))
        val row = LinearLayout(context)
        listOf("+", "=", null).forEach { after ->
            val pot = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                addView(View(context), LinearLayout.LayoutParams(dp(60), dp(60)))
                addView(label("", 14f).apply {
                    gravity = Gravity.CENTER
                    maxLines = 1
                    TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(this, 9, 14, 1, TypedValue.COMPLEX_UNIT_SP)
                }, LinearLayout.LayoutParams(MATCH_PARENT, dp(24)).apply { topMargin = dp(6) })
            }
            row.addView(pot, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            if (after != null) row.addView(sign(after, 26f), LinearLayout.LayoutParams(dp(24), dp(60)))
        }
        addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(label("", 14f, R.color.text_secondary).apply {
            gravity = Gravity.CENTER
            maxLines = 1
        }, LinearLayout.LayoutParams(MATCH_PARENT, dp(28)))
        layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            setMargins(dp(5), dp(5), dp(5), dp(5))
        }
    }

    /** Lights the letters being spelled of [c]; none when [step] is null. */
    private fun light(c: ColourName, step: SpellStep?) {
        val view = spellingViews[c.name] ?: return
        if (step == null) {
            view.text = c.spelled
            return
        }
        val from = c.spelledAt(step.places.first)
        val to = c.spelledAt(step.places.last) + 1
        view.text = SpannableString(c.spelled).apply {
            setSpan(ForegroundColorSpan(colour(R.color.text_primary)), from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(RelativeSizeSpan(1.4f), from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    // ── Colour Items ──

    fun openSketch(name: String, strokes: IntArray? = null) {
        val sketch = sketches.firstOrNull { it.name == name } ?: return
        close()
        openName = name
        show(sketchPage(sketch, strokes))
        KidRecord.begin(context, KidRecord.COLOURING)
        sayLine(sketch.title)
    }

    private fun sketchPage(sketch: Sketch, strokes: IntArray?): View {
        val side = context.resources.getDimensionPixelSize(R.dimen.home_side_padding)
        val canvas = SketchView(context, coloured = false).apply {
            isFocusable = TvSupport.isTv(context)
            contentDescription = sketch.title
        }
        sketchView = canvas

        // The picture as it could look, its name, the rubber and a fresh start
        val top = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(side, dp(6), side, dp(8))
        }
        top.addView(SketchView(context, coloured = true).apply {
            show(sketch)
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(14).toFloat()
            }
            elevation = dp(2).toFloat()
        }, LinearLayout.LayoutParams(dp(76), dp(76)))
        val words = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setOnClickListener { sayLine(sketch.title) }
        }
        words.addView(label(sketch.title, 21f).apply { maxLines = 2 })
        words.addView(label(context.getString(R.string.colour_sketch_about), 12.5f, R.color.text_secondary, strong = false))
        top.addView(words, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(12) })
        val rubber = tool(R.drawable.ic_eraser, R.string.colour_rubber)
        val fresh = tool(R.drawable.ic_refresh, R.string.colour_start_again)
        top.addView(rubber, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(6) })
        top.addView(fresh, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(8) })

        val paper = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                setColor(colour(R.color.colour_paper))
                cornerRadius = dp(26).toFloat()
            }
            elevation = dp(3).toFloat()
            setPadding(dp(4), dp(4), dp(4), dp(4))
            addView(canvas, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }

        // The crayons, the picture's own colours first so they are at hand
        val own = sketch.parts.filter { it.paintable && it.argb != Color.WHITE }.map { ColourNames.nearest(it.argb) }.distinct()
        val crayons = own + (ColourNames.ALL - own.toSet())
        val views = mutableListOf<CrayonView>()
        fun rubberLook(on: Boolean) {
            rubber.isSelected = on
            ImageViewCompat.setImageTintList(rubber, ColorStateList.valueOf(if (on) Color.WHITE else colour(R.color.text_primary)))
            (rubber.background as GradientDrawable).setColor(if (on) ACCENT else colour(R.color.surface))
        }
        fun choose(c: ColourName) {
            canvas.crayon = c.argb
            canvas.erasing = false
            rubberLook(false)
            views.forEach { it.chosen = it.tag == c.name }
        }
        val row = LinearLayout(context).apply { setPadding(dp(10), dp(6), dp(10), 0) }
        crayons.forEach { c ->
            val crayon = CrayonView(context, c.argb).apply {
                tag = c.name
                contentDescription = c.name
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    choose(c)
                    sayLine(c.name)
                }
            }
            views += crayon
            row.addView(crayon, LinearLayout.LayoutParams(dp(44), dp(82)).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            })
        }
        val tray = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            // A fading end says there are more crayons that way
            isHorizontalFadingEdgeEnabled = true
            setFadingEdgeLength(dp(36))
            addView(row)
        }
        val trayBox = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                setColor(colour(R.color.surface))
                cornerRadius = dp(24).toFloat()
            }
            clipToOutline = true
            elevation = dp(2).toFloat()
            addView(tray)
        }

        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(top, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            // Nearly the full width, for the biggest picture
            addView(paper, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { setMargins(dp(8), 0, dp(8), dp(10)) })
            addView(trayBox, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(side, 0, side, dp(10)) })
        }
        val confetti = ConfettiView(context)

        canvas.show(sketch)
        strokes?.let(canvas::restore)
        choose(crayons.first())
        rubberLook(false)
        rubber.setOnClickListener {
            canvas.erasing = !canvas.erasing
            rubberLook(canvas.erasing)
            views.forEach { it.chosen = !canvas.erasing && it.tag == ColourNames.nearest(canvas.crayon).name }
        }
        fresh.setOnClickListener {
            canvas.clear()
            clips.sound(ClipPlayer.PAGE)
        }
        canvas.onDone = {
            confetti.rain(60)
            clips.sound(ClipPlayer.SPARKLE)
            sayLine(context.getString(R.string.colour_well_done, sketch.title))
        }

        return FrameLayout(context).apply {
            addView(column, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(confetti, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
    }

    private fun tool(icon: Int, name: Int): ImageButton = AppCompatImageButton(context).apply {
        setImageResource(icon)
        ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(colour(R.color.text_primary)))
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(colour(R.color.surface))
        }
        elevation = dp(2).toFloat()
        contentDescription = context.getString(name)
        setPadding(dp(12), dp(12), dp(12), dp(12))
        scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
    }

    // ── Speaking ──

    private var tts: TextToSpeech? = null
    private var ready = false
    private var waiting: (() -> Unit)? = null
    private var turn = 0

    private fun voice(then: () -> Unit) {
        val engine = tts
        if (engine != null) {
            if (ready) then() else waiting = then
            return
        }
        waiting = then
        tts = TextToSpeech(context) { status ->
            if (status != TextToSpeech.SUCCESS) {
                Toast.makeText(context, R.string.speech_not_ready, Toast.LENGTH_SHORT).show()
                return@TextToSpeech
            }
            ready = true
            tts?.let {
                if (it.setLanguage(Locale("en", "IN")) < TextToSpeech.LANG_AVAILABLE) it.language = Locale.ENGLISH
                it.setSpeechRate(0.85f)
                it.setOnUtteranceProgressListener(follow)
            }
            waiting?.invoke()
            waiting = null
        }
    }

    private fun sayLine(words: String) {
        warnIfQuiet()
        clips.stopSpeaking()
        voice {
            turn++
            tts?.speak(words, TextToSpeech.QUEUE_FLUSH, null, "$turn::")
        }
    }

    /** "Red. R, E, D. Red.", with each letter lit as it is said. [first] is said in place of the first "Red". */
    private fun say(c: ColourName, first: String? = null) {
        warnIfQuiet()
        spoken = c.name
        colourCards.forEach { (name, view) -> ring(view, name == c.name) }
        spellingViews.keys.forEach { name -> light(ColourNames.of(name), null) }
        voice {
            val engine = tts ?: return@voice
            turn++
            engine.speak(first ?: c.name, TextToSpeech.QUEUE_FLUSH, null, "$turn:${c.name}:")
            engine.playSilentUtterance(350, TextToSpeech.QUEUE_ADD, null)
            Spelling.steps(c.name).forEachIndexed { i, step ->
                engine.speak(step.said, TextToSpeech.QUEUE_ADD, null, "$turn:${c.name}:$i")
                engine.playSilentUtterance(150, TextToSpeech.QUEUE_ADD, null)
            }
            engine.playSilentUtterance(200, TextToSpeech.QUEUE_ADD, null)
            engine.speak(c.name, TextToSpeech.QUEUE_ADD, null, "$turn:${c.name}:")
        }
    }

    private val follow = object : UtteranceProgressListener() {
        override fun onStart(id: String) {
            val (of, name, step) = id.split(":")
            parent.post {
                if (of.toInt() != turn || name.isEmpty()) return@post
                val c = ColourNames.of(name)
                light(c, step.toIntOrNull()?.let { Spelling.steps(c.name)[it] })
            }
        }

        override fun onDone(id: String) = Unit

        @Deprecated("Deprecated in Java")
        override fun onError(id: String) = Unit
    }

    fun stop() {
        turn++
        waiting = null
        tts?.stop()
    }

    fun release() {
        stop()
        tts?.shutdown()
        tts = null
        ready = false
    }

    // ── Through a turn of the screen ──

    fun save(out: Bundle) {
        if (page == null) return
        val name = openName
        if (name == null) out.putBoolean(KEY_NAMES, true)
        else {
            out.putString(KEY_SKETCH, name)
            out.putIntArray(KEY_STROKES, sketchView?.save())
        }
    }

    fun restore(saved: Bundle) {
        val name = saved.getString(KEY_SKETCH)
        if (name != null) openSketch(name, saved.getIntArray(KEY_STROKES))
        else if (saved.getBoolean(KEY_NAMES)) openNames()
    }

    private companion object {
        /** Before the pictures: a heading, the colour names card and another heading. */
        const val FIRST_PICTURE = 3
        const val TYPE_HEADING = 0
        const val TYPE_NAMES = 1
        const val TYPE_PICTURE = 2
        const val TYPE_MIX = 3
        const val ACCENT = 0xFF1E6FE0.toInt()
        const val KEY_NAMES = "nursery_colour_names"
        const val KEY_SKETCH = "nursery_sketch"
        const val KEY_STROKES = "nursery_strokes"
    }
}
