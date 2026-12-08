package com.skd.dictionary.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.skd.dictionary.R
import kotlin.math.min

/**
 * Handwriting practice board: ruled guide lines, an optional faded "shadow"
 * of [letter], and whatever the user draws on top with a finger or stylus.
 *
 */
class TracingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    /** The letter shown as a shadow. Changing it wipes the board. */
    var letter: Char = 'A'
        set(value) {
            if (field != value) {
                field = value
                updateWritingArea()
                clear()
            }
        }

    /** When false the user writes from memory. Strokes are kept, so they can be compared. */
    var showShadow: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val topInset = resources.getDimension(R.dimen.board_top_inset)

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.letter_shadow)
        typeface = Typeface.SANS_SERIF
    }

    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.card_border)
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }

    private val dashedGuidePaint = Paint(guidePaint).apply {
        pathEffect = DashPathEffect(floatArrayOf(6f * density, 6f * density), 0f)
    }

    private val guidePath = Path()
    private val dashedGuidePath = Path()
    private val letterBounds = RectF()
    /** Outline of the current letter; drawing and measuring it keeps the box exact. */
    private val letterPath = Path()
    private var baseline = 0f

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w == 0 || h == 0) return

        // Measure the font once at a reference size, then scale it to fit the board.
        val reference = 100f
        shadowPaint.textSize = reference
        val capHeight = inkBounds("H").height()
        val xHeight = inkBounds("x").height()
        val ascender = -inkBounds("Hbdfhklij").top
        val descender = inkBounds("gjpqy").bottom
        val widest = shadowPaint.measureText("W")

        // The tallest and widest letters must fit on the board.
        val usableHeight = h - topInset
        val scale = min(
            usableHeight * 0.8f / (ascender + descender),
            w * 0.88f / widest
        )
        shadowPaint.textSize = reference * scale

        baseline = topInset + (usableHeight + (ascender - descender) * scale) / 2f

        val side = w * 0.05f
        guidePath.reset()
        for (y in floatArrayOf(baseline - capHeight * scale, baseline)) {
            guidePath.moveTo(side, y)
            guidePath.lineTo(w - side, y)
        }
        dashedGuidePath.reset()
        dashedGuidePath.moveTo(side, baseline - xHeight * scale)
        dashedGuidePath.lineTo(w - side, baseline - xHeight * scale)

        updateWritingArea()
    }

    private fun inkBounds(text: String): Rect =
        Rect().also { shadowPaint.getTextBounds(text, 0, text.length, it) }

    /** Centres the current letter from the bounds of its ink. */
    private fun updateWritingArea() {
        if (width == 0 || height == 0) return
        shadowPaint.getTextPath(letter.toString(), 0, 1, 0f, 0f, letterPath)
        letterPath.computeBounds(letterBounds, true)
        letterPath.offset(width / 2f - letterBounds.centerX(), baseline)
        letterPath.computeBounds(letterBounds, true)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawPath(guidePath, guidePaint)
        canvas.drawPath(dashedGuidePath, dashedGuidePaint)
        if (showShadow) {
            canvas.drawPath(letterPath, shadowPaint)
        }

    }

    fun clear() {
        invalidate()
    }
}
