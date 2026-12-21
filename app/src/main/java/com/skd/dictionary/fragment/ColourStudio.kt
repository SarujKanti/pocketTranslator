package com.skd.dictionary.fragment

import android.animation.ObjectAnimator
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
import com.skd.dictionary.R
import com.skd.dictionary.utils.ClipPlayer
import com.skd.dictionary.utils.ColourLines
import com.skd.dictionary.utils.DrawingSpec
import com.skd.dictionary.utils.Palette
import com.skd.dictionary.utils.PartSpec
import com.skd.dictionary.view.ColourBalloonsView
import com.skd.dictionary.view.ColourPictureView
import com.skd.dictionary.view.ConfettiView
import kotlin.math.min

/**
 * The colour games, laid over [parent]:
 * - [name] (Nursery): a coloured picture, and three pots of paint; tap the picture's colour;
 * - [paint] (LKG, UKG): the coloured picture to look at, the same picture in black and white, and
 *   crayons; colour each part to match the picture;
 * - [pop] (Nursery): pop the balloon of the colour that is said.
 * Each calls its `done` with the number of wrong tries. With [standalone] the games have their own
 * sky and a back button; inside the word games they sit under that screen's top bar ([topRoom]).
 */
class ColourStudio(
    private val parent: FrameLayout,
    private val clips: ClipPlayer,
    private val standalone: Boolean,
    private val topRoom: Int = 0,
    private val onBack: () -> Unit = {},
) {
    private val context = parent.context
    private val density = context.resources.displayMetrics.density
    private var root: FrameLayout? = null
    private var turn = 0

    val isOpen get() = root != null

    private fun dp(v: Float) = (v * density).toInt()

    /** Builds the empty screen; [build] fills its column once the room it has is known. */
    private fun open(build: (column: LinearLayout, width: Int, height: Int) -> Unit) {
        close()
        turn++
        val t = turn
        val frame = FrameLayout(context).apply {
            isClickable = true
            if (standalone) setBackgroundResource(R.drawable.bg_play_scene)
        }
        parent.addView(frame, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root = frame
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val top = if (standalone) dp(60f) else topRoom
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
        frame.post {
            if (t != turn || root !== frame) return@post
            build(column, frame.width, frame.height - top)
        }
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
        root?.findViewWithTag<TextView>(PROMPT)?.let { clips.say(it.text.toString()) }
    }

    // ---- name the colour --------------------------------------------------------------------

    fun name(drawing: DrawingSpec, done: (Int) -> Unit) {
        val colour = drawing.mainColour
        val thing = drawing.thing
        open { column, width, height ->
            val ask = ColourLines.askName(thing)
            column.addView(prompt(ask))
            val side = min(width * 0.62f, height * 0.42f).toInt()
            val picture = ColourPictureView(context).apply { show(drawing, coloured = true) }
            column.addView(picture, LinearLayout.LayoutParams(side, side).apply { topMargin = dp(12f) })
            val choices = (listOf(colour) + otherColours(colour, drawing, 2)).shuffled()
            var misses = 0
            var finished = false
            val row = LinearLayout(context).apply { gravity = Gravity.CENTER }
            val pot = min(dp(86f), (width - dp(48f)) / 3 - dp(16f))
            for (c in choices) {
                val cell = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    isClickable = true
                    isFocusable = true
                    contentDescription = c
                }
                cell.addView(View(context).apply { background = blob(c, oval = true) }, LinearLayout.LayoutParams(pot, pot))
                cell.addView(label(c))
                cell.setOnClickListener { view ->
                    if (finished) return@setOnClickListener
                    if (c == colour) {
                        finished = true
                        clips.sound(ClipPlayer.CHIME)
                        bounce(view)
                        burst(view)
                        clips.say(ColourLines.rightName(colour, thing)) { later(500) { done(misses) } }
                    } else {
                        misses++
                        clips.sound(ClipPlayer.BOOP)
                        shake(view)
                        clips.say(ColourLines.notThat(c))
                        if (misses >= 2) choices.indexOf(colour).let { i -> row.getChildAt(i)?.let(::bounce) }
                    }
                }
                row.addView(cell, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginStart = dp(8f)
                    marginEnd = dp(8f)
                })
            }
            column.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(18f)
            })
            clips.say(ask)
        }
    }

    /** [count] colours for the other pots: not [colour], and clearly different from it. */
    private fun otherColours(colour: String, drawing: DrawingSpec, count: Int): List<String> {
        val near = mapOf("orange" to listOf("red", "yellow", "brown"), "pink" to listOf("red", "purple"),
            "grey" to listOf("white", "black"), "brown" to listOf("orange"), "purple" to listOf("blue", "pink"))
        val avoid = near[colour].orEmpty()
        return Palette.FIRST.filter { it != colour && it !in avoid }.shuffled().take(count)
    }

    // ---- colour to match ----------------------------------------------------------------------

    /**
     * Colour [drawing] to match it. [allColours] gives every crayon (UKG); otherwise the crayons are
     * the picture's own colours and two more.
     */
    fun paint(drawing: DrawingSpec, allColours: Boolean, done: (Int) -> Unit) {
        val thing = drawing.thing
        val toPaint = drawing.parts.withIndex().filter { (_, p) -> p.kind == PartSpec.PAINT && p.colour != "white" }
        val needed = toPaint.map { it.value.colour }.distinct()
        val crayons = if (allColours) Palette.COLOURS.keys.filter { it != "white" }
        else (needed + Palette.FIRST.filter { it !in needed && it != "white" }.shuffled().take(2)).shuffled()
        open { column, width, height ->
            val ask = ColourLines.askPaint(thing)
            column.addView(prompt(ask))
            val wide = width > height * 1.15f
            var picked: String? = null
            var misses = 0
            val missesOn = mutableMapOf<Int, Int>()
            val reference = ColourPictureView(context).apply { show(drawing, coloured = true) }
            val canvas = ColourPictureView(context).apply { show(drawing, coloured = false) }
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

            val crayonSize = if (wide) dp(54f) else min(dp(54f), (width - dp(24f)) / min(crayons.size, 6) - dp(10f))
            val box = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
            }
            crayons.chunked(if (wide) 3 else 6).forEach { line ->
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
                    row.addView(v, LinearLayout.LayoutParams(crayonSize, (crayonSize * 1.25f).toInt()).apply {
                        setMargins(dp(5f), dp(6f), dp(5f), dp(6f))
                    })
                }
                box.addView(row)
            }

            if (wide) {
                // Sideways: the picture to copy and the crayons on the left, the paper on the right
                val row = LinearLayout(context).apply { gravity = Gravity.CENTER }
                val side = min(height * 0.82f, width * 0.5f).toInt()
                val left = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                }
                left.addView(lookLabel())
                left.addView(reference, LinearLayout.LayoutParams((side * 0.42f).toInt(), (side * 0.42f).toInt()))
                left.addView(box)
                row.addView(left)
                row.addView(canvas, LinearLayout.LayoutParams(side, side).apply { marginStart = dp(18f) })
                column.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            } else {
                val crayonRows = (crayons.size + 5) / 6
                val room = height - dp(70f) - crayonRows * ((crayonSize * 1.25f).toInt() + dp(12f)) - dp(24f)
                val small = (room * 0.30f).toInt().coerceAtMost(dp(120f))
                val side = min(width - dp(32f), room - small - dp(24f))
                val top = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
                top.addView(lookLabel())
                top.addView(reference, LinearLayout.LayoutParams(small, small).apply { marginStart = dp(8f) })
                column.addView(top, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(6f)
                })
                column.addView(canvas, LinearLayout.LayoutParams(side, side).apply { topMargin = dp(6f) })
                column.addView(box, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(4f)
                })
            }
            clips.say(ask)
        }
    }

    private fun lookLabel() = AppCompatTextView(context).apply {
        text = context.getString(R.string.colour_look)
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
            column.addView(prompt(ask))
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
            clips.say(ask)
        }
    }

    // ---- pieces -------------------------------------------------------------------------------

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

    private fun label(colour: String) = AppCompatTextView(context).apply {
        text = colour
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        setTypeface(typeface, Typeface.BOLD)
        // Dark words on a white tag read on the day sky and the night sky alike
        setTextColor(0xFF1A2433.toInt())
        background = GradientDrawable().apply {
            cornerRadius = dp(10f).toFloat()
            setColor(0xF2FFFFFF.toInt())
        }
        setPadding(dp(10f), dp(2f), dp(10f), dp(4f))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6f)
        }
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

    private fun shake(view: View) {
        ObjectAnimator.ofFloat(view, View.TRANSLATION_X, 0f, -14f, 12f, -8f, 5f, 0f).setDuration(420).start()
    }

    private fun burst(view: View) {
        val confetti = root?.findViewWithTag<ConfettiView>(CONFETTI) ?: return
        val at = IntArray(2)
        val origin = IntArray(2)
        view.getLocationInWindow(at)
        confetti.getLocationInWindow(origin)
        confetti.burst(at[0] - origin[0] + view.width / 2f, at[1] - origin[1] + view.height / 2f)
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
    }
}
