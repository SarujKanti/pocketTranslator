package com.skd.dictionary.view

import androidx.appcompat.widget.AppCompatTextView
import android.content.Context
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.skd.dictionary.R
import com.skd.dictionary.adapter.showLetter
import com.skd.dictionary.utils.Alphabet
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Tablet letter picker: the whole alphabet at once, one block per group, with the
 * letters sized so that none of them needs scrolling to.
 *
 * Given a fixed height it fits inside it; otherwise it takes at most [MAX_SCREEN_SHARE]
 * of the screen, leaving the rest to the writing board.
 */
class LetterGridView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : ViewGroup(context, attrs) {

    var onLetterClick: ((group: Int, index: Int) -> Unit)? = null

    private class Section(val heading: TextView?, val chips: List<TextView>)

    private var alphabet: Alphabet? = null
    private var sections: List<Section> = emptyList()

    private val density = resources.displayMetrics.density
    private val gap = (6 * density).roundToInt()
    private val headingHeight = (26 * density).roundToInt()
    private val largestCell = (64 * density).roundToInt()
    private val smallestCell = (28 * density).roundToInt()

    private var columns = 1
    private var cellWidth = 0
    private var cellHeight = 0

    /** Shows [newAlphabet] with one letter highlighted. */
    fun show(newAlphabet: Alphabet, group: Int, index: Int) {
        if (alphabet != newAlphabet) {
            alphabet = newAlphabet
            build(newAlphabet)
        }
        sections.forEachIndexed { g, section ->
            section.chips.forEachIndexed { i, chip -> chip.isSelected = g == group && i == index }
        }
    }

    private fun build(newAlphabet: Alphabet) {
        removeAllViews()
        val inflater = LayoutInflater.from(context)
        sections = newAlphabet.groups.mapIndexed { g, group ->
            // A single list of letters needs no heading.
            val heading = if (newAlphabet.groups.size > 1) heading(group.label) else null
            val chips = group.letters.mapIndexed { i, _ ->
                (inflater.inflate(R.layout.item_letter, this, false) as TextView).also { chip ->
                    chip.setPadding(0, 0, 0, 0)
                    chip.setOnClickListener { onLetterClick?.invoke(g, i) }
                    addView(chip)
                }
            }
            Section(heading, chips)
        }
    }

    private fun heading(label: Int) = AppCompatTextView(context).also {
        it.setText(label)
        it.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        it.setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        it.setTypeface(it.typeface, android.graphics.Typeface.BOLD)
        addView(it)
    }

    private fun columnsFor(width: Int, cell: Int) = ((width + gap) / (cell + gap)).coerceAtLeast(1)

    private fun heightFor(width: Int, cell: Int): Int {
        val perRow = columnsFor(width, cell)
        return sections.sumOf { section ->
            val rows = (section.chips.size + perRow - 1) / perRow
            (if (section.heading == null) 0 else headingHeight) + rows * (cell + gap)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val mode = MeasureSpec.getMode(heightMeasureSpec)
        var limit = MeasureSpec.getSize(heightMeasureSpec)
        if (mode != MeasureSpec.EXACTLY) {
            val share = (resources.displayMetrics.heightPixels * MAX_SCREEN_SHARE).toInt()
            limit = if (mode == MeasureSpec.UNSPECIFIED) share else min(limit, share)
        }

        // The biggest square that still lets every row fit.
        var cell = largestCell
        while (cell > smallestCell && heightFor(width, cell) > limit) cell -= 2

        columns = columnsFor(width, cell)
        cellHeight = cell
        cellWidth = (width - gap * (columns - 1)) / columns

        val locale = alphabet?.locales?.first()
        sections.forEachIndexed { g, section ->
            section.heading?.measure(exactly(width), exactly(headingHeight))
            section.chips.forEachIndexed { i, chip ->
                chip.setTextSize(TypedValue.COMPLEX_UNIT_PX, cellHeight * 0.4f)
                // After the size, which showLetter uses to place marks.
                chip.showLetter(alphabet!!.groups[g].letters[i], locale!!)
                chip.measure(exactly(cellWidth), exactly(cellHeight))
            }
        }
        setMeasuredDimension(width, resolveSize(heightFor(width, cell), heightMeasureSpec))
    }

    private fun exactly(size: Int) = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY)

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val width = right - left
        val rightToLeft = layoutDirection == View.LAYOUT_DIRECTION_RTL
        var y = 0
        for (section in sections) {
            section.heading?.let {
                it.layout(0, y, width, y + headingHeight)
                y += headingHeight
            }
            section.chips.forEachIndexed { i, chip ->
                val x = i % columns * (cellWidth + gap)
                val chipLeft = if (rightToLeft) width - x - cellWidth else x
                val chipTop = y + i / columns * (cellHeight + gap)
                chip.layout(chipLeft, chipTop, chipLeft + cellWidth, chipTop + cellHeight)
            }
            y += (section.chips.size + columns - 1) / columns * (cellHeight + gap)
        }
    }

    private companion object {
        const val MAX_SCREEN_SHARE = 0.33f
    }
}
