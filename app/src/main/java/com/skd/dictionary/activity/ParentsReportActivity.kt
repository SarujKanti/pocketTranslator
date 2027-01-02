package com.skd.dictionary.activity

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.chip.ChipGroup
import com.google.android.material.navigation.NavigationBarView
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.skd.dictionary.R
import com.skd.dictionary.utils.GrownUp
import com.skd.dictionary.utils.Account
import com.skd.dictionary.utils.AppSettings
import com.skd.dictionary.utils.ChartProgress
import com.skd.dictionary.utils.Charts
import com.skd.dictionary.utils.KidRecord
import com.skd.dictionary.utils.KidScale
import com.skd.dictionary.utils.NumberGames
import com.skd.dictionary.utils.Profile
import com.skd.dictionary.utils.QuestionFile
import com.skd.dictionary.utils.ReadGames
import com.skd.dictionary.utils.ReadLanguage
import com.skd.dictionary.utils.ReadingCatalogue
import com.skd.dictionary.utils.ReportCard
import com.skd.dictionary.utils.ReportCard.Progress
import com.skd.dictionary.utils.Stars
import com.skd.dictionary.view.ClassTabs
import java.text.DateFormat
import java.util.Date

/**
 * The parents' report card, one class at a time: a summary with a card for every subject, then
 * tabs along the bottom for reading, charts, maths and practice. Kept on this phone only.
 */
class ParentsReportActivity : AppCompatActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(KidScale.wrap(newBase))
    }

    /** A subject of the report, with its own colour and picture all the way through. */
    private enum class Subject(
        @StringRes val title: Int,
        @DrawableRes val icon: Int,
        val accent: Int,
        val tab: Int,
    ) {
        RHYMES(R.string.parents_rhymes, R.drawable.ic_music_note, 0xFFD6336C.toInt(), R.id.report_reading),
        STORIES(R.string.parents_stories, R.drawable.ic_book_open, 0xFF5F48D9.toInt(), R.id.report_reading),
        CHARTS(R.string.home_charts, R.drawable.ic_report_charts, 0xFFD9590B.toInt(), R.id.report_charts),
        MATHS(R.string.home_maths, R.drawable.ic_report_maths, 0xFF1971C2.toInt(), R.id.report_maths),
        LETTERS(R.string.parents_letters, R.drawable.ic_pencil, 0xFF2B8A3E.toInt(), R.id.report_practice),
        WORDS(R.string.parents_part_play, R.drawable.ic_report_words, 0xFF9C36B5.toInt(), R.id.report_practice),
        QUIZ(R.string.parents_part_quiz, R.drawable.ic_report_quiz, 0xFF0B7285.toInt(), R.id.report_practice),
    }

    private val d get() = resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()
    private fun colour(id: Int) = ContextCompat.getColor(this, id)
    private val strongFont by lazy { ResourcesCompat.getFont(this, R.font.inter_600) }
    private val night get() =
        resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    /** A colour readable as words on the card: the accent itself, made lighter in the dark. */
    private fun ink(accent: Int) = if (night) ColorUtils.blendARGB(accent, Color.WHITE, 0.5f) else accent

    /** A faint wash of [accent] over the card. */
    private fun wash(accent: Int) = ColorUtils.blendARGB(colour(R.color.surface), accent, if (night) 0.22f else 0.09f)

    private var classIndex = 0
    private var tab = R.id.report_summary

    private lateinit var column: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var tabs: BottomNavigationView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        classIndex = savedInstanceState?.getInt(KEY_CLASS) ?: AppSettings(this).classIndex
        tab = savedInstanceState?.getInt(KEY_TAB) ?: R.id.report_summary

        val root = vertical().apply { setBackgroundColor(colour(R.color.report_page)) }
        val band = band()
        root.addView(band)

        scroll = ScrollView(this).apply { isFillViewport = true }
        // On a wide screen the cards keep a comfortable width in the middle
        column = object : LinearLayout(this) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val width = minOf(MeasureSpec.getSize(widthMeasureSpec), dp(WIDEST_DP))
                super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), heightMeasureSpec)
            }
        }.apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), 0, dp(16), dp(24))
            clipToPadding = false
        }
        scroll.addView(column, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER_HORIZONTAL))
        root.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        tabs = bottomTabs()
        root.addView(tabs, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        setContentView(root)
        // Light marks in the status bar, which sits on the purple band
        WindowCompat.getInsetsController(window, root).isAppearanceLightStatusBars = false
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, 0, bars.right, bars.bottom)
            band.setPadding(0, bars.top, 0, dp(12))
            // The bottom bar must not add the same room again
            WindowInsetsCompat.CONSUMED
        }
        show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_CLASS, classIndex)
        outState.putInt(KEY_TAB, tab)
    }

    private val childName get() = Profile.name(this)?.takeIf { it.isNotBlank() } ?: getString(R.string.report_child)

    // ── The frame around the report ──

    /** The purple top of the screen: the way back, the title and the classes. */
    private fun band() = vertical().apply {
        val r = dp(28).toFloat()
        background = heroColours().apply { cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r) }
        elevation = dp(4).toFloat()
        addView(header())
        addView(classTabs(), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setMargins(dp(16), dp(8), dp(16), 0)
        })
    }

    private fun heroColours() = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(colour(R.color.home_hero_start), colour(R.color.home_hero_middle), colour(R.color.home_hero_end)),
    )

    private fun header() = horizontal().apply {
        setPadding(dp(16), dp(8), dp(16), dp(4))
        addView(ImageButton(context).apply {
            setImageResource(R.drawable.ic_arrow_back)
            background = rounded(0x30FFFFFF, 22)
            imageTintList = ColorStateList.valueOf(Color.WHITE)
            contentDescription = getString(R.string.back)
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        addView(white(getString(R.string.parents_title), 21f, strong = true), weighted().apply { marginStart = dp(12) })
    }

    private fun classTabs() = ClassTabs(this).apply {
        setBackgroundResource(R.drawable.bg_class_bar)
        setPadding(dp(4), dp(4), dp(4), dp(4))
        elevation = dp(2).toFloat()
        ReadingCatalogue.groups.take(CLASSES).forEachIndexed { index, age ->
            val chip = layoutInflater.inflate(R.layout.item_age_group, this, false) as RadioButton
            chip.id = View.generateViewId()
            chip.isSaveEnabled = false
            chip.text = age.name
            chip.setOnClickListener {
                if (classIndex != index) {
                    classIndex = index
                    select(index)
                    show()
                }
            }
            addView(chip, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { if (index > 0) marginStart = dp(4) })
        }
        select(classIndex)
    }

    private fun bottomTabs() = BottomNavigationView(this).apply {
        inflateMenu(R.menu.menu_report)
        labelVisibilityMode = NavigationBarView.LABEL_VISIBILITY_LABELED
        val r = dp(24).toFloat()
        background = GradientDrawable().apply {
            setColor(colour(R.color.surface))
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        }
        elevation = dp(12).toFloat()
        val tints = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(colour(R.color.primary_dark), colour(R.color.text_secondary)),
        )
        itemIconTintList = tints
        itemTextColor = tints
        itemActiveIndicatorColor = ColorStateList.valueOf(ColorUtils.setAlphaComponent(colour(R.color.primary), 40))
        selectedItemId = tab
        setOnItemSelectedListener {
            tab = it.itemId
            show()
            true
        }
    }

    // ── What the record says ──

    private val group get() = ReadingCatalogue.groups[classIndex]
    private val level get() = ReadGames.level(group)

    private fun stories() = ReportCard.titles(
        group.stories,
        KidRecord.openedList(this, "story").toMap(),
        KidRecord.finishedList(this, "story"),
    ) { KidRecord.best(this, "story_${ReadingCatalogue.slug(it)}") != null }

    private fun rhymes() = ReportCard.titles(
        group.poems,
        KidRecord.openedList(this, "poem").toMap(),
        KidRecord.finishedList(this, "poem"),
    )

    private fun chartPictures() = Charts.chartsFor(classIndex).map { it to Charts.pictures(it, classIndex) }

    private fun mathsGames() = NumberGames.TILES.getValue(level)
        .filter { it != NumberGames.CHART && it != NumberGames.TABLE_CHART && it != NumberGames.TRACE }
        .map { (NumberGames.NAMES_OF[it]?.first ?: it) to "numbers_${level}_$it" }

    private fun wordGames(): List<Pair<String, String>> {
        val rows = QuestionFile.rows(this, "${ReadLanguage.ENGLISH}/play_$level.txt")
        return ReadGames.parsePlay(rows.joinToString("\n")).map { it.game }.distinct()
            .filter { it !in ReadGames.IN_COLOURING }
            .map { (ReadGames.NAMES[it]?.first ?: it) to "play_${ReadLanguage.ENGLISH}_${level}_$it" }
    }

    /** Nursery learns the capitals; LKG and UKG the small letters too. */
    private fun letterSets(): List<Pair<String, List<String>>> {
        val capitals = getString(R.string.report_capitals) to ('A'..'Z').map { "$it" }
        val small = getString(R.string.report_small) to ('a'..'z').map { "$it" }
        return if (classIndex == 0) listOf(capitals) else listOf(capitals, small)
    }

    private fun traced() = KidRecord.letters(this).filter { it.first == ENGLISH_ALPHABET }.associate { it.second to it.third }

    private val quizKey get() = "quiz_${ReadLanguage.ENGLISH}_$level"

    /** How far along the class is in every subject. */
    private fun subjects(): List<Pair<Subject, Progress>> {
        val rhymes = rhymes()
        val stories = stories()
        val charts = chartPictures()
        val heard = ChartProgress.heard(this)
        val scores = KidRecord.scores(this).map { it.game }.toSet()
        val maths = mathsGames()
        val words = wordGames()
        val traced = traced()
        val letters = letterSets().flatMap { it.second }
        return listOf(
            Subject.RHYMES to Progress(rhymes.count { it.done }, rhymes.size),
            Subject.STORIES to Progress(stories.count { it.done }, stories.size),
            Subject.CHARTS to Progress(charts.sumOf { ChartProgress.count(it.second, heard) }, charts.sumOf { it.second.size }),
            Subject.MATHS to Progress(maths.count { it.second in scores }, maths.size),
            Subject.LETTERS to Progress(letters.count { it in traced }, letters.size),
            Subject.WORDS to Progress(words.count { it.second in scores }, words.size),
            Subject.QUIZ to Progress(if (quizKey in scores) 1 else 0, 1),
        )
    }

    // ── The tabs ──

    private fun show() {
        column.removeAllViews()
        when (tab) {
            R.id.report_reading -> reading()
            R.id.report_charts -> charts()
            R.id.report_maths -> maths()
            R.id.report_practice -> practice()
            else -> summary()
        }
        scroll.scrollTo(0, 0)
    }

    private fun summary() {
        val subjects = subjects()
        val time = KidRecord.time(this)
        val total = time.sumOf { it.second }

        column.addView(hero(subjects, total), margin(12))

        column.addView(text(getString(R.string.report_subjects), 17f, strong = true), margin(18))
        val across = if (resources.configuration.screenWidthDp >= 600) 3 else 2
        subjects.chunked(across).forEach { line ->
            val row = LinearLayout(this).apply { clipChildren = false }
            line.forEachIndexed { i, (subject, progress) ->
                row.addView(tile(subject, progress), LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply {
                    if (i > 0) marginStart = dp(10)
                })
            }
            column.addView(row, margin(10))
        }

        timeCard(time, total)
        footer()
    }

    /** Whose report this is, and the whole of it at a glance. */
    private fun hero(subjects: List<Pair<Subject, Progress>>, seconds: Long) = vertical().apply {
        background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(HERO_FROM, HERO_TO),
        ).apply { cornerRadius = dp(28).toFloat() }
        elevation = dp(4).toFloat()
        setPadding(dp(18), dp(18), dp(18), dp(16))

        val top = horizontal()
        top.addView(ImageView(context).apply {
            setImageDrawable(Profile.avatar(context, dp(52)))
            // A white circle around the photo or initial; the plain person icon needs room and a colour
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
            }
            val signedIn = Account.isSignedIn(context)
            val inset = dp(if (signedIn) 2 else 13)
            setPadding(inset, inset, inset, inset)
            if (!signedIn) imageTintList = ContextCompat.getColorStateList(context, R.color.home_hero_start)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(56), dp(56)))
        val words = vertical()
        words.addView(white(childName, 21f, strong = true))
        words.addView(white(getString(R.string.report_class, group.name), 13.5f, alpha = 230))
        words.addView(white(DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date()), 12f, alpha = 200))
        top.addView(words, weighted().apply { marginStart = dp(12); marginEnd = dp(8) })
        top.addView(ring(ReportCard.overall(subjects.map { it.second })))
        addView(top)

        val stats = LinearLayout(context)
        val started = subjects.count { it.second.done > 0 }
        listOf(
            minutes(seconds) to R.string.parents_time,
            "⭐ ${Stars.total(context)}" to R.string.report_stat_stars,
            getString(R.string.report_fraction, started, subjects.size) to R.string.report_stat_subjects,
        ).forEachIndexed { i, (value, label) ->
            val stat = vertical().apply {
                gravity = Gravity.CENTER_HORIZONTAL
                background = rounded(0x24FFFFFF, 16)
                setPadding(dp(6), dp(9), dp(6), dp(9))
            }
            stat.addView(white(value, 16f, strong = true).apply { gravity = Gravity.CENTER })
            stat.addView(white(getString(label), 11f, alpha = 210).apply { gravity = Gravity.CENTER })
            stats.addView(stat, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply { if (i > 0) marginStart = dp(8) })
        }
        addView(stats, margin(14))
    }

    /** One subject as a card of the report: tapping it opens its tab. */
    private fun tile(subject: Subject, progress: Progress) = vertical().apply {
        background = rounded(wash(subject.accent), 22, border = ColorUtils.setAlphaComponent(subject.accent, 60))
        clipToOutline = true
        foreground = ContextCompat.getDrawable(context, selectable())
        setPadding(dp(14), dp(14), dp(14), dp(14))
        setOnClickListener { tabs.selectedItemId = subject.tab }

        val top = horizontal()
        top.addView(badge(subject.icon, subject.accent))
        top.addView(text("${progress.percent}%", 19f, strong = true).apply {
            setTextColor(ink(subject.accent))
            gravity = Gravity.END
        }, weighted())
        addView(top)
        addView(text(getString(subject.title), 14.5f, strong = true), margin(10))
        addView(text(getString(R.string.report_of, progress.done, progress.total), 12.5f, muted = true), margin(1))
        addView(bar(progress, subject.accent), margin(8))
        addView(pill(getString(remark(progress)), subject.accent), LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
            topMargin = dp(9)
        })
    }

    @StringRes
    private fun remark(progress: Progress) = when (progress.remark) {
        ReportCard.Remark.NOT_STARTED -> R.string.report_remark_none
        ReportCard.Remark.STARTED -> R.string.report_remark_started
        ReportCard.Remark.GOING_WELL -> R.string.report_remark_well
        ReportCard.Remark.VERY_GOOD -> R.string.report_remark_very_good
        ReportCard.Remark.EXCELLENT -> R.string.report_remark_excellent
    }

    private fun timeCard(time: List<Pair<String, Long>>, total: Long) {
        val accent = TIME_ACCENT
        val body = section(R.drawable.ic_clock, accent, getString(R.string.parents_time), getString(R.string.report_time_note), minutes(total))
        if (time.isEmpty()) body.addView(text(getString(R.string.parents_nothing_yet), 14f, muted = true), margin(4))
        time.forEach { (part, seconds) ->
            val tint = partAccent(part)
            val row = horizontal()
            row.addView(View(this).apply { background = rounded(tint, 5) }, LinearLayout.LayoutParams(dp(10), dp(10)))
            row.addView(text(partName(part), 14f), weighted().apply { marginStart = dp(8) })
            row.addView(text(minutes(seconds), 14f, strong = true))
            body.addView(row, margin(8))
            val share = (seconds * 100 / total.coerceAtLeast(1)).toInt().coerceAtLeast(1)
            body.addView(bar(Progress(share, 100), tint), margin(5))
        }
    }

    private fun footer() {
        val note = horizontal().apply { gravity = Gravity.CENTER }
        note.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_shield)
            imageTintList = ContextCompat.getColorStateList(context, R.color.text_secondary)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(16), dp(16)))
        note.addView(text(getString(R.string.parents_private), 12f, muted = true), LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
            marginStart = dp(6)
        })
        column.addView(note, margin(18))

        val danger = colour(R.color.danger)
        column.addView(text(getString(R.string.parents_clear), 13.5f, strong = true).apply {
            setTextColor(danger)
            gravity = Gravity.CENTER
            minHeight = dp(44)
            setPadding(dp(20), 0, dp(20), 0)
            background = rounded(Color.TRANSPARENT, 22, border = ColorUtils.setAlphaComponent(danger, 110))
            setOnClickListener { GrownUp.ask(this@ParentsReportActivity) { askToClear() } }
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(12)
        })
    }

    private fun askToClear() {
        AlertDialog.Builder(this)
            .setMessage(R.string.parents_clear_ask)
            .setPositiveButton(R.string.parents_clear_yes) { _, _ ->
                KidRecord.clear(this)
                show()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun reading() {
        titles(Subject.RHYMES, rhymes(), R.string.report_heard)
        titles(Subject.STORIES, stories(), R.string.report_read)
    }

    /** One class's rhymes or stories: those begun on show, the rest folded away. */
    private fun titles(subject: Subject, list: List<ReportCard.Title>, times: Int) {
        val body = subjectSection(subject, Progress(list.count { it.done }, list.size))
        val (begun, waiting) = list.partition { it.done || it.opened > 0 }
        fun add(box: LinearLayout, titles: List<ReportCard.Title>) = titles.forEachIndexed { i, t ->
            if (i > 0 || box.childCount > 0) box.addView(line())
            val detail = when {
                t.opened > 0 -> getString(R.string.report_opened, t.opened)
                t.done -> getString(R.string.report_completed)
                else -> getString(R.string.report_not_yet)
            }
            val count = if (t.finished > 0) getString(times, t.finished) else null
            box.addView(status(t.title, detail, subject.accent, t.done, t.opened > 0, count))
        }
        if (begun.isEmpty()) body.addView(text(getString(R.string.report_none_started), 14f, muted = true), margin(4))
        else add(body, begun)
        if (waiting.isNotEmpty()) {
            folded(body, getString(R.string.report_more, waiting.size), subject.accent) { add(it, waiting) }
        }
    }

    private fun charts() {
        val heard = ChartProgress.heard(this)
        val accent = Subject.CHARTS.accent
        chartPictures().forEach { (chart, pictures) ->
            val progress = Progress(ChartProgress.count(pictures, heard), pictures.size)
            val tint = colour(chart.color)
            val body = section(
                Subject.CHARTS.icon, tint, getString(chart.title),
                getString(R.string.report_of, progress.done, progress.total), "${progress.percent}%", progress,
            )
            val (seen, unseen) = pictures.partition { it.id in heard }
            if (seen.isEmpty()) body.addView(text(getString(R.string.report_none_tapped), 14f, muted = true), margin(4))
            else body.addView(chips(seen.map { pill("✓ ${it.name}", tint, large = true) }), margin(4))
            if (unseen.isNotEmpty()) {
                folded(body, getString(R.string.report_more_charts, unseen.size), accent) { box ->
                    box.addView(chips(unseen.map { faintPill(it.name) }), margin(4))
                }
            }
        }
    }

    private fun maths() {
        val games = mathsGames()
        val scores = KidRecord.scores(this).associateBy { it.game }
        val body = subjectSection(Subject.MATHS, Progress(games.count { it.second in scores }, games.size))
        games(body, Subject.MATHS.accent, games, scores)
    }

    private fun games(box: LinearLayout, accent: Int, games: List<Pair<String, String>>, scores: Map<String, KidRecord.Score>) {
        games.forEachIndexed { i, (name, key) ->
            if (i > 0) box.addView(line())
            val score = scores[key]
            val detail = if (score == null) getString(R.string.report_not_played)
            else getString(R.string.report_played, score.plays, score.last)
            val best = score?.let { getString(R.string.report_best, it.best, it.outOf) }
            box.addView(status(name, detail, accent, done = score != null, started = score != null, side = best))
        }
    }

    private fun practice() {
        val traced = traced()
        val sets = letterSets()
        val all = sets.flatMap { it.second }
        val accent = Subject.LETTERS.accent
        val letterBody = subjectSection(Subject.LETTERS, Progress(all.count { it in traced }, all.size))
        sets.forEach { (name, list) ->
            letterBody.addView(text(name, 13f, strong = true), margin(8))
            list.chunked(LETTERS_ACROSS).forEach { line ->
                val row = LinearLayout(this)
                for (i in 0 until LETTERS_ACROSS) {
                    val letter = line.getOrNull(i)
                    val cell = if (letter == null) View(this) else letterTile(letter, traced[letter] ?: 0, accent)
                    row.addView(cell, LinearLayout.LayoutParams(0, dp(46), 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
                }
                letterBody.addView(row, margin(2))
            }
        }
        // Letters of other languages, when any were traced
        KidRecord.letters(this).filter { it.first != ENGLISH_ALPHABET }.groupBy { it.first }.forEach { (alphabet, list) ->
            letterBody.addView(text(alphabet, 13f, strong = true), margin(12))
            letterBody.addView(chips(list.map { pill("${it.second}  ×${it.third}", accent, large = true) }), margin(6))
        }

        val scores = KidRecord.scores(this).associateBy { it.game }
        val words = wordGames()
        val wordBody = subjectSection(Subject.WORDS, Progress(words.count { it.second in scores }, words.size))
        games(wordBody, Subject.WORDS.accent, words, scores)

        val quizBody = subjectSection(Subject.QUIZ, Progress(if (quizKey in scores) 1 else 0, 1))
        games(quizBody, Subject.QUIZ.accent, listOf(getString(R.string.report_picture_quiz) to quizKey), scores)
    }

    // ── Pieces ──

    private fun subjectSection(subject: Subject, progress: Progress) = section(
        subject.icon, subject.accent, getString(subject.title),
        getString(R.string.report_of, progress.done, progress.total), "${progress.percent}%", progress,
    )

    /** A card with a coloured head; what belongs under the head is added to the box returned. */
    private fun section(
        @DrawableRes icon: Int,
        accent: Int,
        title: String,
        note: String,
        figure: String,
        progress: Progress? = null,
    ): LinearLayout {
        val card = vertical().apply {
            background = rounded(colour(R.color.surface), 24, border = colour(R.color.card_border))
            clipToOutline = true
            elevation = dp(2).toFloat()
        }
        val head = vertical().apply {
            setBackgroundColor(wash(accent))
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        val row = horizontal()
        row.addView(badge(icon, accent))
        val words = vertical()
        words.addView(text(title, 16.5f, strong = true))
        words.addView(text(note, 12.5f, muted = true))
        row.addView(words, weighted().apply { marginStart = dp(12); marginEnd = dp(8) })
        row.addView(text(figure, 18f, strong = true).apply { setTextColor(ink(accent)) })
        head.addView(row)
        if (progress != null) head.addView(bar(progress, accent), margin(12))
        card.addView(head)

        val body = vertical().apply { setPadding(dp(16), dp(8), dp(16), dp(12)) }
        card.addView(body)
        column.addView(card, margin(12))
        return body
    }

    /** A line that opens to show more, and closes again. What is under it is made when first opened. */
    private fun folded(box: LinearLayout, label: String, accent: Int, fill: (LinearLayout) -> Unit) {
        val inside = vertical().apply { isVisible = false }
        val toggle = horizontal().apply {
            gravity = Gravity.CENTER
            minimumHeight = dp(44)
            background = rounded(wash(accent), 14)
            clipToOutline = true
            foreground = ContextCompat.getDrawable(context, selectable())
        }
        val words = text(label, 13.5f, strong = true).apply { setTextColor(ink(accent)) }
        val arrow = ImageView(this).apply {
            setImageResource(R.drawable.ic_chevron_down)
            imageTintList = ColorStateList.valueOf(ink(accent))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        toggle.addView(words)
        toggle.addView(arrow, LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginStart = dp(6) })
        toggle.setOnClickListener {
            if (inside.childCount == 0) fill(inside)
            inside.isVisible = !inside.isVisible
            words.text = if (inside.isVisible) getString(R.string.report_hide) else label
            arrow.rotation = if (inside.isVisible) 180f else 0f
        }
        box.addView(inside)
        box.addView(toggle, margin(8))
    }

    /** One thing with a tick when done, a dot when begun and an empty ring when not, and its count. */
    private fun status(
        name: String,
        detail: String,
        accent: Int,
        done: Boolean,
        started: Boolean,
        side: String? = null,
    ): View {
        val row = horizontal().apply { setPadding(0, dp(10), 0, dp(10)) }
        val mark = text(if (done) "✓" else if (started) "•" else "", 14f, strong = true).apply {
            gravity = Gravity.CENTER
            includeFontPadding = false
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                if (done) setColor(accent)
                else setStroke(dp(2), if (started) ink(accent) else colour(R.color.card_border))
            }
            setTextColor(if (done) Color.WHITE else ink(accent))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        row.addView(mark, LinearLayout.LayoutParams(dp(26), dp(26)))
        val words = vertical()
        words.addView(text(name, 14.5f, strong = done || started))
        words.addView(text(detail, 12f, muted = true), margin(1))
        row.addView(words, weighted().apply { marginStart = dp(12); marginEnd = dp(8) })
        if (side != null) row.addView(pill(side, accent, large = true))
        row.contentDescription = listOfNotNull(
            name, getString(if (done) R.string.report_completed else R.string.report_not_yet), detail, side,
        ).joinToString(", ")
        return row
    }

    private fun badge(@DrawableRes icon: Int, accent: Int) = ImageView(this).apply {
        setImageResource(icon)
        imageTintList = ColorStateList.valueOf(Color.WHITE)
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(accent)
        }
        setPadding(dp(9), dp(9), dp(9), dp(9))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
    }

    private fun pill(words: String, accent: Int, large: Boolean = false) =
        text(words, if (large) 12.5f else 11.5f, strong = true).apply {
            setTextColor(ink(accent))
            background = rounded(ColorUtils.setAlphaComponent(accent, if (night) 55 else 30), 14)
            setPadding(dp(10), dp(if (large) 5 else 3), dp(10), dp(if (large) 5 else 3))
        }

    private fun faintPill(words: String) = text(words, 12.5f, muted = true).apply {
        background = rounded(Color.TRANSPARENT, 14, border = colour(R.color.card_border))
        setPadding(dp(10), dp(5), dp(10), dp(5))
    }

    private fun chips(views: List<View>) = ChipGroup(this).apply {
        chipSpacingHorizontal = dp(6)
        chipSpacingVertical = dp(6)
        views.forEach { addView(it) }
    }

    /** One letter: solid with the times traced, or faint when not yet. */
    private fun letterTile(letter: String, times: Int, accent: Int) = vertical().apply {
        val done = times > 0
        gravity = Gravity.CENTER
        background = if (done) rounded(accent, 12) else rounded(Color.TRANSPARENT, 12, border = colour(R.color.card_border))
        addView(text(letter, 17f, strong = done, muted = !done).apply {
            if (done) setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        })
        if (done) addView(white("×$times", 10f, alpha = 215).apply { gravity = Gravity.CENTER })
        contentDescription = "$letter ×$times"
    }

    /** The overall figure, drawn in white on the coloured card. */
    private fun ring(percent: Int) = FrameLayout(this).apply {
        addView(CircularProgressIndicator(context).apply {
            max = 100
            progress = percent
            indicatorSize = dp(80)
            trackThickness = dp(8)
            trackCornerRadius = dp(4)
            setIndicatorColor(RING_GOLD)
            trackColor = 0x38FFFFFF
        }, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER))
        val words = vertical().apply { gravity = Gravity.CENTER_HORIZONTAL }
        words.addView(white("$percent%", 18f, strong = true).apply { gravity = Gravity.CENTER })
        words.addView(white(getString(R.string.report_overall_short), 10f, alpha = 210).apply { gravity = Gravity.CENTER })
        addView(words, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER))
        contentDescription = getString(R.string.report_overall, percent)
    }

    private fun bar(of: Progress, accent: Int) = LinearProgressIndicator(this).apply {
        max = 100
        progress = of.percent
        trackThickness = dp(6)
        trackCornerRadius = dp(3)
        setIndicatorColor(ink(accent))
        trackColor = ColorUtils.setAlphaComponent(accent, if (night) 70 else 40)
    }

    private fun rounded(fill: Int, radius: Int, border: Int? = null) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
        if (border != null) setStroke(dp(1), border)
    }

    private fun line() = View(this).apply {
        setBackgroundColor(ColorUtils.setAlphaComponent(colour(R.color.text_secondary), 30))
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(1)).apply { marginStart = dp(38) }
    }

    private fun selectable() = TypedValue().also { theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true) }.resourceId

    private fun partName(part: String) = when (part) {
        KidRecord.STORIES -> getString(R.string.parents_part_stories)
        KidRecord.RHYMES -> getString(R.string.parents_part_rhymes)
        KidRecord.COLOURING -> getString(R.string.parents_part_colouring)
        KidRecord.LETTERS -> getString(R.string.parents_part_letters)
        KidRecord.WORDS -> getString(R.string.parents_part_words)
        KidRecord.CHARTS -> getString(R.string.home_charts)
        KidRecord.NUMBERS -> getString(R.string.parents_part_numbers)
        KidRecord.PLAY -> getString(R.string.parents_part_play)
        KidRecord.QUIZ -> getString(R.string.parents_part_quiz)
        KidRecord.CREATE -> getString(R.string.parents_part_create)
        else -> part
    }

    /** A part of the app wears the colour of the subject it belongs to. */
    private fun partAccent(part: String) = when (part) {
        KidRecord.RHYMES -> Subject.RHYMES.accent
        KidRecord.STORIES, KidRecord.CREATE -> Subject.STORIES.accent
        KidRecord.CHARTS -> Subject.CHARTS.accent
        KidRecord.NUMBERS -> Subject.MATHS.accent
        KidRecord.LETTERS, KidRecord.COLOURING -> Subject.LETTERS.accent
        KidRecord.WORDS, KidRecord.PLAY -> Subject.WORDS.accent
        else -> Subject.QUIZ.accent
    }

    private fun minutes(seconds: Long): String {
        val m = seconds / 60
        return if (m >= 60) getString(R.string.parents_hours, m / 60, m % 60) else getString(R.string.parents_minutes, m.coerceAtLeast(if (seconds > 0) 1 else 0))
    }

    private fun vertical() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun horizontal() = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }

    private fun text(value: String, size: Float, strong: Boolean = false, muted: Boolean = false) = TextView(this).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        setTextColor(colour(if (muted) R.color.text_secondary else R.color.text_primary))
        if (strong) typeface = strongFont
    }

    private fun white(value: String, size: Float, strong: Boolean = false, alpha: Int = 255) =
        text(value, size, strong).apply { setTextColor(ColorUtils.setAlphaComponent(Color.WHITE, alpha)) }

    private fun weighted() = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)

    private fun margin(top: Int) = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(top) }

    private companion object {
        const val KEY_CLASS = "report_class"
        const val KEY_TAB = "report_tab"
        const val CLASSES = 3
        const val WIDEST_DP = 640
        const val LETTERS_ACROSS = 7
        const val ENGLISH_ALPHABET = "English"
        const val TIME_ACCENT = 0xFF44618A.toInt()
        const val RING_GOLD = 0xFFFFE27A.toInt()
        const val HERO_FROM = 0xFFC2255C.toInt()
        const val HERO_TO = 0xFF7048E8.toInt()
    }
}
