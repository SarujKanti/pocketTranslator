package com.skd.dictionary.fragment

import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.content.ContextCompat
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import com.skd.dictionary.R
import com.skd.dictionary.utils.AppSettings
import com.skd.dictionary.utils.CardGroup
import com.skd.dictionary.utils.Curriculum
import com.skd.dictionary.utils.KidRecord
import com.skd.dictionary.utils.Lesson
import com.skd.dictionary.utils.Link
import com.skd.dictionary.utils.Question
import com.skd.dictionary.utils.ReadingCatalogue
import com.skd.dictionary.utils.Round
import com.skd.dictionary.utils.Speaker
import com.skd.dictionary.utils.Task
import kotlin.random.Random

/**
 * School English for the child's class: the list of its lessons, with a note for grown-ups, and the
 * lesson that is open — cards to hear, questions to answer or tiles to put in order.
 */
class LessonsFragment : Fragment(R.layout.fragment_lessons) {

    private var classIndex = 0
    private var openId: String? = null
    private var onScreen = false
    /** A lesson led to another screen, so the list's stars are out of date. */
    private var stale = false
    private lateinit var speaker: Speaker

    private val course get() = Curriculum.course(classIndex)

    /** Back leaves a lesson for the list before it leaves the screen. */
    private val back = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = showList()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        speaker = Speaker(requireContext())
        classIndex = savedInstanceState?.getInt(KEY_CLASS) ?: AppSettings(requireContext()).classIndex
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, back)
        val lesson = savedInstanceState?.getString(KEY_LESSON)?.let { id -> course.lessons.firstOrNull { it.id == id } }
        if (lesson == null) showList() else open(lesson)
    }

    /** Shows [index]'s list of lessons; called as the screen is opened from Home. */
    fun showClass(index: Int) {
        classIndex = index
        showList()
    }

    fun setOnScreen(on: Boolean) {
        onScreen = on
        back.isEnabled = on && openId != null
        if (!on && view != null) speaker.stop()
        if (on && stale) showList()
    }

    /** Speaks only while the lessons are what the child is looking at. */
    private fun say(on: View, lines: List<String>, line: ((Int) -> Unit)? = null, end: (() -> Unit)? = null) {
        if (onScreen) speaker.say(on, lines, line = line, end = end)
    }

    private val board get() = requireView().findViewById<android.widget.FrameLayout>(R.id.lessonBoard)

    // ── The list ──

    private fun showList() {
        val view = view ?: return
        speaker.stop()
        openId = null
        stale = false
        back.isEnabled = false
        board.removeAllViews()
        board.isVisible = false
        val scroll = view.findViewById<NestedScrollView>(R.id.lessonListScroll)
        scroll.isVisible = true
        val list = view.findViewById<LinearLayout>(R.id.lessonList)
        list.removeAllViews()

        val done = AppSettings(requireContext()).doneLessons(course.level)
        val finished = course.lessons.count { it.id in done }
        list.addView(card {
            addView(label(getString(R.string.lessons_done, finished, course.lessons.size), 18f, bold = true))
            addView(ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = course.lessons.size
                progress = finished
                progressTintList = ContextCompat.getColorStateList(context, R.color.primary)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(12)).apply { topMargin = dp(8) })
        })
        course.lessons.forEach { lesson ->
            val row = layoutInflater.inflate(R.layout.item_lesson, list, false)
            row.findViewById<TextView>(R.id.tvLessonIcon).text = lesson.icon
            row.findViewById<TextView>(R.id.tvLessonTitle).text = lesson.title
            row.findViewById<TextView>(R.id.tvLessonAbout).text = lesson.about
            row.findViewById<TextView>(R.id.tvLessonDone).text = if (lesson.id in done) "⭐" else "›"
            row.setOnClickListener { open(lesson) }
            list.addView(row)
        }
        list.addView(card {
            addView(label(getString(R.string.lessons_for_parents), 17f, bold = true))
            addView(label(course.goal, 14f))
            addView(label(getString(R.string.lessons_try_home), 15f, bold = true))
            course.atHome.forEach { addView(label("•  $it", 14f)) }
            addView(label(getString(R.string.lessons_note), 12f, muted = true))
        })
    }

    private fun card(fill: LinearLayout.() -> Unit) = LinearLayout(requireContext()).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundResource(R.drawable.bg_card)
        setPadding(dp(14), dp(12), dp(14), dp(14))
        fill()
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { bottomMargin = dp(8) }
    }

    private fun label(text: String, size: Float, bold: Boolean = false, muted: Boolean = false) =
        AppCompatTextView(requireContext()).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, if (muted) R.color.text_secondary else R.color.text_primary))
            setPadding(0, dp(3), 0, dp(3))
        }

    // ── A lesson ──

    private fun open(lesson: Lesson) {
        val task = lesson.task
        if (task is Task.Open) {
            // A screen the app already has; being sent there is the lesson
            done(lesson.id)
            stale = true
            (activity as? HomeHost)?.openFromHome(
                when (task.link) {
                    Link.WRITING -> HomePlace.ENGLISH
                    Link.RHYMES -> HomePlace.RHYMES
                    Link.STORIES -> HomePlace.STORIES
                }
            )
            return
        }
        speaker.stop()
        openId = lesson.id
        back.isEnabled = onScreen
        requireView().findViewById<View>(R.id.lessonListScroll).isVisible = false
        board.removeAllViews()
        board.isVisible = true
        when (task) {
            is Task.Cards -> showCards(lesson, task.groups)
            is Task.Quiz -> showQuiz(lesson, task.make(Random.Default))
            is Task.Build -> showBuild(lesson, task.rounds)
            is Task.Open -> Unit
        }
    }

    private fun className() = ReadingCatalogue.groups[classIndex].name

    private fun done(id: String) = AppSettings(requireContext()).lessonDone(course.level, id)

    private fun showCards(lesson: Lesson, groups: List<CardGroup>) {
        val page = layoutInflater.inflate(R.layout.lesson_cards, board, false)
        board.addView(page)
        var group = 0
        var index = 0
        var heard = 0
        val chips = page.findViewById<LinearLayout>(R.id.cardGroups)
        val parts = page.findViewById<LinearLayout>(R.id.cardParts)

        fun light(at: Int) {
            for (i in 0 until parts.childCount) parts.getChildAt(i).isSelected = i == at
        }

        fun say() {
            val card = groups[group].cards[index]
            light(-1)
            say(page, card.say, line = { light(it) }, end = { light(-1) })
        }

        fun show() {
            val cards = groups[group].cards
            val card = cards[index]
            page.findViewById<TextView>(R.id.tvCardCount).text = getString(R.string.lesson_count, index + 1, cards.size)
            // A card with no picture shows its word where the picture would be
            val picture = card.picture.ifEmpty { card.title }
            page.findViewById<TextView>(R.id.tvCardPicture).text = picture
            page.findViewById<TextView>(R.id.tvCardWord).apply {
                text = card.title
                isVisible = card.picture.isNotEmpty()
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (card.title.length > 12) 24f else 32f)
            }
            page.findViewById<TextView>(R.id.tvCardLine).apply {
                text = card.line
                isVisible = card.line.isNotEmpty()
            }
            parts.removeAllViews()
            card.parts.forEach { parts.addView(tile(it), LinearLayout.LayoutParams(dp(52), dp(48)).apply { marginEnd = dp(4) }) }
            for (i in 0 until chips.childCount) chips.getChildAt(i).isSelected = i == group
        }

        fun go(by: Int) {
            val size = groups[group].cards.size
            index = Math.floorMod(index + by, size)
            show()
            say()
            // Hearing a few cards counts the lesson as done
            if (++heard >= minOf(CARDS_TO_FINISH, size)) done(lesson.id)
        }

        page.findViewById<View>(R.id.cardGroupsScroll).isVisible = groups.size > 1
        groups.forEachIndexed { at, one ->
            val chip = tile(one.name).apply {
                setPadding(dp(14), 0, dp(14), 0)
                setOnClickListener {
                    group = at
                    index = 0
                    show()
                    say()
                }
            }
            chips.addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)).apply { marginEnd = dp(6) })
        }
        page.findViewById<View>(R.id.btnCardPrev).setOnClickListener { go(-1) }
        page.findViewById<View>(R.id.btnCardNext).setOnClickListener { go(1) }
        page.findViewById<View>(R.id.btnCardSay).setOnClickListener { say() }
        page.findViewById<View>(R.id.cardFace).setOnClickListener { say() }
        show()
        say()
    }

    /** A rounded chip, lit while it is selected. */
    private fun tile(text: String) = AppCompatTextView(requireContext()).apply {
        this.text = text
        gravity = Gravity.CENTER
        maxLines = 1
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        setBackgroundResource(R.drawable.bg_letter_chip)
        setTextColor(ContextCompat.getColorStateList(context, R.color.letter_chip_text))
    }

    private fun showQuiz(lesson: Lesson, questions: List<Question>) {
        val page = layoutInflater.inflate(R.layout.lesson_quiz, board, false)
        board.addView(page)
        val choices = page.findViewById<LinearLayout>(R.id.quizChoices)
        val cheer = page.findViewById<TextView>(R.id.tvQuizSay)
        val next = page.findViewById<View>(R.id.btnQuizNext)
        var at = 0
        var right = 0

        fun ask(question: Question, whole: Boolean) {
            val line = if (whole && question.story.isNotEmpty()) "${question.story} ${question.ask}" else question.say
            say(page, listOf(line))
        }

        fun show() {
            val question = questions[at]
            var missed = false
            var answered = false
            page.findViewById<TextView>(R.id.tvQuizCount).text = getString(R.string.lesson_count, at + 1, questions.size)
            page.findViewById<TextView>(R.id.tvQuizAsk).text = question.ask
            page.findViewById<TextView>(R.id.tvQuizPicture).text = question.picture
            cheer.text = ""
            next.isInvisible = true
            page.findViewById<View>(R.id.btnQuizListen).setOnClickListener { ask(question, whole = true) }
            choices.removeAllViews()
            // Short answers sit side by side; long ones go one under another
            val across = if (question.choices.any { it.label.length > 7 }) 1 else if (question.choices.size == 4) 2 else 3
            question.choices.withIndex().chunked(across).forEach { line ->
                val row = LinearLayout(requireContext())
                choices.addView(row)
                line.forEach { (index, choice) ->
                    val button = tile(choice.label).apply {
                        // Pictures are drawn bigger than letters and words
                        // All of a question's answers are one size
                        val size = when {
                            across == 1 -> 22f
                            choice.label.none { it.isLetter() } -> 44f
                            else -> 30f
                        }
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
                        contentDescription = choice.spoken
                    }
                    button.setOnClickListener {
                        if (answered) return@setOnClickListener
                        if (index == question.answer) {
                            answered = true
                            if (!missed) right++
                            button.isSelected = true
                            cheer.setText(R.string.lesson_very_good)
                            say(page, listOf(choice.spoken, getString(R.string.lesson_very_good)))
                            next.isInvisible = false
                        } else {
                            missed = true
                            button.alpha = 0.35f
                            cheer.setText(R.string.lesson_try_again)
                            say(page, listOf(choice.spoken, getString(R.string.lesson_try_again)))
                        }
                    }
                    row.addView(button, LinearLayout.LayoutParams(0, dp(if (across == 1) 52 else 76), 1f).apply {
                        setMargins(dp(4), dp(4), dp(4), dp(4))
                    })
                }
            }
            ask(question, whole = false)
        }

        next.setOnClickListener {
            if (++at < questions.size) {
                show()
            } else {
                // The parents' report keeps each quiz's last and best score
                val name = "${lesson.title} (${className()})"
                KidRecord.score(requireContext(), "school_${course.level}_${lesson.id}", name, right, questions.size)
                finish(lesson, getString(R.string.lesson_score, right, questions.size))
            }
        }
        show()
    }

    private fun showBuild(lesson: Lesson, rounds: List<Round>) {
        val page = layoutInflater.inflate(R.layout.lesson_quiz, board, false)
        board.addView(page)
        val slots = page.findViewById<LinearLayout>(R.id.quizSlots)
        val choices = page.findViewById<LinearLayout>(R.id.quizChoices)
        val cheer = page.findViewById<TextView>(R.id.tvQuizSay)
        val next = page.findViewById<View>(R.id.btnQuizNext)
        slots.isVisible = true
        var at = 0

        fun show() {
            val round = rounds[at]
            var placed = 0
            page.findViewById<TextView>(R.id.tvQuizCount).text = getString(R.string.lesson_count, at + 1, rounds.size)
            page.findViewById<TextView>(R.id.tvQuizAsk).text = round.ask
            page.findViewById<TextView>(R.id.tvQuizPicture).text = round.picture
            cheer.text = ""
            next.isInvisible = true
            page.findViewById<View>(R.id.btnQuizListen).setOnClickListener { say(page, listOf(round.say)) }

            slots.removeAllViews()
            round.tiles.forEach {
                slots.addView(tile(""), LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginStart = dp(2); marginEnd = dp(2) })
            }
            choices.removeAllViews()
            val mixed = (round.tiles + round.extra).shuffled().let {
                // Never hand the answer over already in order
                if (it.take(round.tiles.size) == round.tiles) it.reversed() else it
            }
            val across = minOf(TILES_ACROSS, mixed.size)
            mixed.chunked(across).forEach { line ->
                // Tiles keep one width, so a short last row sits in the middle rather than stretching
                val row = LinearLayout(requireContext()).apply {
                    gravity = Gravity.CENTER
                    weightSum = across.toFloat()
                }
                choices.addView(row)
                line.forEach { text ->
                    val button = tile(text).apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (text.none { it.isLetter() }) 36f else 24f)
                    }
                    button.setOnClickListener {
                        if (placed >= round.tiles.size) return@setOnClickListener
                        if (text != round.tiles[placed]) {
                            cheer.setText(R.string.lesson_try_again)
                            say(page, listOf(getString(R.string.lesson_try_again)))
                            return@setOnClickListener
                        }
                        (slots.getChildAt(placed++) as TextView).apply {
                            this.text = text
                            if (text.none { it.isLetter() }) setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
                        }
                        button.visibility = View.INVISIBLE
                        cheer.text = ""
                        if (placed == round.tiles.size) {
                            cheer.setText(R.string.lesson_very_good)
                            say(page, listOf(round.done, getString(R.string.lesson_very_good)))
                            next.isInvisible = false
                        } else if (text.any { it.isLetter() }) {
                            say(page, listOf(text))
                        }
                    }
                    row.addView(button, LinearLayout.LayoutParams(0, dp(60), 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
                }
            }
            say(page, listOf(round.say))
        }

        next.setOnClickListener {
            if (++at < rounds.size) show() else finish(lesson, getString(R.string.lesson_all_done))
        }
        show()
    }

    /** The lesson's last page: a cheer, and the way back or round again. */
    private fun finish(lesson: Lesson, result: String) {
        done(lesson.id)
        board.removeAllViews()
        val page = layoutInflater.inflate(R.layout.lesson_done, board, false)
        page.findViewById<TextView>(R.id.tvDoneResult).text = result
        page.findViewById<View>(R.id.btnDoneList).setOnClickListener { showList() }
        page.findViewById<View>(R.id.btnDoneAgain).setOnClickListener { open(lesson) }
        board.addView(page)
        say(page, listOf(getString(R.string.lesson_well_done)))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_CLASS, classIndex)
        outState.putString(KEY_LESSON, openId)
    }

    override fun onPause() {
        speaker.stop()
        super.onPause()
    }

    override fun onDestroyView() {
        speaker.shutdown()
        super.onDestroyView()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val CARDS_TO_FINISH = 5
        const val TILES_ACROSS = 4
        const val KEY_CLASS = "lesson_class"
        const val KEY_LESSON = "lesson_open"
    }
}
