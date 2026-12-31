package com.skd.dictionary.fragment

import androidx.appcompat.widget.AppCompatTextView
import android.animation.ObjectAnimator
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.skd.dictionary.R
import com.skd.dictionary.utils.ClipPlayer
import com.skd.dictionary.utils.QuizAnswer
import com.skd.dictionary.utils.QuizQuestion
import kotlin.random.Random

/**
 * The picture quiz of the Read tab, a bright game show. Along the top is a journey with a stop for
 * each question: a new animal friend walks along it and asks each question, and stars fill in
 * behind. Answers bounce in as chunky coloured buttons, the picture floats, and right answers in a
 * row light up a streak badge. At the end a trophy with one to three stars. Each question is read aloud, then each answer is read as it
 * lights up. A right answer glows green, bursts into stars and earns a star if it was the first
 * try; a wrong one shakes, and the child tries again. At the end a trophy shows the stars.
 */
class QuizScreen(
    private val root: View,
    private val clips: ClipPlayer,
    private var cheers: Map<String, List<String>>,
    private val onClose: () -> Unit,
) {

    /** The cheers of the language now being read. */
    fun setCheers(said: Map<String, List<String>>) {
        cheers = said
    }
    private val context = root.context
    private val stars: LinearLayout = root.findViewById(R.id.quizStars)
    private val picture: TextView = root.findViewById(R.id.tvQuizPicture)
    private val prompt: TextView = root.findViewById(R.id.tvQuizPrompt)
    private val answersBox: LinearLayout = root.findViewById(R.id.quizAnswers)
    private val board: View = root.findViewById(R.id.quizBoard)
    private val done: View = root.findViewById(R.id.quizDone)
    private val doneText: TextView = root.findViewById(R.id.tvQuizDone)
    private val burst: FrameLayout = root.findViewById(R.id.quizBurst)
    private val confetti: com.skd.dictionary.view.ConfettiView = root.findViewById(R.id.quizConfetti)
    private val friend: TextView = root.findViewById(R.id.tvQuizFriend)
    private val tiles = listOf(R.drawable.bg_quiz_tile_1, R.drawable.bg_quiz_tile_2, R.drawable.bg_quiz_tile_3, R.drawable.bg_quiz_tile_4)
    private val streakBadge: TextView = root.findViewById(R.id.tvQuizStreak)
    private val doneStars: LinearLayout = root.findViewById(R.id.quizDoneStars)
    private val friends = listOf("🦉", "🐼", "🦊", "🐨", "🐯", "🐰", "🐸", "🐶", "🐱", "🐵")
    private val glows = listOf(0xFFFFF3C4.toInt(), 0xFFDDF4FF.toInt(), 0xFFFFE4EF.toInt(), 0xFFE3FBE3.toInt(), 0xFFEDE4FF.toInt())
    private var streak = 0
    private var stops: List<TextView> = emptyList()
    private var floating: ObjectAnimator? = null

    private var questions: List<QuizQuestion> = emptyList()
    private var index = 0
    private var score = 0
    private var firstTry = true
    private var locked = false
    private var turn = 0
    private var cards: List<View> = emptyList()
    private var shown: List<QuizAnswer> = emptyList()

    init {
        root.findViewById<View>(R.id.btnQuizBack).setOnClickListener { onClose() }
        // Hearing the question again waits while a right answer is cheered, or the quiz would stop
        root.findViewById<View>(R.id.btnQuizHear).setOnClickListener { if (!locked && board.isVisible) readQuestion() }
        root.findViewById<View>(R.id.btnQuizAgain).setOnClickListener { start(questions) }
        root.findViewById<View>(R.id.btnQuizDoneBack).setOnClickListener { onClose() }
    }

    val isOpen get() = root.isVisible

    /** Which quiz this is, for its saved scores, and its name in the parents' report. */
    var scoreKey = ""
    var scoreLabel = ""

    fun start(list: List<QuizQuestion>) {
        turn++
        questions = list
        index = 0
        score = 0
        root.isVisible = true
        // Slow and gentle, so small children can follow every word
        clips.pace = QUIZ_PACE
        done.isVisible = false
        board.isVisible = true
        streak = 0
        streakBadge.isVisible = false
        stars.removeAllViews()
        stops = List(list.size) {
            AppCompatTextView(context).apply {
                gravity = android.view.Gravity.CENTER
                stars.addView(this, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            }
        }
        show()
    }

    fun close() {
        turn++
        floating?.cancel()
        confetti.clear()
        clips.stopSpeaking()
        clips.pace = 1f
        root.isVisible = false
    }

    private fun show() {
        val q = questions[index]
        firstTry = true
        locked = false
        showJourney()
        // A new friend asks each question, and the picture sits on a new soft colour
        friend.text = friends[index % friends.size]
        picture.background = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = 36 * context.resources.displayMetrics.density
            setColor(glows[index % glows.size])
            setStroke((5 * context.resources.displayMetrics.density).toInt(), 0xFFFFC94D.toInt())
        }
        picture.text = q.picture
        picture.isVisible = q.picture.isNotEmpty()
        prompt.text = q.prompt
        shown = q.answers.shuffled()
        answersBox.removeAllViews()
        val inflater = LayoutInflater.from(context)
        // Big tiles, each its own bright colour: three in one row, otherwise two to a row
        val across = if (shown.size == 3) 3 else 2
        val rows = shown.chunked(across).map { pair ->
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER
                weightSum = across.toFloat()
                answersBox.addView(this, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            } to pair
        }
        var n = 0
        cards = rows.flatMap { (row, pair) ->
            pair.map { answer ->
                val i = n++
                inflater.inflate(R.layout.item_quiz_answer, row, false).apply {
                    setBackgroundResource(tiles[i % tiles.size])
                    findViewById<TextView>(R.id.tvAnswerSymbol).text = answer.symbol
                    findViewById<TextView>(R.id.tvAnswerLabel).apply {
                        text = answer.label
                        isVisible = answer.label.isNotEmpty()
                    }
                    contentDescription = answer.say
                    setOnClickListener { pick(this, answer) }
                    // Each button bounces in with a little twist
                    alpha = 0f
                    scaleX = 0.3f
                    scaleY = 0.3f
                    rotation = if (i % 2 == 0) -12f else 12f
                    animate().alpha(1f).scaleX(1f).scaleY(1f).rotation(0f).setStartDelay(300L + 140L * i).setDuration(450)
                        .setInterpolator(OvershootInterpolator(2.2f)).start()
                    row.addView(this)
                }
            }
        }
        friend.animate().translationY(-14f).setDuration(220).withEndAction {
            friend.animate().translationY(0f).setDuration(260).setInterpolator(OvershootInterpolator(3f)).start()
        }.start()
        picture.scaleX = 0.4f
        picture.scaleY = 0.4f
        picture.animate().scaleX(1f).scaleY(1f).setDuration(420).setInterpolator(OvershootInterpolator(2.5f)).start()
        // The picture floats gently while the child thinks
        floating?.cancel()
        floating = ObjectAnimator.ofFloat(picture, View.TRANSLATION_Y, -8f, 8f).apply {
            duration = 1300
            repeatMode = android.animation.ValueAnimator.REVERSE
            repeatCount = android.animation.ValueAnimator.INFINITE
            interpolator = android.view.animation.AccelerateDecelerateInterpolator()
            start()
        }
        readQuestion()
    }

    /** The journey: stars for the questions done, the friend on this one, dots for those to come. */
    private fun showJourney() {
        stops.forEachIndexed { i, stop ->
            stop.animate().cancel()
            when {
                i < index -> { stop.text = if (stop.tag == true) "⭐" else "✔️"; stop.textSize = 15f; stop.alpha = 1f; stop.scaleX = 1f; stop.scaleY = 1f }
                i == index -> {
                    stop.text = friends[index % friends.size]
                    stop.textSize = 22f
                    stop.alpha = 1f
                    stop.scaleX = 0.3f; stop.scaleY = 0.3f
                    stop.animate().scaleX(1f).scaleY(1f).setDuration(400).setInterpolator(OvershootInterpolator(3f)).start()
                }
                else -> { stop.text = "●"; stop.textSize = 12f; stop.setTextColor(0xCCFFFFFF.toInt()); stop.alpha = 0.8f }
            }
        }
    }

    /** Reads the question, then each answer as it lights up. */
    private fun readQuestion() {
        val q = questions.getOrNull(index) ?: return
        val t = ++turn
        clips.say(q.prompt) { later(t, PAUSE_AFTER_QUESTION) { readAnswer(0) } }
    }

    private fun readAnswer(i: Int) {
        if (locked || i >= shown.size || !root.isVisible) return
        val card = cards.getOrNull(i) ?: return
        card.animate().scaleX(1.08f).scaleY(1.08f).setDuration(160).withEndAction {
            card.animate().scaleX(1f).scaleY(1f).setDuration(200).start()
        }.start()
        val t = turn
        clips.say(shown[i].say) { later(t, PAUSE_BETWEEN_ANSWERS) { readAnswer(i + 1) } }
    }

    private fun pick(card: View, answer: QuizAnswer) {
        if (locked) return
        val q = questions[index]
        if (answer == q.right) {
            locked = true
            clips.sound(ClipPlayer.CHIME)
            card.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.quiz_right))
            card.animate().scaleX(1.15f).scaleY(1.15f).setDuration(200)
                .setInterpolator(OvershootInterpolator(3f)).start()
            cards.filter { it !== card }.forEach { it.animate().alpha(0.35f).setDuration(200).start() }
            celebrate(card)
            friend.animate().rotationBy(360f).scaleX(1.25f).scaleY(1.25f).setDuration(500).withEndAction {
                friend.animate().scaleX(1f).scaleY(1f).setDuration(250).start()
            }.start()
            if (firstTry) {
                score++
                streak++
                stops.getOrNull(index)?.tag = true
                if (streak >= 2) {
                    streakBadge.text = context.getString(R.string.quiz_streak, streak)
                    streakBadge.isVisible = true
                    streakBadge.scaleX = 0.2f; streakBadge.scaleY = 0.2f
                    streakBadge.animate().scaleX(1f).scaleY(1f).setDuration(420).setInterpolator(OvershootInterpolator(3f)).start()
                }
            } else {
                streak = 0
                streakBadge.isVisible = false
            }
            // A big tick pops up on the right answer
            celebrateTick(card)
            val t = ++turn
            clips.say(cheers["right"].orEmpty().randomOrNull() ?: "Well done!") { later(t, 500) { next() } }
        } else {
            firstTry = false
            clips.sound(ClipPlayer.BOOP)
            card.isEnabled = false
            card.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.quiz_wrong))
            ObjectAnimator.ofFloat(card, View.TRANSLATION_X, 0f, -18f, 16f, -10f, 6f, 0f).setDuration(420).start()
            ObjectAnimator.ofFloat(friend, View.ROTATION, 0f, -12f, 12f, -8f, 0f).setDuration(500).start()
            card.animate().alpha(0.5f).setDuration(300).start()
            clips.say(cheers["again"].orEmpty().randomOrNull() ?: "Try again!")
        }
    }

    private fun celebrateTick(card: View) {
        val loc = IntArray(2).also { card.getLocationInWindow(it) }
        val base = IntArray(2).also { burst.getLocationInWindow(it) }
        val tick = AppCompatTextView(context).apply { text = "✅"; textSize = 54f }
        burst.addView(tick, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        tick.x = loc[0] - base[0] + card.width / 2f - 40f
        tick.y = loc[1] - base[1] + card.height / 2f - 60f
        tick.scaleX = 0f; tick.scaleY = 0f
        tick.animate().scaleX(1.2f).scaleY(1.2f).setDuration(300).setInterpolator(OvershootInterpolator(3f)).withEndAction {
            tick.animate().alpha(0f).translationYBy(-60f).setStartDelay(500).setDuration(400).withEndAction { burst.removeView(tick) }.start()
        }.start()
    }

    /**
     * Runs [then] after [ms], unless something newer has happened since [t] was taken (the question
     * was asked again, the quiz restarted or closed): a stale step must never move the quiz on.
     */
    private fun later(t: Int, ms: Long, then: () -> Unit) {
        root.postDelayed({ if (t == turn && root.isVisible) then() }, ms)
    }

    private fun next() {
        if (!root.isVisible) return
        index++
        if (index < questions.size) show() else finish()
    }

    private fun finish() {
        floating?.cancel()
        streakBadge.isVisible = false
        board.isVisible = false
        done.isVisible = true
        doneText.text = context.getString(R.string.quiz_done, score, questions.size)
        if (scoreKey.isNotEmpty()) {
            val newBest = com.skd.dictionary.utils.KidRecord.score(context, scoreKey, scoreLabel, score, questions.size)
            val best = com.skd.dictionary.utils.KidRecord.best(context, scoreKey)
            if (best != null) doneText.append("\n" + context.getString(
                if (newBest && best.plays > 1) R.string.score_new_best else R.string.score_best, best.best, best.outOf))
        }
        val earned = when {
            score * 10 >= questions.size * 8 -> 3
            score * 2 >= questions.size -> 2
            else -> 1
        }
        doneStars.removeAllViews()
        for (i in 0 until 3) {
            doneStars.addView(AppCompatTextView(context).apply {
                text = "⭐"
                textSize = 44f
                alpha = if (i < earned) 1f else 0.25f
                scaleX = 0f; scaleY = 0f
                animate().scaleX(1f).scaleY(1f).setStartDelay(500L + 300L * i).setDuration(400)
                    .setInterpolator(OvershootInterpolator(3f))
                    .withStartAction { if (i < earned) clips.sound(ClipPlayer.SPARKLE) }.start()
            })
        }
        val trophy = root.findViewById<View>(R.id.tvQuizTrophy)
        trophy.scaleX = 0f; trophy.scaleY = 0f
        trophy.animate().scaleX(1f).scaleY(1f).setDuration(600).setInterpolator(OvershootInterpolator(2f)).start()
        celebrate(trophy)
        confetti.rain()
        clips.say(cheers["quiz_done"].orEmpty().firstOrNull() ?: "Great work!")
    }

    /** Stars and sparkles fly out from [from]. */
    private fun celebrate(from: View) {
        val loc = IntArray(2).also { from.getLocationInWindow(it) }
        val base = IntArray(2).also { burst.getLocationInWindow(it) }
        val cx = loc[0] - base[0] + from.width / 2f
        val cy = loc[1] - base[1] + from.height / 2f
        confetti.burst(cx, cy, 20)
        val density = context.resources.displayMetrics.density
        repeat(12) {
            val bit = AppCompatTextView(context).apply {
                text = listOf("⭐", "✨", "🎉", "💛").random()
                textSize = 22f
            }
            burst.addView(bit, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            bit.x = cx
            bit.y = cy
            val angle = Random.nextDouble(0.0, Math.PI * 2)
            val reach = (60 + Random.nextInt(80)) * density
            bit.animate()
                .translationXBy((Math.cos(angle) * reach).toFloat())
                .translationYBy((Math.sin(angle) * reach).toFloat())
                .rotation(Random.nextInt(-180, 180).toFloat())
                .alpha(0f)
                .setDuration(900)
                .setInterpolator(DecelerateInterpolator())
                .withEndAction { burst.removeView(bit) }
                .start()
        }
    }

    private companion object {
        const val QUIZ_PACE = 0.85f
        const val PAUSE_AFTER_QUESTION = 800L
        const val PAUSE_BETWEEN_ANSWERS = 650L
    }
}
