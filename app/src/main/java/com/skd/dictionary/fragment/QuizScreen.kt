package com.skd.dictionary.fragment

import android.view.View
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.isVisible
import com.skd.dictionary.R
import com.skd.dictionary.ui.AnswerLook
import com.skd.dictionary.ui.QuizGame
import com.skd.dictionary.ui.QuizUi
import com.skd.dictionary.ui.WordbloomTheme
import com.skd.dictionary.utils.ClipPlayer
import com.skd.dictionary.utils.QuizQuestion
import com.skd.dictionary.view.ConfettiView

/**
 * The picture quiz of the Read tab, a bright game show, drawn with Jetpack Compose ([QuizGame]).
 * Along the top is a journey with a stop for each question: a new animal friend asks each
 * question, and stars fill in behind. Answers bounce in as chunky coloured buttons, the picture
 * floats, and right answers in a row light up a streak badge. Each question is read aloud, then
 * each answer as it lights up. A right answer glows green with a tick and confetti and earns a
 * star if it was the first try; a wrong one shakes, and the child tries again. At the end a
 * trophy with one to three stars.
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
    private val confetti: ConfettiView = root.findViewById(R.id.quizConfetti)
    private val friends = listOf("🦉", "🐼", "🦊", "🐨", "🐯", "🐰", "🐸", "🐶", "🐱", "🐵")
    private val glows = listOf(0xFFFFF3C4, 0xFFDDF4FF, 0xFFFFE4EF, 0xFFE3FBE3, 0xFFEDE4FF)
    private val ui = QuizUi()

    private var questions: List<QuizQuestion> = emptyList()
    private var index = 0
    private var score = 0
    private var firstTry = true
    private var locked = false
    private var turn = 0

    init {
        root.findViewById<ComposeView>(R.id.quizCompose).setContent {
            WordbloomTheme {
                QuizGame(
                    ui,
                    onBack = onClose,
                    // Hearing the question again waits while a right answer is cheered, or the quiz would stop
                    onHear = { if (!locked && !ui.done) readQuestion() },
                    onPick = ::pick,
                    onAgain = { start(questions) },
                    onStar = { clips.sound(ClipPlayer.SPARKLE) },
                )
            }
        }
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
        ui.done = false
        ui.streak = 0
        ui.earned.clear()
        ui.count = list.size
        show()
    }

    fun close() {
        turn++
        confetti.clear()
        clips.stopSpeaking()
        clips.pace = 1f
        root.isVisible = false
    }

    private fun show() {
        val q = questions[index]
        firstTry = true
        locked = false
        ui.places.clear()
        // A new friend asks each question, and the picture sits on a new soft colour
        ui.friend = friends[index % friends.size]
        ui.glow = Color(glows[index % glows.size])
        ui.picture = q.picture
        ui.prompt = q.prompt
        ui.answers.clear()
        ui.answers.addAll(q.answers.shuffled())
        ui.looks.clear()
        ui.looks.addAll(List(ui.answers.size) { AnswerLook.PLAIN })
        ui.reading = -1
        ui.question = index
        readQuestion()
    }

    /** Reads the question, then each answer as it lights up. */
    private fun readQuestion() {
        val q = questions.getOrNull(index) ?: return
        val t = ++turn
        clips.say(q.prompt) { later(t, PAUSE_AFTER_QUESTION) { readAnswer(0) } }
    }

    private fun readAnswer(i: Int) {
        if (locked || i >= ui.answers.size || !root.isVisible) {
            ui.reading = -1
            return
        }
        ui.reading = i
        val t = turn
        later(t, 360) { if (ui.reading == i) ui.reading = -1 }
        clips.say(ui.answers[i].say) { later(t, PAUSE_BETWEEN_ANSWERS) { readAnswer(i + 1) } }
    }

    private fun pick(i: Int) {
        if (locked) return
        val q = questions[index]
        val answer = ui.answers.getOrNull(i) ?: return
        if (answer == q.right) {
            locked = true
            ui.reading = -1
            clips.sound(ClipPlayer.CHIME)
            ui.looks.indices.forEach { j -> ui.looks[j] = if (j == i) AnswerLook.RIGHT else AnswerLook.FADED }
            ui.cheers++
            ui.places[i]?.let { confetti.burst(it.center.x, it.center.y, 24) }
            if (firstTry) {
                score++
                ui.streak++
            } else {
                ui.streak = 0
            }
            ui.earned.add(firstTry)
            val t = ++turn
            clips.say(cheers["right"].orEmpty().randomOrNull() ?: "Well done!") { later(t, 500) { next() } }
        } else {
            firstTry = false
            clips.sound(ClipPlayer.BOOP)
            ui.looks[i] = AnswerLook.WRONG
            ui.shakes++
            clips.say(cheers["again"].orEmpty().randomOrNull() ?: "Try again!")
        }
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
        ui.streak = 0
        var said = context.getString(R.string.quiz_done, score, questions.size)
        if (scoreKey.isNotEmpty()) {
            val newBest = com.skd.dictionary.utils.KidRecord.score(context, scoreKey, scoreLabel, score, questions.size)
            val best = com.skd.dictionary.utils.KidRecord.best(context, scoreKey)
            if (best != null) said += "\n" + context.getString(
                if (newBest && best.plays > 1) R.string.score_new_best else R.string.score_best, best.best, best.outOf)
        }
        ui.doneText = said
        ui.doneStars = when {
            score * 10 >= questions.size * 8 -> 3
            score * 2 >= questions.size -> 2
            else -> 1
        }
        ui.done = true
        confetti.rain()
        clips.say(cheers["quiz_done"].orEmpty().firstOrNull() ?: "Great work!")
    }

    private companion object {
        const val QUIZ_PACE = 0.85f
        const val PAUSE_AFTER_QUESTION = 800L
        const val PAUSE_BETWEEN_ANSWERS = 650L
    }
}
