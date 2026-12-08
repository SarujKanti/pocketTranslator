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
import android.view.MotionEvent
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

    private val strokes = Path()
    private var activePointerId = MotionEvent.INVALID_POINTER_ID

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.letter_shadow)
        typeface = Typeface.SANS_SERIF
    }

    private val penPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.primary_dark)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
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

        // Strokes are stored in pixels, so they no longer line up after a resize.
        strokes.reset()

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
        penPaint.strokeWidth = shadowPaint.textSize * 0.055f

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

        canvas.drawPath(strokes, penPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                activePointerId = MotionEvent.INVALID_POINTER_ID
                startStroke(event, 0)
            }

            // Another finger can start writing once the first has lifted.
            MotionEvent.ACTION_POINTER_DOWN -> startStroke(event, event.actionIndex)

            MotionEvent.ACTION_MOVE -> {
                // Follow only the writing pointer so a second touch can't drag the line away.
                val index = event.findPointerIndex(activePointerId)
                if (index < 0) return true
                for (i in 0 until event.historySize) {
                    strokes.lineTo(event.getHistoricalX(index, i), event.getHistoricalY(index, i))
                }
                strokes.lineTo(event.getX(index), event.getY(index))
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(event.actionIndex) == activePointerId) {
                    finishStroke(event, event.actionIndex)
                }
            }

            MotionEvent.ACTION_UP -> {
                if (event.getPointerId(event.actionIndex) == activePointerId) {
                    finishStroke(event, event.actionIndex)
                }
                performClick()
            }

            MotionEvent.ACTION_CANCEL -> releasePointer()
        }
        invalidate()
        return true
    }

    /** Starts writing with this pointer, but only if no other is writing. */
    private fun startStroke(event: MotionEvent, index: Int) {
        if (activePointerId != MotionEvent.INVALID_POINTER_ID) return
        val x = event.getX(index)
        val y = event.getY(index)

        activePointerId = event.getPointerId(index)
        strokes.moveTo(x, y)
        // A zero-length stroke draws nothing; nudge it so a tap leaves a dot (i, j).
        strokes.lineTo(x + 0.1f, y)
    }

    /** The lift-off event can be further along than the last move, so draw up to it. */
    private fun finishStroke(event: MotionEvent, index: Int) {
        strokes.lineTo(event.getX(index), event.getY(index))
        releasePointer()
    }

    private fun releasePointer() {
        activePointerId = MotionEvent.INVALID_POINTER_ID
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    fun clear() {
        strokes.reset()
        invalidate()
    }
}
