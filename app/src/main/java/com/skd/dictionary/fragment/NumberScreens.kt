package com.skd.dictionary.fragment

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.res.ColorStateList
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
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.skd.dictionary.R
import com.skd.dictionary.utils.ClipPlayer
import com.skd.dictionary.utils.NumberGames
import com.skd.dictionary.utils.NumberRound
import com.skd.dictionary.utils.NumberWords
import com.skd.dictionary.utils.TvSupport
import com.skd.dictionary.view.ConfettiView
import com.skd.dictionary.view.FitBox
import com.skd.dictionary.view.NumberTraceView
import kotlin.math.min

/**
 * A screen of the Numbers tab laid over it: the bright sky of the games, a back button, a title
 * and a button to hear the ask again, with [body] under them. Subclasses fill [body].
 */
abstract class NumberScreen(
    protected val parent: FrameLayout,
    protected val clips: ClipPlayer,
    title: String,
    private val onClose: () -> Unit,
) {
    protected val context = parent.context
    protected val density = context.resources.displayMetrics.density
    protected val frame = FrameLayout(context).apply {
        isClickable = true
        setBackgroundResource(R.drawable.bg_play_scene)
    }
    protected val titleView: TextView
    protected val body = FrameLayout(context)
    protected val confetti = ConfettiView(context)
    /** Goes up when the screen changes, so a step left over from before is dropped. */
    protected var turn = 0
    private var closed = false
    /** The room kept clear at each side of a wide screen, and the width the screen then has. */
    private val side = ((parent.width - dp(WIDEST_DP)) / 2).coerceAtLeast(0)
    protected val across get() = parent.width - 2 * side

    init {
        parent.addView(frame, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val top = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(side + dp(12f), dp(8f), side + dp(12f), 0)
        }
        // The title bar's Back leaves the game; this holds its place so the title stays in the middle
        top.addView(roundButton(R.drawable.ic_arrow_back, R.string.back) { onClose() }.apply { visibility = View.INVISIBLE })
        titleView = AppCompatTextView(context).apply {
            text = title
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(DARK)
            maxLines = 1
            background = pill(0xE6FFFFFF.toInt())
            setPadding(dp(14f), dp(6f), dp(14f), dp(6f))
        }
        top.addView(FrameLayout(context).apply {
            addView(titleView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(roundButton(R.drawable.ic_volume, R.string.quiz_hear) { hear() })
        body.setPadding(side, 0, side, 0)
        frame.addView(top, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        frame.addView(body, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
            topMargin = dp(64f)
        })
        frame.addView(confetti, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    /** Says the ask of the screen again. */
    abstract fun hear()

    open fun close() {
        if (closed) return
        closed = true
        turn++
        com.skd.dictionary.utils.KidRecord.end(context)
        clips.stopSpeaking()
        confetti.clear()
        parent.removeView(frame)
    }

    /** Stops speaking and moving, as when the tab is left. */
    open fun pause() = clips.stopSpeaking()

    protected fun dp(v: Float) = (v * density).toInt()

    /** Runs [then] after [ms], unless the screen changed or closed since. */
    protected fun later(ms: Long, then: () -> Unit) {
        val t = turn
        frame.postDelayed({ if (t == turn && !closed) then() }, ms)
    }

    /** Says the parts of [line] one after another (parts are joined by [NumberGames.PAUSE]). */
    protected fun sayParts(line: String, then: (() -> Unit)? = null) {
        val parts = line.split(NumberGames.PAUSE)
        fun from(i: Int) {
            if (i >= parts.size) then?.invoke()
            else clips.say(parts[i]) { from(i + 1) }
        }
        from(0)
    }

    private fun roundButton(icon: Int, label: Int, onTap: () -> Unit) = ImageButton(context).apply {
        setBackgroundResource(R.drawable.bg_round_button_light)
        setImageResource(icon)
        imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.play_blue))
        contentDescription = context.getString(label)
        setOnClickListener { onTap() }
        layoutParams = LinearLayout.LayoutParams(dp(48f), dp(48f))
    }

    protected fun pill(color: Int, radius: Float = 16f) = GradientDrawable().apply {
        cornerRadius = dp(radius).toFloat()
        setColor(color)
    }

    /** White paper with a soft edge, for pictures to count and numbers. */
    protected fun card(radius: Float = 18f) = GradientDrawable().apply {
        cornerRadius = dp(radius).toFloat()
        setColor(0xFFFFFFFF.toInt())
        setStroke(dp(2f), 0xFFC9D2DE.toInt())
    }

    protected fun bubble(words: String) = AppCompatTextView(context).apply {
        text = words
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(ContextCompat.getColor(context, R.color.play_on_sun))
        setBackgroundResource(R.drawable.bg_coming_soon)
        setPadding(dp(18f), dp(8f), dp(18f), dp(8f))
        isClickable = true
        setOnClickListener { hear() }
        scaleX = 0.6f
        scaleY = 0.6f
        animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(OvershootInterpolator(2.5f)).start()
    }

    /**
     * A bright, chunky button face for kids: a candy colour with a darker edge under it, so it
     * looks like something to press. [i] picks the colour, so neighbouring answers differ.
     */
    protected fun candy(i: Int): android.graphics.drawable.Drawable {
        val (top, edge) = CANDY[i % CANDY.size]
        val r = dp(22f).toFloat()
        val under = GradientDrawable().apply { cornerRadius = r; setColor(edge) }
        val face = GradientDrawable().apply { cornerRadius = r; setColor(top) }
        return android.graphics.drawable.LayerDrawable(arrayOf(under, face)).apply {
            setLayerInset(1, 0, 0, 0, dp(6f))
        }
    }

    /** A soft coloured card for pictures to count, warmer than plain white. */
    protected fun softCard(i: Int) = GradientDrawable().apply {
        val (fill, line) = SOFT[i % SOFT.size]
        cornerRadius = dp(24f).toFloat()
        setColor(fill)
        setStroke(dp(3f), line)
    }

    /** Pops [view] in with a little overshoot, [delay] ms after the screen shows. */
    protected fun popIn(view: View, delay: Long) {
        view.scaleX = 0.5f
        view.scaleY = 0.5f
        view.alpha = 0f
        view.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(delay).setDuration(320)
            .setInterpolator(OvershootInterpolator(2f)).start()
    }

    /** A friendly wiggle for a wrong try: no harsh shake, just "not this one". */
    protected fun wiggle(view: View) {
        ObjectAnimator.ofFloat(view, View.ROTATION, 0f, -6f, 6f, -4f, 3f, 0f).setDuration(480).start()
    }

    protected fun bounce(view: View, by: Float = 1.2f) {
        view.animate().scaleX(by).scaleY(by).setDuration(150).withEndAction {
            view.animate().scaleX(1f).scaleY(1f).setDuration(200).start()
        }.start()
    }

    protected fun shake(view: View) {
        ObjectAnimator.ofFloat(view, View.TRANSLATION_X, 0f, -14f, 12f, -8f, 5f, 0f).setDuration(420).start()
    }

    protected fun burstAt(view: View) {
        val at = IntArray(2)
        val origin = IntArray(2)
        view.getLocationInWindow(at)
        confetti.getLocationInWindow(origin)
        confetti.burst(at[0] - origin[0] + view.width / 2f, at[1] - origin[1] + view.height / 2f)
    }

    protected fun lp(w: Int, h: Int, top: Int = 0) = LinearLayout.LayoutParams(w, h).apply { topMargin = top }

    companion object {
        private const val WIDEST_DP = 760f
        const val DARK = 0xFF1A2433.toInt()
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        /** Highlights in the charts: a number being said, and the numbers of a skip count. */
        const val GLOW = 0xFFFFD54F.toInt()
        const val SKIP = 0xFFB3E5FC.toInt()
        /** Answer button colours (face, edge): sky, pink, green, orange, purple. */
        val CANDY = listOf(
            0xFF42A5F5.toInt() to 0xFF1E6FC0.toInt(),
            0xFFEC6FA8.toInt() to 0xFFB83F78.toInt(),
            0xFF4CC26A.toInt() to 0xFF2A8A44.toInt(),
            0xFFFF9F2E.toInt() to 0xFFC86F0A.toInt(),
            0xFF9C6ADE.toInt() to 0xFF6B3FAE.toInt(),
        )
        /** Counting card colours (fill, edge): cream and sky. */
        val SOFT = listOf(
            0xFFFFF7D6.toInt() to 0xFFFFC94D.toInt(),
            0xFFE6F3FF.toInt() to 0xFF7CBDF5.toInt(),
            0xFFFDE8F1.toInt() to 0xFFF39AC2.toInt(),
        )
    }
}

/**
 * A number game: six rounds of one kind (see [NumberGames]), a star along the top for each, and
 * one to three stars at the end by how many tries it took.
 */
class NumberGameScreen(
    parent: FrameLayout,
    clips: ClipPlayer,
    private val level: String,
    private val game: String,
    private val cheers: Map<String, List<String>>,
    private val onStars: (Int) -> Unit,
    onClose: () -> Unit,
) : NumberScreen(parent, clips, NumberGames.intro(game), onClose) {

    private var rounds: List<NumberRound> = emptyList()
    private var index = 0
    private var misses = 0
    private var allMisses = 0
    private var locked = false
    private val fit = FitBox(context)
    private val column = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
    }

    init {
        fit.setPadding(dp(12f), dp(4f), dp(12f), dp(12f))
        fit.addView(column)
        body.addView(fit, FrameLayout.LayoutParams(MATCH, MATCH))
        start()
    }

    private fun start() {
        turn++
        com.skd.dictionary.utils.KidRecord.begin(context, com.skd.dictionary.utils.KidRecord.NUMBERS)
        // Questions this child has not had before come first, and once they run out it starts over
        val bank = "numbers_${level}_$game"
        val myTurn = turn
        showMessage("⏳", context.getString(R.string.questions_getting), null, null)
        com.skd.dictionary.utils.QuestionFile.ensure(context, "numbers/${level}_$game.txt") { lines ->
            if (myTurn != turn) return@ensure
            val all = lines.mapNotNull(com.skd.dictionary.utils.QuestionFile::parseNumberRound).filter { it.game == game }
            if (all.isEmpty()) {
                showNoQuestions()
                return@ensure
            }
            val picked = com.skd.dictionary.utils.QuestionDiary.fresh(context, bank, all, NumberGames.ROUNDS, NumberGames::key)
            // A little harder as the game goes on: the smaller numbers first
            rounds = picked.sortedBy { (it.groups.sum() + (it.answers.getOrNull(it.right)?.toIntOrNull() ?: 0)) }
            begin()
        }
    }

    private fun begin() {
        index = 0
        allMisses = 0
        showScore()
        clips.say(NumberGames.intro(game)) { later(250) { round() } }
    }

    private val current get() = rounds[index]

    private fun showScore() {
        titleView.text = "★".repeat(index) + "☆".repeat((rounds.size - index).coerceAtLeast(0))
        titleView.setTextColor(0xFFFFA000.toInt())
        titleView.contentDescription = context.getString(R.string.play_score, index, rounds.size)
    }

    override fun hear() {
        if (index < rounds.size && !locked) say(current)
    }

    private fun say(r: NumberRound) {
        clips.say(r.prompt) { if (r.tapToCount) clips.say(NumberGames.COUNT_TAP) }
    }

    private fun round() {
        if (index >= rounds.size) return finish()
        val r = current
        misses = 0
        locked = false
        column.removeAllViews()
        // The owl friend asks, in a speech bubble beside it
        val ask = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        val owl = AppCompatTextView(context).apply {
            text = "🦉"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 44f)
            includeFontPadding = false
            ObjectAnimator.ofFloat(this, View.TRANSLATION_Y, 0f, -dp(6f).toFloat(), 0f).apply {
                duration = 1400
                repeatCount = android.animation.ValueAnimator.INFINITE
                start()
            }
        }
        ask.addView(owl, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(8f) })
        ask.addView(bubble(r.prompt), LinearLayout.LayoutParams(0, WRAP, 1f))
        column.addView(ask, lp(MATCH, WRAP))
        val answerViews = mutableListOf<View>()
        when {
            r.train.isNotEmpty() -> column.addView(train(r.train), lp(WRAP, WRAP, dp(24f)))
            r.groupsAreAnswers -> {
                val row = LinearLayout(context).apply {
                    gravity = Gravity.CENTER
                    isBaselineAligned = false
                }
                // The cards share the width; every picture is sized so a row of them fits its card
                val boxWidth = (roomWidth() - r.groups.size * dp(12f)) / r.groups.size
                val picture = pictureSize(boxWidth, r.groups.max())
                r.groups.forEachIndexed { i, n ->
                    val g = group(n, r.thing!!.picture, picture, counting = false)
                    g.background = softCard(i)
                    popIn(g, 120L * i)
                    g.isClickable = true
                    g.isFocusable = true
                    g.contentDescription = r.said[i]
                    g.setOnClickListener { answer(r, i, g, answerViews) }
                    answerViews += g
                    // Equal cards, as tall as the tallest
                    row.addView(g, LinearLayout.LayoutParams(0, MATCH, 1f).apply { setMargins(dp(6f), 0, dp(6f), 0) })
                }
                column.addView(row, lp(MATCH, WRAP, dp(18f)))
            }
            r.game == NumberGames.TABLES -> column.addView(tableGroups(r), lp(MATCH, WRAP, dp(14f)))
            r.groups.isNotEmpty() -> {
                val row = LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    isBaselineAligned = false
                }
                // Each card's share of the width goes by how many it holds; one picture size fits them all
                val weights = r.groups.map { it.coerceAtLeast(2) }
                val shared = roomWidth() - (r.groups.size - 1) * dp(40f) - r.groups.size * dp(8f)
                val picture = r.groups.indices.minOf { i -> pictureSize(shared * weights[i] / weights.sum(), r.groups[i]) }
                r.groups.forEachIndexed { i, n ->
                    if (i > 0) row.addView(sign("+"))
                    row.addView(group(n, r.thing!!.picture, picture, counting = r.tapToCount, goAway = r.takeAway).apply { background = softCard(i) },
                        LinearLayout.LayoutParams(0, WRAP, n.coerceAtLeast(2).toFloat()).apply { setMargins(dp(4f), 0, dp(4f), 0) })
                }
                column.addView(row, lp(MATCH, WRAP, dp(16f)))
            }
        }
        if (r.sum.isNotEmpty()) column.addView(AppCompatTextView(context).apply {
            text = r.sum
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (r.game == NumberGames.NAMES && r.sum.any { it.isLetter() }) 34f else 44f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(DARK)
            background = card(20f)
            setPadding(dp(22f), dp(4f), dp(22f), dp(8f))
        }, lp(WRAP, WRAP, dp(16f)))
        if (!r.groupsAreAnswers) {
            val row = LinearLayout(context).apply { gravity = Gravity.CENTER }
            val words = r.answers.any { it.length > 3 }
            r.answers.forEachIndexed { i, a ->
                val b = AppCompatTextView(context).apply {
                    text = a
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, if (words) 22f else 38f)
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(0xFFFFFFFF.toInt())
                    setShadowLayer(dp(2f).toFloat(), 0f, dp(1f).toFloat(), 0x55000000)
                    background = candy(i)
                    minHeight = dp(if (words) 68f else 88f)
                    setPadding(dp(6f), dp(4f), dp(6f), dp(12f))
                    contentDescription = r.said[i]
                    isClickable = true
                    isFocusable = true
                }
                b.setOnClickListener { answer(r, i, b, answerViews) }
                popIn(b, 200L + 90L * i)
                answerViews += b
                row.addView(b, LinearLayout.LayoutParams(0, WRAP, 1f).apply { setMargins(dp(6f), 0, dp(6f), 0) })
            }
            column.addView(row, lp(MATCH, WRAP, dp(22f)))
        }
        if (r.takeAway > 0) later(1400) { flyAway(r.takeAway) }
        // On a TV the remote starts on the first answer
        if (TvSupport.isTv(context)) answerViews.firstOrNull()?.let { first -> first.post { first.requestFocus() } }
        say(r)
    }

    private fun answer(r: NumberRound, i: Int, view: View, all: List<View>) {
        if (locked) return
        if (i == r.right) {
            locked = true
            clips.sound(ClipPlayer.CHIME)
            bounce(view)
            burstAt(view)
            view.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.quiz_right))
            val t = turn
            sayParts(r.after) {
                if (t != turn) return@sayParts
                index++
                showScore()
                bounce(titleView, 1.3f)
                val cheer = cheers["right"].orEmpty().randomOrNull() ?: "Well done!"
                clips.say(cheer) { later(500) { round() } }
            }
        } else {
            misses++
            allMisses++
            clips.sound(ClipPlayer.BOOP)
            // Not this one: a friendly wiggle, and that answer steps back so fewer are left to try
            wiggle(view)
            view.animate().alpha(0.4f).setDuration(300).start()
            view.isClickable = false
            clips.say(r.said[i])
            // After two misses the right answer bounces, to show the way
            if (misses >= 2) all.getOrNull(r.right)?.let { bounce(it, 1.15f) }
        }
    }

    /** No questions on the phone yet: a friendly card, and a way to fetch them again. */
    private fun showNoQuestions() {
        // Ask to connect only when the phone really is offline
        val why = if (com.skd.dictionary.utils.QuestionFile.lastProblem == com.skd.dictionary.utils.QuestionFile.Problem.OFFLINE)
            R.string.questions_none else R.string.questions_unreachable
        showMessage("🌈", context.getString(R.string.questions_none_title), context.getString(why)) {
            com.skd.dictionary.utils.QuestionFile.refresh(context, force = true) { start() }
        }
        clips.say(context.getString(R.string.questions_none_title))
    }

    /** A big picture, a message card and, with [retry], a Try again button. */
    private fun showMessage(icon: String, title: String, line: String?, retry: (() -> Unit)?) {
        column.removeAllViews()
        column.addView(AppCompatTextView(context).apply {
            text = icon
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 64f)
        })
        column.addView(AppCompatTextView(context).apply {
            text = if (line == null) title else title + "\n" + line
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(DARK)
            background = pill(0xE6FFFFFF.toInt())
            setPadding(dp(18f), dp(12f), dp(18f), dp(12f))
        }, lp(WRAP, WRAP, dp(12f)))
        column.addView(AppCompatTextView(context).apply {
            text = context.getString(R.string.questions_try_again)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.play_on_sun))
            setBackgroundResource(R.drawable.bg_play_button)
            setPadding(dp(28f), dp(12f), dp(28f), dp(16f))
            isClickable = true
            setOnClickListener {
                isEnabled = false
                retry?.invoke()
            }
            isVisible = retry != null
        }, lp(WRAP, WRAP, dp(20f)))
    }

    private fun finish() {
        turn++
        column.removeAllViews()
        confetti.rain()
        val earned = when {
            allMisses <= rounds.size / 3 -> 3
            allMisses <= rounds.size -> 2
            else -> 1
        }
        onStars(earned)
        // The score: rounds right at the first try. Every score is kept, and the best one shown
        val got = (rounds.size - allMisses).coerceIn(0, rounds.size)
        val key = "numbers_${level}_$game"
        val newBest = com.skd.dictionary.utils.KidRecord.score(context, key,
            "Numbers · ${level.uppercase()} · ${NumberGames.intro(game)}", got, rounds.size)
        val best = com.skd.dictionary.utils.KidRecord.best(context, key)
        column.addView(AppCompatTextView(context).apply {
            text = "🎉"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 72f)
            scaleX = 0f
            scaleY = 0f
            animate().scaleX(1f).scaleY(1f).setDuration(600).setInterpolator(OvershootInterpolator(2f)).start()
        })
        val stars = LinearLayout(context).apply { gravity = Gravity.CENTER }
        for (i in 0 until 3) stars.addView(AppCompatTextView(context).apply {
            text = "⭐"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 48f)
            alpha = if (i < earned) 1f else 0.25f
            scaleX = 0f
            scaleY = 0f
            animate().scaleX(1f).scaleY(1f).setStartDelay(500L + 350L * i).setDuration(400)
                .setInterpolator(OvershootInterpolator(3f))
                .withStartAction { if (i < earned) clips.sound(ClipPlayer.SPARKLE) }.start()
        })
        column.addView(stars)
        if (best != null) column.addView(AppCompatTextView(context).apply {
            text = context.getString(if (newBest && best.plays > 1) R.string.score_new_best else R.string.score_best, best.best, best.outOf)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(DARK)
        }, lp(WRAP, WRAP, dp(8f)))
        column.addView(AppCompatTextView(context).apply {
            text = context.getString(R.string.numbers_done)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(DARK)
            background = pill(0xE6FFFFFF.toInt())
            setPadding(dp(16f), dp(8f), dp(16f), dp(8f))
        }, lp(WRAP, WRAP, dp(12f)))
        column.addView(AppCompatTextView(context).apply {
            text = context.getString(R.string.numbers_again)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.play_on_sun))
            setBackgroundResource(R.drawable.bg_play_button)
            setPadding(dp(28f), dp(12f), dp(28f), dp(16f))
            isClickable = true
            setOnClickListener { start() }
        }, lp(WRAP, WRAP, dp(20f)))
        clips.say(cheers["play_done"].orEmpty().firstOrNull() ?: "Hooray!")
    }

    // ---- pictures to count ------------------------------------------------------------------

    /**
     * [n] pictures on a card, in rows of five like a ten frame. With [counting] each picture is
     * tapped in turn and says the next number. [goAway] of the last ones fly off later.
     */
    private fun group(n: Int, picture: String, size: Float, counting: Boolean, goAway: Int = 0): LinearLayout {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = card()
            setPadding(dp(10f), dp(12f), dp(10f), dp(12f))
            tag = GROUP
        }
        var counted = 0
        (0 until n).chunked(5).forEach { line ->
            val row = LinearLayout(context).apply { gravity = Gravity.CENTER }
            for (k in line) {
                val cell = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    if (k >= n - goAway) tag = AWAY
                }
                val pic = AppCompatTextView(context).apply {
                    text = picture
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                }
                val number = AppCompatTextView(context).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, (size * 0.45f).coerceAtLeast(dp(13f).toFloat()))
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(0xFFC2410C.toInt())
                    gravity = Gravity.CENTER
                    text = " "
                }
                cell.addView(pic)
                if (counting) {
                    cell.addView(number)
                    cell.isClickable = true
                    cell.contentDescription = picture
                    cell.setOnClickListener {
                        if (number.text.isNotBlank() || locked) return@setOnClickListener
                        counted++
                        number.text = counted.toString()
                        pic.alpha = 0.55f
                        bounce(cell)
                        clips.sound(ClipPlayer.POP)
                        clips.say(NumberWords.of(counted))
                    }
                }
                row.addView(cell, LinearLayout.LayoutParams(WRAP, WRAP).apply { setMargins(dp(2f), 0, dp(2f), 0) })
            }
            box.addView(row)
        }
        return box
    }

    /** The width the game has, less its sides. */
    private fun roomWidth(): Int {
        val w = fit.width.takeIf { it > 0 } ?: parent.width.takeIf { it > 0 } ?: context.resources.displayMetrics.widthPixels
        return w - dp(24f)
    }

    /**
     * The size (in pixels) of a picture to count, so that a row of up to five of them fits a card
     * [boxWidth] wide holding [count]: big for a few, smaller for many, never past the card's edge.
     */
    private fun pictureSize(boxWidth: Int, count: Int): Float {
        val across = count.coerceIn(1, 5)
        val cell = (boxWidth - dp(16f) - across * dp(4f)).toFloat() / across
        // Big, friendly things to count: a small group fills its card
        val most = dp(if (count <= 3) 64f else if (count <= 5) 54f else 40f).toFloat()
        // An emoji is about as wide as its text size, with a little room to spare
        return (cell * 0.82f).coerceIn(dp(14f).toFloat(), most)
    }

    private fun flyAway(count: Int) {
        val gone = mutableListOf<View>()
        fun find(v: View) {
            if (v.tag == AWAY) gone += v
            if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i))
        }
        find(column)
        gone.take(count).forEachIndexed { i, v ->
            v.animate().translationY(-dp(140f).toFloat()).alpha(0f).setStartDelay(150L * i).setDuration(700).start()
        }
        clips.sound(ClipPlayer.POP)
    }

    private fun sign(s: String) = AppCompatTextView(context).apply {
        text = s
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 40f)
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(DARK)
        background = pill(0xE6FFFFFF.toInt(), 24f)
        setPadding(dp(10f), 0, dp(10f), dp(2f))
    }

    /** "Two threes": three groups of two, each a card; a tap on a card counts on by two. */
    private fun tableGroups(r: NumberRound): View {
        val grid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val table = r.groups.first()
        var counted = 0
        val perRow = if (r.groups.size > 6) 2 else 1
        // Each card fits its pictures in one line, within its share of the width
        val cardWidth = (roomWidth() - perRow * dp(8f)) / perRow - dp(16f)
        val picture = (cardWidth.toFloat() / table * 0.82f).coerceIn(dp(12f).toFloat(), dp(if (r.groups.size > 6) 22f else 30f).toFloat())
        r.groups.indices.chunked(perRow).let { rows ->
            // Two cards to a row when there are many, so ten groups still fit a phone
            rows.forEach { line ->
                val row = LinearLayout(context).apply { gravity = Gravity.CENTER }
                for (k in line) {
                    val g = AppCompatTextView(context).apply {
                        text = r.thing!!.picture.repeat(table)
                        setTextSize(TypedValue.COMPLEX_UNIT_PX, picture)
                        gravity = Gravity.CENTER
                        background = card(14f)
                        setPadding(dp(8f), dp(2f), dp(8f), dp(4f))
                        isClickable = true
                        contentDescription = NumberWords.of(table)
                    }
                    g.setOnClickListener {
                        if (g.isSelected || locked) return@setOnClickListener
                        g.isSelected = true
                        counted++
                        g.backgroundTintList = ColorStateList.valueOf(0xFFFFF3C4.toInt())
                        bounce(g, 1.08f)
                        clips.say(NumberWords.of(counted * table))
                    }
                    row.addView(g, LinearLayout.LayoutParams(WRAP, WRAP).apply { setMargins(dp(4f), dp(3f), dp(4f), dp(3f)) })
                }
                grid.addView(row)
            }
        }
        return grid
    }

    /** The train of numbers with one car missing ("?"), which bobs. */
    private fun train(cars: List<String>): View {
        val row = LinearLayout(context).apply { gravity = Gravity.BOTTOM }
        row.addView(AppCompatTextView(context).apply {
            text = "🚂"
            setTextSize(TypedValue.COMPLEX_UNIT_PX, dp(44f).toFloat())
        })
        val width = min(dp(76f), (roomWidth() - dp(86f)) / cars.size - dp(8f))
        for (c in cars) {
            val car = AppCompatTextView(context).apply {
                text = c
                gravity = Gravity.CENTER
                // Sized to the car, so a big font setting never pushes a number out of it
                setTextSize(TypedValue.COMPLEX_UNIT_PX, width * if (c.length > 2) 0.34f else 0.42f)
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(if (c == "?") 0xFFC2410C.toInt() else DARK)
                background = GradientDrawable().apply {
                    cornerRadius = dp(12f).toFloat()
                    setColor(if (c == "?") 0xFFFFF3C4.toInt() else 0xFFFFFFFF.toInt())
                    setStroke(dp(3f), if (c == "?") 0xFFF2B630.toInt() else 0xFF64B5F6.toInt())
                }
            }
            row.addView(car, LinearLayout.LayoutParams(width, (width * 0.9f).toInt()).apply { marginStart = dp(6f) })
            if (c == "?") ValueAnimator.ofFloat(0f, -dp(6f).toFloat(), 0f).apply {
                duration = 900
                repeatCount = ValueAnimator.INFINITE
                addUpdateListener { car.translationY = it.animatedValue as Float }
                start()
                car.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {}
                    override fun onViewDetachedFromWindow(v: View) = cancel()
                })
            }
        }
        return row
    }

    companion object {
        private const val GROUP = "group"
        private const val AWAY = "away"
    }
}

/**
 * The number chart: every number of the age group on a tile. A tap says it (and, to 20, shows that
 * many stars); Count with me says them all in turn; UKG also counts in twos, fives and tens.
 */
class NumberChartScreen(
    parent: FrameLayout,
    clips: ClipPlayer,
    private val level: String,
    onClose: () -> Unit,
) : NumberScreen(parent, clips, NumberGames.intro(NumberGames.CHART), onClose) {

    private val highest = NumberGames.top(level)
    private val tiles = mutableListOf<TextView>()
    /** The board over the chart: the number tapped, its name, and what to count. */
    private val badge = AppCompatTextView(context)
    private val word = AppCompatTextView(context)
    private val stars = LinearLayout(context)
    private val places = AppCompatTextView(context)
    private var columns = 5
    private var current = 0
    private var running = false
    /** Whether the screen is tall enough for a big board. */
    private var big = false

    init {
        // The app's own background, as on the menu the chart is opened from
        frame.setBackgroundResource(R.drawable.bg_app)
        // Sideways (a tablet on its side) the numbers go ten to a row, so the chart fits the height
        val wide = parent.width > parent.height * 1.3f
        columns = if (highest == 100 || wide) 10 else 5
        val rows = (highest + columns - 1) / columns
        val margin = if (columns == 10) dp(2f) else dp(4f)
        var boardHeight = dp(if (highest <= 20) 152f else 118f)
        // As big as the width allows, then smaller if the whole chart would not fit under the board
        val byWidth = (across - dp(20f) - dp(8f)) / columns - 2 * margin
        val room = parent.height - dp(64f) - boardHeight - dp(90f)
        val byHeight = if (room > 0) room / rows - 2 * margin else Int.MAX_VALUE
        val tileSize = minOf(byWidth, maxOf(dp(30f), minOf(byHeight, dp(if (highest == 100) 64f else 96f))))
        // Sideways there is width to spare, so the tiles are wider than tall: easier to tap
        val tileWidth = if (wide) minOf(byWidth, tileSize * 2) else tileSize
        // What is left of the height goes to a bigger board, and some of it above, to sit in the middle
        var spare = parent.height - dp(64f) - boardHeight - rows * (tileSize + 2 * margin) - dp(90f)
        val more = dp(if (highest <= 20) 60f else 28f)
        big = spare >= more
        if (big) {
            boardHeight += more
            spare -= more
        }

        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(10f), dp(4f), dp(10f), dp(16f))
        }
        (1..highest).chunked(columns).forEach { line ->
            val row = LinearLayout(context).apply { gravity = Gravity.CENTER }
            for (n in line) {
                val t = AppCompatTextView(context).apply {
                    text = n.toString()
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, tileSize * if (highest == 100 && !wide) 0.44f else 0.5f)
                    setTypeface(typeface, Typeface.BOLD)
                    includeFontPadding = false
                    contentDescription = NumberWords.of(n)
                    isClickable = true
                    setOnClickListener { stop(); show(n, this) }
                }
                paint(t, n)
                tiles += t
                row.addView(t, LinearLayout.LayoutParams(tileWidth, tileSize).apply { setMargins(margin, margin, margin, margin) })
            }
            column.addView(row)
        }
        val buttons = LinearLayout(context).apply { gravity = Gravity.CENTER }
        if (highest <= 20) buttons.addView(action(R.string.numbers_count_with_me) { countAlong(1) }.apply {
            layoutParams = LinearLayout.LayoutParams(WRAP, WRAP)
        })
        else {
            buttons.addView(action(R.string.numbers_by_tens) { countAlong(10) })
            buttons.addView(action(R.string.numbers_by_fives) { countAlong(5) })
            buttons.addView(action(R.string.numbers_by_twos) { countAlong(2) })
        }
        column.addView(buttons, lp(MATCH, WRAP, dp(12f)))
        // The board stays put while the chart under it scrolls, so the word is always in sight
        body.addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, (spare / 3).coerceAtLeast(0), 0, 0)
            addView(board(), LinearLayout.LayoutParams(minOf(across - dp(20f), dp(560f)), boardHeight).apply { bottomMargin = dp(6f) })
            addView(ScrollView(context).apply { isFillViewport = true; addView(column) }, LinearLayout.LayoutParams(MATCH, 0, 1f))
        }, FrameLayout.LayoutParams(MATCH, MATCH))
        clips.say(NumberGames.intro(NumberGames.CHART))
    }

    private fun board() = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        background = card(22f)
        setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
        isClickable = true
        setOnClickListener { if (current > 0 && !running) clips.say(NumberWords.of(current)) }

        val line = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; isBaselineAligned = false }
        val row = dp(if (big) 96f else 68f)
        badge.apply {
            text = "?"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_PX, row * 0.5f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(0xFFFFFFFF.toInt())
            background = pill(CANDY[0].first, 18f)
        }
        line.addView(badge, LinearLayout.LayoutParams(row, row))
        word.apply {
            text = context.getString(R.string.numbers_chart_hint)
            gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(DARK)
            maxLines = 1
            // "SEVENTY-SEVEN" shrinks to fit; "ONE" stays big
            androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                this, 14, 56, 1, TypedValue.COMPLEX_UNIT_SP,
            )
        }
        line.addView(word, LinearLayout.LayoutParams(0, row, 1f).apply { marginStart = dp(10f) })
        addView(line, lp(MATCH, WRAP))
        if (highest <= 20) {
            stars.orientation = LinearLayout.VERTICAL
            stars.gravity = Gravity.CENTER
            addView(stars, lp(MATCH, dp(if (big) 88f else 56f), dp(6f)))
        } else {
            places.gravity = Gravity.CENTER
            places.setTextSize(TypedValue.COMPLEX_UNIT_PX, dp(18f).toFloat())
            places.setTypeface(places.typeface, Typeface.BOLD)
            places.setTextColor(0xFF5B6577.toInt())
            addView(places, lp(MATCH, dp(26f), dp(4f)))
        }
    }

    /** Puts [n] on the board; the stars after the first [there] pop in one by one, to be counted. */
    private fun onBoard(n: Int, there: Int) {
        current = n
        val (face, edge) = colours(n)
        badge.text = n.toString()
        badge.background = pill(face, 18f)
        word.text = NumberWords.of(n).uppercase()
        word.setTextColor(edge)
        popIn(word, 0)
        if (highest > 20) {
            places.text = NumberGames.tensAndOnes(n)
            return
        }
        stars.removeAllViews()
        // Ten to a row, in two fives, so they are quick to count
        val size = dp(if (big) { if (n <= 10) 28f else 24f } else { if (n <= 10) 26f else 20f }).toFloat()
        (1..n).chunked(10).forEach { line ->
            val row = LinearLayout(context).apply { gravity = Gravity.CENTER }
            for (k in line) {
                val star = AppCompatTextView(context).apply {
                    text = "⭐"
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
                    includeFontPadding = false
                }
                row.addView(star, LinearLayout.LayoutParams(WRAP, WRAP).apply {
                    marginStart = dp(if ((k - 1) % 10 == 5) 12f else 1f)
                })
                if (k > there) popIn(star, (k - there - 1) * 90L)
            }
            stars.addView(row)
        }
    }

    /** Each row of the chart has its own colour: the face's, and a darker one for edge and number. */
    private fun colours(n: Int) = CANDY[((n - 1) / columns) % CANDY.size]

    /** A tile at rest is white on a lip of its row's colour; [fill] lights its face. */
    private fun paint(tile: TextView, n: Int, fill: Int? = null) {
        val (face, edge) = colours(n)
        val small = columns == 10
        val radius = dp(if (small) 8f else 16f).toFloat()
        val lip = dp(if (small) 3f else 5f)
        val under = GradientDrawable().apply { cornerRadius = radius; setColor(edge) }
        val over = GradientDrawable().apply {
            cornerRadius = radius
            setColor(fill ?: 0xFFFFFFFF.toInt())
            setStroke(dp(if (small) 1f else 2f), face)
        }
        tile.background = android.graphics.drawable.LayerDrawable(arrayOf(under, over)).apply { setLayerInset(1, 0, 0, 0, lip) }
        tile.setPadding(0, 0, 0, lip)
        tile.setTextColor(if (fill == null) edge else DARK)
    }

    private fun action(label: Int, onTap: () -> Unit) = AppCompatTextView(context).apply {
        text = context.getString(label)
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(ContextCompat.getColor(context, R.color.play_on_sun))
        setBackgroundResource(R.drawable.bg_play_button)
        setPadding(dp(16f), dp(10f), dp(16f), dp(14f))
        maxLines = 1
        // Three buttons share the width equally and shrink their words rather than run off the screen
        androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
            this, 11, 17, 1, TypedValue.COMPLEX_UNIT_SP,
        )
        isClickable = true
        setOnClickListener { onTap() }
        layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f).apply { setMargins(dp(5f), 0, dp(5f), 0) }
    }

    private fun show(n: Int, tile: TextView, there: Int = 0, then: (() -> Unit)? = null) {
        bounce(tile, 1.25f)
        paint(tile, n, GLOW)
        onBoard(n, there)
        clips.say(NumberWords.of(n)) {
            if (!running) paint(tile, n)
            then?.invoke()
        }
    }

    /** Says the numbers in turn, by [by] (1, 2, 5 or 10), lighting each tile; a tap stops it. */
    private fun countAlong(by: Int) {
        stop()
        running = true
        val t = turn
        fun step(n: Int) {
            if (t != turn || n > highest) {
                running = false
                return
            }
            val tile = tiles[n - 1]
            // Counting on, the stars already there stay and only the new one pops in
            show(n, tile, n - by) {
                paint(tile, n, if (by == 1) GLOW else SKIP)
                later(120) { step(n + by) }
            }
        }
        step(by)
    }

    private fun stop() {
        turn++
        running = false
        clips.stopSpeaking()
        tiles.forEachIndexed { i, t -> paint(t, i + 1) }
    }

    override fun hear() = clips.say(NumberGames.intro(NumberGames.CHART))

    override fun pause() {
        stop()
        super.pause()
    }
}

/**
 * The times tables of 2 to 5, chanted the Indian way ("Two threes are six"): a row for each, with
 * that many groups of dots; a tap says the row, and Say it with me says the whole table.
 */
class TableChartScreen(
    parent: FrameLayout,
    clips: ClipPlayer,
    onClose: () -> Unit,
) : NumberScreen(parent, clips, NumberGames.intro(NumberGames.TABLE_CHART), onClose) {

    private var table = NumberGames.TABLES_LEARNT.first()
    private val rows = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val chips = LinearLayout(context).apply { gravity = Gravity.CENTER }

    init {
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(12f), dp(2f), dp(12f), dp(16f))
        }
        column.addView(chips, lp(MATCH, WRAP))
        column.addView(AppCompatTextView(context).apply {
            text = context.getString(R.string.numbers_say_with_me)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.play_on_sun))
            setBackgroundResource(R.drawable.bg_play_button)
            setPadding(dp(18f), dp(10f), dp(18f), dp(14f))
            isClickable = true
            setOnClickListener { chant(1) }
        }, lp(WRAP, WRAP, dp(10f)))
        column.addView(rows, lp(MATCH, WRAP, dp(10f)))
        body.addView(ScrollView(context).apply { addView(column) }, FrameLayout.LayoutParams(MATCH, MATCH))
        showChips()
        showTable(table)
        clips.say(tableTitle(table))
    }

    private fun tableTitle(t: Int) = "Table of ${NumberWords.of(t)}"

    private fun showChips() {
        chips.removeAllViews()
        for (t in NumberGames.TABLES_LEARNT) {
            chips.addView(AppCompatTextView(context).apply {
                text = context.getString(R.string.numbers_table_of, t)
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(DARK)
                background = GradientDrawable().apply {
                    cornerRadius = dp(14f).toFloat()
                    setColor(if (t == table) GLOW else 0xFFFFFFFF.toInt())
                    setStroke(dp(2f), 0xFFF2B630.toInt())
                }
                setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
                isClickable = true
                setOnClickListener {
                    turn++
                    table = t
                    showChips()
                    showTable(t)
                    clips.say(tableTitle(t))
                }
            }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { setMargins(dp(4f), 0, dp(4f), 0) })
        }
    }

    private fun showTable(t: Int) {
        rows.removeAllViews()
        for (times in 1..10) {
            val row = LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                background = card(14f)
                setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
                isClickable = true
                contentDescription = NumberGames.tableLine(t, times)
            }
            row.addView(AppCompatTextView(context).apply {
                text = "$t × $times = ${t * times}"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(DARK)
            }, LinearLayout.LayoutParams(dp(150f), WRAP))
            // That many groups of dots, so the child sees what the row means
            row.addView(AppCompatTextView(context).apply {
                text = List(times) { "●".repeat(t) }.joinToString("  ")
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                setTextColor(0xFF64B5F6.toInt())
                maxLines = 2
            }, LinearLayout.LayoutParams(0, WRAP, 1f))
            row.setOnClickListener { turn++; say(row, t, times) }
            rows.addView(row, lp(MATCH, WRAP, dp(5f)))
        }
    }

    private fun say(row: View, t: Int, times: Int, then: (() -> Unit)? = null) {
        row.backgroundTintList = ColorStateList.valueOf(GLOW)
        bounce(row, 1.04f)
        clips.say(NumberGames.tableLine(t, times)) {
            row.backgroundTintList = null
            then?.invoke()
        }
    }

    private fun chant(times: Int) {
        if (times == 1) turn++
        val t = turn
        if (times > 10) return
        val row = rows.getChildAt(times - 1) ?: return
        say(row, table, times) { if (t == turn) later(150) { chant(times + 1) } }
    }

    override fun hear() = clips.say(tableTitle(table))

    override fun pause() {
        turn++
        super.pause()
    }
}

/**
 * Write a number: Nursery 1 to 10, LKG 1 to 20. The number is shown with that many stars; the
 * child follows each line with a finger, and the number is said when it is written.
 */
class NumberTraceScreen(
    parent: FrameLayout,
    clips: ClipPlayer,
    level: String,
    onClose: () -> Unit,
) : NumberScreen(parent, clips, NumberGames.intro(NumberGames.TRACE), onClose) {

    private val top = NumberGames.traceTop(level)
    private var number = 1
    private val board = NumberTraceView(context)
    private val count = AppCompatTextView(context)

    init {
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(12f), dp(2f), dp(12f), dp(12f))
        }
        count.apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            background = card()
            setPadding(dp(10f), dp(4f), dp(10f), dp(4f))
            setTextColor(DARK)
            minHeight = dp(48f)
        }
        column.addView(count, lp(MATCH, WRAP))
        column.addView(board, LinearLayout.LayoutParams(MATCH, 0, 1f).apply { topMargin = dp(10f) })
        // Sideways the buttons stand beside the board, so the board keeps its height
        val wide = parent.width > parent.height * 1.3f
        val row = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            if (wide) orientation = LinearLayout.VERTICAL
        }
        row.addView(arrow("◀") { go(number - 1) })
        row.addView(AppCompatTextView(context).apply {
            text = context.getString(R.string.numbers_show_me)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.play_on_sun))
            setBackgroundResource(R.drawable.bg_play_button_alt)
            setPadding(dp(18f), dp(10f), dp(18f), dp(14f))
            isClickable = true
            isFocusable = true
            setOnClickListener { showMe() }
        }, LinearLayout.LayoutParams(WRAP, WRAP).apply { if (wide) setMargins(0, dp(10f), 0, 0) else marginStart = dp(12f) })
        row.addView(AppCompatTextView(context).apply {
            text = context.getString(R.string.numbers_hear_it)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.play_on_sun))
            setBackgroundResource(R.drawable.bg_play_button)
            setPadding(dp(20f), dp(10f), dp(20f), dp(14f))
            isClickable = true
            setOnClickListener { hear() }
        }, LinearLayout.LayoutParams(WRAP, WRAP).apply { if (wide) setMargins(0, dp(10f), 0, dp(10f)) else setMargins(dp(8f), 0, dp(8f), 0) })
        row.addView(arrow("▶") { go(number + 1) })
        if (wide) {
            // The arrows side by side at the top and bottom would be apart; keep them as a pair
            val back = row.getChildAt(0)
            row.removeView(back)
            val forward = row.getChildAt(row.childCount - 1)
            row.removeView(forward)
            row.addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER
                addView(back)
                addView(forward, LinearLayout.LayoutParams(dp(56f), dp(56f)).apply { marginStart = dp(12f) })
            }, 0)
            val side = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            side.addView(column, LinearLayout.LayoutParams(0, MATCH, 1f))
            side.addView(row, LinearLayout.LayoutParams(WRAP, MATCH).apply { marginEnd = dp(12f) })
            body.addView(side, FrameLayout.LayoutParams(MATCH, MATCH))
        } else {
            column.addView(row, lp(MATCH, WRAP, dp(10f)))
            body.addView(column, FrameLayout.LayoutParams(MATCH, MATCH))
        }
        board.onStrokeDone = { clips.sound(ClipPlayer.POP) }
        board.onDone = {
            clips.sound(ClipPlayer.SPARKLE)
            burstAt(board)
            bounce(count, 1.1f)
            val t = turn
            clips.say(NumberWords.of(number)) { if (t == turn) later(900) { if (number < top) go(number + 1) } }
        }
        go(1)
    }

    private fun arrow(symbol: String, onTap: () -> Unit) = AppCompatTextView(context).apply {
        text = symbol
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
        setTextColor(ContextCompat.getColor(context, R.color.play_blue))
        setBackgroundResource(R.drawable.bg_round_button_light)
        isClickable = true
        setOnClickListener { onTap() }
        layoutParams = LinearLayout.LayoutParams(dp(56f), dp(56f))
    }

    private fun go(n: Int) {
        turn++
        number = when {
            n < 1 -> top
            n > top -> 1
            else -> n
        }
        board.show(number)
        count.text = if (number <= 10) "$number  " + "⭐".repeat(number) else "$number"
        clips.say(NumberWords.of(number))
    }

    /**
     * The number writes itself, the right way. On a TV, where a finger can't write, that is how it
     * is written; on a phone the child watches, then it is clean again to try.
     */
    private fun showMe() {
        val t = turn
        board.showMe {
            if (t != turn) return@showMe
            if (TvSupport.isTv(context)) board.onDone?.invoke() else later(800) { board.show(number) }
        }
    }

    override fun hear() = clips.say(NumberWords.of(number))
}
