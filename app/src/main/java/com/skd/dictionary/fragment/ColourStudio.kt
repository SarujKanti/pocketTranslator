package com.skd.dictionary.fragment

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.content.ContextCompat
import androidx.core.view.doOnLayout
import com.skd.dictionary.R
import com.skd.dictionary.utils.ClipPlayer
import com.skd.dictionary.utils.ColourLines
import com.skd.dictionary.utils.DrawingSpec
import com.skd.dictionary.utils.Palette
import com.skd.dictionary.utils.PartSpec
import com.skd.dictionary.utils.TvSupport
import com.skd.dictionary.view.ColourBalloonsView
import com.skd.dictionary.view.ColourPictureView
import com.skd.dictionary.view.ConfettiView
import kotlin.math.min

/**
 * The colour games, laid over [parent]:
 * - [paint] with [Mode.FREE] (Nursery): a black-and-white picture with big parts and crayons; tap a
 *   crayon, then a part, to colour it any colour; each crayon says its colour;
 * - [paint] with [Mode.MATCH] (LKG) and [Mode.MATCH_ALL] (UKG): the coloured picture to look at, the
 *   same picture in black and white, and crayons; colour each part to match the picture;
 * - [pop] (Nursery): pop the balloon of the colour that is said.
 * Each calls its `done` with the number of wrong tries. With [standalone] the games have their own
 * sky and a back button; inside the word games they sit under that screen's top bar ([topRoom]).
 */
class ColourStudio(
    private val parent: FrameLayout,
    private val clips: ClipPlayer,
    private val standalone: Boolean,
    private val topRoom: Int = 0,
    /** Room left at the bottom, where the word games' reading buddy hops. */
    private val bottomRoom: Int = 0,
    private val onBack: () -> Unit = {},
    /** Inside the word games: the ask shown over the game, which the colouring starts below. */
    private val below: View? = null,
) {
    private val context = parent.context
    private val density = context.resources.displayMetrics.density
    private var root: FrameLayout? = null
    private var turn = 0

    val isOpen get() = root != null

    private fun dp(v: Float) = (v * density).toInt()

    /** Builds the empty screen; [build] fills its column once the room it has is known. */
    private fun open(build: (column: LinearLayout, width: Int, height: Int) -> Unit) {
        // A game's ask may have just got new words: wait for its new height before starting under it
        val ask = below
        if (ask != null && ask.isLayoutRequested) {
            val t = ++turn
            ask.doOnLayout { if (t == turn) openNow(build) }
            return
        }
        openNow(build)
    }

    private fun openNow(build: (column: LinearLayout, width: Int, height: Int) -> Unit) {
        close()
        turn++
        val t = turn
        val frame = FrameLayout(context).apply {
            isClickable = true
            if (standalone) setBackgroundResource(R.drawable.bg_play_scene)
        }
        // Inside the word games it starts under their top bar, so its back and hear buttons still work
        parent.addView(frame, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
            topMargin = if (standalone) 0 else maxOf(topRoom, bottomOf(below))
            bottomMargin = if (standalone) 0 else bottomRoom
        })
        root = frame
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val top = if (standalone) dp(60f) else 0
        frame.addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
            topMargin = top
        })
        if (standalone) {
            frame.addView(ImageButton(context).apply {
                setBackgroundResource(R.drawable.bg_round_button_light)
                setImageResource(R.drawable.ic_arrow_back)
                setColorFilter(ContextCompat.getColor(context, R.color.play_blue))
                contentDescription = context.getString(R.string.back)
                setOnClickListener { onBack() }
            }, FrameLayout.LayoutParams(dp(48f), dp(48f)).apply {
                topMargin = dp(8f)
                marginStart = dp(12f)
            })
        }
        frame.addView(ConfettiView(context).apply { tag = CONFETTI }, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
        ))
        // Waits for the real size, so a phone held upright never gets the sideways layout
        frame.doOnLayout {
            if (t != turn || root !== frame) return@doOnLayout
            build(column, frame.width, frame.height - top)
        }
    }

    /** Where [view] ends, measured from the top of [parent], with a little gap; 0 if it isn't shown. */
    private fun bottomOf(view: View?): Int {
        if (view == null || view.visibility != View.VISIBLE || view.height == 0) return 0
        val at = IntArray(2).also { view.getLocationInWindow(it) }
        val from = IntArray(2).also { parent.getLocationInWindow(it) }
        return at[1] - from[1] + view.height + dp(8f)
    }

    fun close() {
        turn++
        root?.let {
            it.findViewWithTag<ColourBalloonsView>(BALLOONS)?.stop()
            parent.removeView(it)
        }
        root = null
    }

    /** Says the ask of the game showing again. */
    fun sayAgain() {
        lastAsk?.let { clips.say(it) }
    }

    // ---- colouring ----------------------------------------------------------------------------

    enum class Mode { FREE, MATCH, MATCH_ALL }

    /**
     * Colour [drawing] in. FREE takes any colour (Nursery); MATCH copies the coloured picture with
     * the picture's own colours and two more crayons (LKG); MATCH_ALL with every crayon (UKG).
     */
    fun paint(drawing: DrawingSpec, mode: Mode, done: (Int) -> Unit) {
        val thing = drawing.thing
        val free = mode == Mode.FREE
        val toPaint = drawing.parts.withIndex().filter { (_, p) -> p.kind == PartSpec.PAINT && (free || p.colour != "white") }
        val needed = toPaint.map { it.value.colour }.distinct()
        val crayons = when (mode) {
            Mode.FREE -> FREE_CRAYONS
            Mode.MATCH_ALL -> Palette.COLOURS.keys.filter { it != "white" }
            Mode.MATCH -> (needed + Palette.FIRST.filter { it !in needed && it != "white" }.shuffled().take(2)).shuffled()
        }
        open { column, width, height ->
            val ask = if (free) ColourLines.askFree(thing) else ColourLines.askPaint(thing)
            showAsk(column, ask)
            // The screen's shape decides, not the room left under a game's ask: upright phones
            // get the upright layout even when that room is short and wide
            val wide = parent.width > parent.height * 1.15f && width > height
            var picked: String? = null
            var misses = 0
            val missesOn = mutableMapOf<Int, Int>()
            val reference = ColourPictureView(context).apply { show(drawing, coloured = true) }
            val canvas = ColourPictureView(context).apply {
                this.free = free
                show(drawing, coloured = false)
            }
            var finishing = 0
            val crayonViews = mutableListOf<View>()

            fun choose(c: String, view: View) {
                picked = c
                crayonViews.forEach { v ->
                    val on = v.tag == c
                    v.animate().scaleX(if (on) 1.15f else 1f).scaleY(if (on) 1.15f else 1f).translationY(if (on) -dp(6f).toFloat() else 0f).setDuration(160).start()
                    v.background = blob(v.tag as String, oval = false, selected = on)
                }
                clips.say(c)
            }

            canvas.onPartTapped = tap@{ index ->
                val colour = picked
                if (colour == null) {
                    clips.say(ColourLines.PICK_FIRST)
                    crayonViews.forEach(::bounce)
                    return@tap
                }
                if (free) {
                    // Any colour is right, and a part may be coloured again
                    if (canvas.colourOf(index) == colour) return@tap
                    canvas.fill(index, colour)
                    clips.sound(ClipPlayer.POP)
                    if (toPaint.all { canvas.colourOf(it.index) != null }) {
                        // All coloured: a moment to change a colour, then the picture is praised
                        val mark = ++finishing
                        later(1600) {
                            if (mark != finishing) return@later
                            clips.sound(ClipPlayer.SPARKLE)
                            (root?.findViewWithTag<ConfettiView>(CONFETTI))?.rain(60)
                            bounce(canvas)
                            clips.say(ColourLines.DONE_FREE) { later(700) { done(0) } }
                        }
                    }
                    return@tap
                }
                if (canvas.colourOf(index) == drawing.parts[index].colour) return@tap
                if (colour == drawing.parts[index].colour) {
                    canvas.fill(index, colour)
                    canvas.stopHint()
                    reference.stopHint()
                    clips.sound(ClipPlayer.POP)
                    val left = toPaint.count { canvas.colourOf(it.index) != it.value.colour }
                    if (left == 0) {
                        clips.sound(ClipPlayer.SPARKLE)
                        (root?.findViewWithTag<ConfettiView>(CONFETTI))?.rain(60)
                        bounce(canvas)
                        clips.say(ColourLines.donePaint(thing)) { later(700) { done(misses) } }
                    }
                } else {
                    misses++
                    val n = (missesOn[index] ?: 0) + 1
                    missesOn[index] = n
                    canvas.flash(index, colour)
                    clips.sound(ClipPlayer.BOOP)
                    clips.say(ColourLines.TRY_ANOTHER)
                    // After two wrong crayons on a part, the picture shows the part and its crayon bounces
                    reference.hint(index)
                    if (n >= 2) {
                        canvas.hint(index)
                        crayonViews.firstOrNull { it.tag == drawing.parts[index].colour }?.let(::bounce)
                    }
                }
            }

            // Sideways the crayons stand three to a row in their own column, sized to the height
            val wideRows = (crayons.size + 2) / 3
            // Upright the crayons share out evenly over as few rows as fit, at most six to a row
            val uprightRows = (crayons.size + 5) / 6
            val perRow = if (wide) 3 else (crayons.size + uprightRows - 1) / uprightRows
            val crayonSize = if (wide) min(dp(54f), (((height - dp(24f)) / wideRows - dp(12f)) / 1.25f).toInt())
            else min(dp(if (free) 60f else 48f), (width - dp(24f)) / perRow - dp(10f))
            val box = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
            }
            crayons.chunked(perRow).forEach { line ->
                val row = LinearLayout(context).apply { gravity = Gravity.CENTER }
                for (c in line) {
                    val v = AppCompatTextView(context).apply {
                        tag = c
                        background = blob(c, oval = false)
                        contentDescription = c
                        isClickable = true
                        isFocusable = true
                        setOnClickListener { choose(c, this) }
                    }
                    crayonViews += v
                    row.addView(v, LinearLayout.LayoutParams(crayonSize, (crayonSize * (if (wide) 1.25f else 1.15f)).toInt()).apply {
                        setMargins(dp(5f), dp(5f), dp(5f), dp(5f))
                    })
                }
                box.addView(row)
            }

            if (wide) {
                // Sideways (a phone on its side, a tablet, a TV): the picture to copy on the left,
                // the paper in the middle and the crayons on the right, all in the screen's height
                val row = LinearLayout(context).apply { gravity = Gravity.CENTER }
                val boxWidth = 3 * (crayonSize + dp(10f))
                val share = 1.6f
                // The ask stands above the picture on the screen of its own
                val askRoom = if (standalone) dp(64f) else 0
                val side = min((height - askRoom - dp(16f)).toFloat(), (width - boxWidth - dp(72f)) / share).toInt().coerceAtLeast(dp(120f))
                val left = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                }
                left.addView(lookLabel(free).apply {
                    gravity = Gravity.CENTER
                    maxWidth = (side * 0.6f).toInt().coerceAtLeast(dp(110f))
                })
                left.addView(reference, LinearLayout.LayoutParams((side * 0.45f).toInt(), (side * 0.45f).toInt()).apply {
                    topMargin = dp(6f)
                })
                row.addView(left)
                row.addView(canvas, LinearLayout.LayoutParams(side, side).apply { setMargins(dp(16f), 0, dp(16f), 0) })
                row.addView(box)
                column.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            } else {
                // Upright: the coloured picture to look at, the paper taking all the room left, and
                // the crayons under it. The paper keeps itself square in the middle of its room.
                // The paper keeps at least about 150dp: on a short room the picture to look at shrinks first
                val crayonRows = (crayons.size + perRow - 1) / perRow
                val fixed = crayonRows * ((crayonSize * 1.15f).toInt() + dp(10f)) + dp(34f)
                val small = (height * 0.2f).toInt().coerceIn(dp(72f), dp(130f))
                    .coerceAtMost(height - fixed - dp(150f)).coerceAtLeast(dp(48f))
                val top = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
                top.addView(lookLabel(free))
                top.addView(reference, LinearLayout.LayoutParams(small, small).apply { marginStart = dp(10f) })
                column.addView(top, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(6f)
                })
                column.addView(canvas, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                    setMargins(dp(16f), dp(8f), dp(16f), dp(4f))
                })
                column.addView(box, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8f)
                })
            }
            // On a TV the remote starts on the crayons: pick one, then go up to the picture
            if (TvSupport.isTv(context)) crayonViews.firstOrNull()?.let { first ->
                first.isFocusable = true
                first.post { first.requestFocus() }
            }
            clips.say(ask)
        }
    }

    /** The words beside the coloured picture: copy it, or (free colouring) an idea to start from. */
    private fun lookLabel(free: Boolean = false) = AppCompatTextView(context).apply {
        text = context.getString(if (free) R.string.colour_idea else R.string.colour_look)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(0xFF1A2433.toInt())
        background = ContextCompat.getDrawable(context, R.drawable.bg_coming_soon)
        setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
    }

    // ---- colour balloons --------------------------------------------------------------------

    /** One round: pop the balloon of [colour] among [others]. */
    fun pop(colour: String, others: List<String>, done: (Int) -> Unit) {
        open { column, _, _ ->
            val ask = ColourLines.askPop(colour)
            showAsk(column, ask)
            var misses = 0
            var finished = false
            val sky = ColourBalloonsView(context).apply { tag = BALLOONS }
            sky.onTap = { c ->
                if (finished) false
                else if (c == colour) {
                    finished = true
                    clips.sound(ClipPlayer.POP)
                    clips.say(c) { later(600) { done(misses) } }
                    true
                } else {
                    misses++
                    clips.sound(ClipPlayer.BOOP)
                    clips.say(ColourLines.notThat(c))
                    if (misses >= 2) sky.showHelp(colour)
                    false
                }
            }
            column.addView(sky, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            sky.start((listOf(colour) + others).shuffled())
            if (TvSupport.isTv(context)) sky.post { sky.requestFocus() }
            clips.say(ask)
        }
    }

    // ---- pieces -------------------------------------------------------------------------------

    private var lastAsk: String? = null

    /** Inside the word games their own prompt bar shows the ask, so only the standalone screen adds one. */
    private fun showAsk(column: LinearLayout, ask: String) {
        lastAsk = ask
        if (standalone) column.addView(prompt(ask))
    }

    private fun prompt(words: String) = AppCompatTextView(context).apply {
        tag = PROMPT
        text = words
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(ContextCompat.getColor(context, R.color.play_on_sun))
        setBackgroundResource(R.drawable.bg_coming_soon)
        setPadding(dp(18f), dp(8f), dp(18f), dp(8f))
        isClickable = true
        setOnClickListener { clips.say(words) }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(16f)
            marginEnd = dp(16f)
        }
        scaleX = 0.6f
        scaleY = 0.6f
        animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(OvershootInterpolator(2.5f)).start()
    }

    /** A pot of paint (round) or a crayon (a rounded bar) of [colour]. */
    private fun blob(colour: String, oval: Boolean, selected: Boolean = false) = GradientDrawable().apply {
        if (oval) shape = GradientDrawable.OVAL else cornerRadius = dp(14f).toFloat()
        setColor(Palette.of(colour))
        setStroke(if (selected) dp(5f) else dp(3f), if (selected) 0xFFFFB300.toInt() else 0xFF262626.toInt())
    }

    private fun bounce(view: View) {
        view.animate().scaleX(1.2f).scaleY(1.2f).setDuration(150).withEndAction {
            view.animate().scaleX(1f).scaleY(1f).setDuration(200).start()
        }.start()
    }

    /** Runs [then] after [ms], unless the game was closed or changed since. */
    private fun later(ms: Long, then: () -> Unit) {
        val t = turn
        parent.postDelayed({ if (t == turn && root != null) then() }, ms)
    }

    companion object {
        private const val PROMPT = "colour_prompt"
        private const val CONFETTI = "colour_confetti"
        private const val BALLOONS = "colour_balloons"
        /** Nursery's crayons: the colours the pre-school syllabus names first, big and few. */
        // Nursery (age 3-4) learns red, blue and yellow first, then a few more common colours, so its
        // free colouring has six big crayons in one row
        private val FREE_CRAYONS = listOf("red", "blue", "yellow", "green", "orange", "brown")
    }
}
