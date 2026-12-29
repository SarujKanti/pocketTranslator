package com.skd.dictionary.activity

import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.skd.dictionary.R
import com.skd.dictionary.utils.AppSettings
import com.skd.dictionary.utils.Curriculum
import com.skd.dictionary.utils.KidRecord
import com.skd.dictionary.utils.ReadingCatalogue

/**
 * The parents' report: what the child did in the app (time in each part, stories and rhymes,
 * scores with the best ones, letters traced). Opened from Settings after a grown-up's sum, and
 * kept on this phone only.
 */
class ParentsReportActivity : AppCompatActivity() {

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.skd.dictionary.utils.KidScale.wrap(newBase))
    }

    private val d get() = resources.displayMetrics.density
    private fun dp(v: Float) = (v * d).toInt()
    private lateinit var column: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this).apply {
            setBackgroundResource(R.drawable.bg_app)
            isFillViewport = true
        }
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18f), dp(12f), dp(18f), dp(24f))
        }
        scroll.addView(column)
        setContentView(scroll)
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        build()
    }

    private fun build() {
        column.removeAllViews()
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(android.widget.ImageButton(this).apply {
            setImageResource(R.drawable.ic_arrow_back)
            setBackgroundResource(android.R.color.transparent)
            imageTintList = ContextCompat.getColorStateList(context, R.color.text_primary)
            contentDescription = getString(R.string.back)
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(dp(48f), dp(48f)))
        top.addView(text(getString(R.string.parents_title), 22f, bold = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        column.addView(top)
        column.addView(text(getString(R.string.parents_private), 13f, muted = true), margin(4f))

        val time = KidRecord.time(this)
        val total = time.sumOf { it.second }
        card(getString(R.string.parents_time), getString(R.string.parents_time_total, minutes(total))) { box ->
            if (time.isEmpty()) box.addView(text(getString(R.string.parents_nothing_yet), 14f, muted = true))
            time.forEach { (part, seconds) -> box.addView(row(partName(part), minutes(seconds), seconds.toFloat() / total.coerceAtLeast(1))) }
        }

        val settings = AppSettings(this)
        card(getString(R.string.parents_part_lessons), getString(R.string.parents_school_note)) { box ->
            Curriculum.courses.forEachIndexed { index, course ->
                val done = settings.doneLessons(course.level)
                val finished = course.lessons.filter { it.id in done }
                val count = getString(R.string.parents_school_count, finished.size, course.lessons.size)
                box.addView(row(ReadingCatalogue.groups[index].name, count, finished.size.toFloat() / course.lessons.size))
                if (finished.isNotEmpty()) box.addView(text(finished.joinToString("   ") { it.title }, 13f, muted = true))
            }
        }

        val stories = KidRecord.openedList(this, "story")
        card(getString(R.string.parents_stories), getString(R.string.parents_count, stories.size)) { box ->
            if (stories.isEmpty()) box.addView(text(getString(R.string.parents_nothing_yet), 14f, muted = true))
            stories.forEach { (title, times) -> box.addView(row(title, getString(R.string.parents_times, times))) }
        }
        val rhymes = KidRecord.openedList(this, "poem")
        card(getString(R.string.parents_rhymes), getString(R.string.parents_count, rhymes.size)) { box ->
            if (rhymes.isEmpty()) box.addView(text(getString(R.string.parents_nothing_yet), 14f, muted = true))
            rhymes.forEach { (title, times) -> box.addView(row(title, getString(R.string.parents_times, times))) }
        }

        val scores = KidRecord.scores(this)
        card(getString(R.string.parents_scores), getString(R.string.parents_scores_note)) { box ->
            if (scores.isEmpty()) box.addView(text(getString(R.string.parents_nothing_yet), 14f, muted = true))
            scores.forEach { s ->
                box.addView(row(s.label, getString(R.string.parents_score_line, s.best, s.outOf, s.last, s.plays)))
            }
        }

        val letters = KidRecord.letters(this)
        card(getString(R.string.parents_letters), getString(R.string.parents_letters_total, letters.sumOf { it.third })) { box ->
            if (letters.isEmpty()) box.addView(text(getString(R.string.parents_nothing_yet), 14f, muted = true))
            letters.groupBy { it.first }.forEach { (alphabet, list) ->
                box.addView(text(alphabet, 13f, bold = true), margin(6f))
                box.addView(text(list.joinToString("   ") { "${it.second} ×${it.third}" }, 15f))
            }
        }

        column.addView(TextView(this).apply {
            text = getString(R.string.parents_clear)
            setTextColor(ContextCompat.getColor(context, R.color.danger))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            setPadding(dp(12f), dp(14f), dp(12f), dp(14f))
            setOnClickListener {
                AlertDialog.Builder(this@ParentsReportActivity)
                    .setMessage(R.string.parents_clear_ask)
                    .setPositiveButton(R.string.parents_clear_yes) { _, _ -> KidRecord.clear(this@ParentsReportActivity); build() }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }, margin(12f))
    }

    private fun partName(part: String) = when (part) {
        KidRecord.STORIES -> getString(R.string.parents_part_stories)
        KidRecord.RHYMES -> getString(R.string.parents_part_rhymes)
        KidRecord.COLOURING -> getString(R.string.parents_part_colouring)
        KidRecord.LETTERS -> getString(R.string.parents_part_letters)
        KidRecord.WORDS -> getString(R.string.parents_part_words)
        KidRecord.LESSONS -> getString(R.string.parents_part_lessons)
        KidRecord.NUMBERS -> getString(R.string.parents_part_numbers)
        KidRecord.PLAY -> getString(R.string.parents_part_play)
        KidRecord.QUIZ -> getString(R.string.parents_part_quiz)
        KidRecord.CREATE -> getString(R.string.parents_part_create)
        else -> part
    }

    private fun minutes(seconds: Long): String {
        val m = seconds / 60
        return if (m >= 60) getString(R.string.parents_hours, m / 60, m % 60) else getString(R.string.parents_minutes, m.coerceAtLeast(if (seconds > 0) 1 else 0))
    }

    private fun card(title: String, note: String, fill: (LinearLayout) -> Unit) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_settings_card)
            setPadding(dp(16f), dp(14f), dp(16f), dp(14f))
        }
        box.addView(text(title, 17f, bold = true))
        box.addView(text(note, 13f, muted = true), margin(2f))
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fill(list)
        box.addView(list, margin(8f))
        column.addView(box, margin(14f))
    }

    private fun row(label: String, value: String, share: Float = -1f): View {
        val line = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6f), 0, dp(6f))
        }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(text(label, 15f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(text(value, 14f, bold = true))
        line.addView(top)
        if (share >= 0f) {
            val bar = LinearLayout(this).apply {
                setBackgroundResource(R.drawable.bg_page_dash)
                background.mutate().setTint(ContextCompat.getColor(context, R.color.page_dash_off))
            }
            bar.addView(View(this).apply {
                setBackgroundResource(R.drawable.bg_page_dash)
                background.mutate().setTint(ContextCompat.getColor(context, R.color.play_sun))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, share.coerceIn(0.02f, 1f)))
            bar.addView(View(this), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, (1f - share).coerceIn(0f, 0.98f)))
            line.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6f)).apply { topMargin = dp(4f) })
        }
        return line
    }

    private fun text(value: String, size: Float, bold: Boolean = false, muted: Boolean = false) = TextView(this).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        setTextColor(ContextCompat.getColor(context, if (muted) R.color.text_secondary else R.color.text_primary))
        if (bold) typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private fun margin(top: Float) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        topMargin = dp(top)
    }
}
