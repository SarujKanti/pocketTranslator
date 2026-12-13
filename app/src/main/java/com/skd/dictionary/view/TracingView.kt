package com.skd.dictionary.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import com.skd.dictionary.R
import com.skd.dictionary.utils.Alphabet
import com.skd.dictionary.utils.AppSettings
import kotlin.math.max
import kotlin.math.min

/**
 * Handwriting practice board: ruled guide lines, an optional faded "shadow"
 * of [letter], and whatever the user draws on top with a finger or stylus.
 * Any script can be practised; [alphabet] sets the size and guide lines it needs.
 *
 * Ink only appears inside the writing box, which reaches 20dp beyond the letter.
 * A pencil cursor shows where the line is being drawn; at rest, a small pencil
 * waits in the corner.
 */
class TracingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    /** The script being practised. All its letters share one size and one set of guides. */
    var alphabet: Alphabet? = null
        set(value) {
            if (field != value) {
                field = value
                value?.let { shadowPaint.textLocale = it.locales.first() }
                layoutBoard()
                clear()
            }
        }

    /** The letter shown as a shadow. Changing it wipes the board. */
    var letter: String = ""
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

    /** How thick the pencil draws, as a level from the settings. */
    var thickness: Int = AppSettings.DEFAULT_PENCIL
        set(value) {
            field = value
            sizePen()
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val areaMargin = resources.getDimension(R.dimen.writing_area_margin)
    private val pencilLength = resources.getDimension(R.dimen.pencil_length)

    private val strokes = Path()
    private var activePointerId = MotionEvent.INVALID_POINTER_ID

    /** Where the pencil tip is while touching or hovering; otherwise the pencil is parked. */
    private var cursorX = 0f
    private var cursorY = 0f
    private var isCursorActive = false

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.letter_shadow)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    private val penPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.primary_dark)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.guide_line)
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }

    private val dashedGuidePaint = Paint(guidePaint).apply {
        pathEffect = DashPathEffect(floatArrayOf(6f * density, 6f * density), 0f)
    }

    private val areaPaint = Paint(dashedGuidePaint).apply {
        color = ContextCompat.getColor(context, R.color.primary)
        alpha = 70
    }

    private val pencilFill = Paint(Paint.ANTI_ALIAS_FLAG)

    private val pencilOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.pencil_outline)
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 1.2f * density
    }

    private val restingPencil =
        AppCompatResources.getDrawable(context, R.drawable.ic_pencil)!!.mutate().apply {
            setTint(ContextCompat.getColor(context, R.color.primary))
        }

    private val pencilPart = Path()
    private val guidePath = Path()
    private val dashedGuidePath = Path()
    private val writingArea = RectF()
    /** Outline of the current letter; drawing and measuring it keeps the box exact. */
    private val letterPath = Path()
    private val letterMatrix = Matrix()
    private var baseline = 0f
    /** The size and baseline shared by the letters of scripts that are not fitted one by one. */
    private var sharedTextSize = 0f
    private var sharedBaseline = 0f

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // Strokes are stored in pixels, so they no longer line up after a resize.
        strokes.reset()
        layoutBoard()
    }

    /** Picks the letter size for the current alphabet and places the guide lines. */
    private fun layoutBoard() {
        val script = alphabet ?: return
        if (width == 0 || height == 0) return

        // Measure every letter once at a reference size, then scale to fit the board.
        shadowPaint.textSize = REFERENCE_SIZE
        val bounds = script.groups.flatMap { it.letters }.map { inkBounds(it.glyph) }
        val ascent = bounds.maxOf { -it.top }
        val descent = bounds.maxOf { it.bottom }
        // A few very wide letters must not make all the others small; they are shrunk alone.
        val widths = bounds.map { it.width() }.sorted()
        val usualWidth = widths[(widths.size - 1) * 9 / 10]

        // As large as fits with the writing-box margin around the letters.
        val scale = min(
            (height - 2.4f * areaMargin) / (ascent + descent),
            (width - 2.4f * areaMargin) / usualWidth
        )
        sharedTextSize = REFERENCE_SIZE * scale
        sharedBaseline = (height + (ascent - descent) * scale) / 2f
        sizePen()

        updateWritingArea()
    }

    /** The line is in proportion to the letters, then made finer or bolder as chosen. */
    private fun sizePen() {
        penPaint.strokeWidth =
            max(sharedTextSize * 0.045f, 6f * density) * AppSettings.pencilScale(thickness)
    }

    /** Draws the guide lines to match the current letter size and baseline. */
    private fun placeGuides(script: Alphabet) {
        // Guide heights are measured at the final size.
        val side = width * 0.05f
        guidePath.reset()
        val top = baseline + inkBounds(script.topSample).top
        for (y in floatArrayOf(top, baseline)) {
            guidePath.moveTo(side, y)
            guidePath.lineTo(width - side, y)
        }
        dashedGuidePath.reset()
        script.midSample?.let {
            val middle = baseline + inkBounds(it).top
            dashedGuidePath.moveTo(side, middle)
            dashedGuidePath.lineTo(width - side, middle)
        }
    }

    /** Chooses the size and baseline for the current letter. */
    private fun sizeLetter(script: Alphabet) {
        shadowPaint.textSize = REFERENCE_SIZE
        val ink = inkBounds(letter)
        if (!script.fitEachLetter || ink.isEmpty) {
            shadowPaint.textSize = sharedTextSize
            baseline = sharedBaseline
            return
        }
        val scale = min(
            (height - 2.2f * areaMargin) / ink.height(),
            (width - 2.2f * areaMargin) / ink.width()
        )
        shadowPaint.textSize = REFERENCE_SIZE * scale
        baseline = (height - (ink.top + ink.bottom) * scale) / 2f
    }

    private fun inkBounds(text: String): Rect =
        Rect().also { shadowPaint.getTextBounds(text, 0, text.length, it) }

    /** Centres the current letter and fits the writing box around its ink. */
    private fun updateWritingArea() {
        val script = alphabet ?: return
        if (width == 0 || height == 0) return
        sizeLetter(script)
        placeGuides(script)
        shadowPaint.getTextPath(letter, 0, letter.length, 0f, 0f, letterPath)
        letterPath.computeBounds(writingArea, true)
        val widest = width - (if (script.fitEachLetter) 2.2f else 2.4f) * areaMargin
        if (writingArea.width() > widest) {
            val shrink = widest / writingArea.width()
            letterMatrix.setScale(shrink, shrink)
            letterPath.transform(letterMatrix)
            letterPath.computeBounds(writingArea, true)
        }
        letterPath.offset(width / 2f - writingArea.centerX(), baseline)
        letterPath.computeBounds(writingArea, true)
        writingArea.inset(-areaMargin, -areaMargin)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawPath(guidePath, guidePaint)
        canvas.drawPath(dashedGuidePath, dashedGuidePaint)
        if (showShadow) {
            canvas.drawPath(letterPath, shadowPaint)
        }
        canvas.drawRoundRect(writingArea, 12f * density, 12f * density, areaPaint)

        // Clipping keeps ink inside the box even when the finger wanders out of it.
        canvas.save()
        canvas.clipRect(writingArea)
        canvas.drawPath(strokes, penPaint)
        canvas.restore()

        drawPencil(canvas)
    }

    private fun drawPencil(canvas: Canvas) {
        if (!isCursorActive) {
            val size = (28 * density).toInt()
            val right = width - (14 * density).toInt()
            val bottom = height - (14 * density).toInt()
            restingPencil.setBounds(right - size, bottom - size, right, bottom)
            restingPencil.draw(canvas)
            return
        }
        // A faded pencil means "outside the box, nothing is being written".
        val outside = !writingArea.contains(cursorX, cursorY)

        val length = pencilLength
        val half = length * 0.09f
        val cone = length * 0.24f

        canvas.save()
        canvas.translate(cursorX, cursorY)
        canvas.rotate(-45f) // The pencil leans up and to the right of its tip.
        if (outside) {
            canvas.saveLayerAlpha(-half, -length, length + half, length, 90)
        }

        // Sharpened wood, with the lead in the same colour as the ink.
        drawPencilShape(canvas, R.color.pencil_wood, 0f, 0f, cone, -half, cone, half)
        drawPencilShape(
            canvas, R.color.primary_dark,
            0f, 0f, cone * 0.4f, -half * 0.4f, cone * 0.4f, half * 0.4f
        )
        // Body, metal band and eraser.
        drawPencilBlock(canvas, R.color.pencil_body, cone, length * 0.78f, half)
        drawPencilBlock(canvas, R.color.pencil_band, length * 0.78f, length * 0.87f, half)
        drawPencilBlock(canvas, R.color.pencil_eraser, length * 0.87f, length, half)

        if (outside) canvas.restore()
        canvas.restore()
    }

    private fun drawPencilBlock(canvas: Canvas, colorRes: Int, from: Float, to: Float, half: Float) {
        drawPencilShape(canvas, colorRes, from, -half, to, -half, to, half, from, half)
    }

    /** Fills and outlines a polygon given as x, y pairs. */
    private fun drawPencilShape(canvas: Canvas, colorRes: Int, vararg points: Float) {
        pencilPart.reset()
        pencilPart.moveTo(points[0], points[1])
        for (i in 2 until points.size step 2) {
            pencilPart.lineTo(points[i], points[i + 1])
        }
        pencilPart.close()
        pencilFill.color = ContextCompat.getColor(context, colorRes)
        canvas.drawPath(pencilPart, pencilFill)
        canvas.drawPath(pencilPart, pencilOutline)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                activePointerId = MotionEvent.INVALID_POINTER_ID
                startStroke(event, 0)
            }

            // A palm resting outside the box must not stop a finger or pen from writing.
            MotionEvent.ACTION_POINTER_DOWN -> startStroke(event, event.actionIndex)

            MotionEvent.ACTION_MOVE -> {
                // Follow only the writing pointer so a second touch can't drag the line away.
                val index = event.findPointerIndex(activePointerId)
                if (index < 0) return true
                for (i in 0 until event.historySize) {
                    strokes.lineTo(event.getHistoricalX(index, i), event.getHistoricalY(index, i))
                }
                strokes.lineTo(event.getX(index), event.getY(index))
                moveCursor(event.getX(index), event.getY(index))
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

    /** Lets the pencil follow a hovering stylus or mouse before it touches down. */
    override fun onHoverEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE ->
                moveCursor(event.x, event.y)
            MotionEvent.ACTION_HOVER_EXIT -> isCursorActive = false
        }
        invalidate()
        return true
    }

    /** Starts writing with this pointer, but only if no other is writing and it is in the box. */
    private fun startStroke(event: MotionEvent, index: Int) {
        if (activePointerId != MotionEvent.INVALID_POINTER_ID) return
        val x = event.getX(index)
        val y = event.getY(index)
        if (!writingArea.contains(x, y)) return

        activePointerId = event.getPointerId(index)
        strokes.moveTo(x, y)
        // A zero-length stroke draws nothing; nudge it so a tap leaves a dot (i, j).
        strokes.lineTo(x + 0.1f, y)
        moveCursor(x, y)
    }

    /** The lift-off event can be further along than the last move, so draw up to it. */
    private fun finishStroke(event: MotionEvent, index: Int) {
        strokes.lineTo(event.getX(index), event.getY(index))
        releasePointer()
    }

    private fun releasePointer() {
        activePointerId = MotionEvent.INVALID_POINTER_ID
        isCursorActive = false
    }

    private fun moveCursor(x: Float, y: Float) {
        cursorX = x
        cursorY = y
        isCursorActive = true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    fun clear() {
        strokes.reset()
        invalidate()
    }

    private companion object {
        const val REFERENCE_SIZE = 100f
    }
}
