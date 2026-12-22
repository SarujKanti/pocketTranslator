package com.skd.dictionary.view

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Region
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.skd.dictionary.utils.DrawingSpec
import com.skd.dictionary.utils.Drawings
import com.skd.dictionary.utils.Palette
import com.skd.dictionary.utils.PartSpec
import kotlin.math.hypot
import kotlin.math.min

/**
 * A colouring picture on a sheet of white paper. With [coloured] on, every part shows its own
 * colour (the picture to copy). Otherwise the parts to colour start white, and [onPartTapped]
 * hears which one a finger touched; [fill] then floods it with a colour from where it was touched.
 */
class ColourPictureView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var coloured = true
        set(value) { field = value; invalidate() }

    /** Free colouring: every part may be coloured, white ones too, in any colour. */
    var free = false

    /** Called with the index (in [DrawingSpec.parts]) of the part to colour under a tap. */
    var onPartTapped: ((Int) -> Unit)? = null

    private var drawing: DrawingSpec? = null
    private var paths: List<Path> = emptyList()
    private var regions: List<Region> = emptyList()
    /** The colour each part shows now, when not [coloured]. */
    private val filled = mutableMapOf<Int, String>()
    private var growing: Int = -1
    private var growX = 0f
    private var growY = 0f
    private var growRadius = 0f
    private var growColour = ""
    private var flashPart = -1
    private var flashColour = ""
    private var flashAlpha = 0f
    private var hintPart = -1
    private var hintPhase = 0f
    private var hintAnim: ValueAnimator? = null
    private val box = Matrix()
    private val inverse = Matrix()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = INK
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFFFFB300.toInt()
        strokeJoin = Paint.Join.ROUND
    }
    /** The part the remote's arrows have picked, on a TV; OK colours it. */
    private var picked = -1
    private val pickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFF1E88E5.toInt()
        strokeJoin = Paint.Join.ROUND
        pathEffect = android.graphics.DashPathEffect(floatArrayOf(10f, 6f), 0f)
    }
    private val paper = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val paperEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x33000000
    }
    private val clipPath = Path()
    /** The page's inner frame, like the border printed round a colouring-book page. */
    private val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFF9E9E9E.toInt()
        pathEffect = android.graphics.DashPathEffect(floatArrayOf(14f, 9f), 0f)
    }
    /** The picture's name under it, in hollow letters to colour in, as colouring books print it. */
    private val nameFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
    }
    private val nameEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = INK
        textAlign = Paint.Align.CENTER
        strokeJoin = Paint.Join.ROUND
        typeface = nameFill.typeface
    }
    /** Where the drawing's lines actually reach in its 200 x 200 box, so it can fill the page. */
    private val reach = android.graphics.RectF()

    fun show(spec: DrawingSpec, coloured: Boolean) {
        drawing = spec
        paths = spec.parts.map { Drawings.path(it) }
        val clip = Region(-10, -10, 210, 210)
        regions = paths.map { Region().apply { setPath(it, clip) } }
        reach.setEmpty()
        val one = android.graphics.RectF()
        paths.forEach { p -> p.computeBounds(one, true); reach.union(one) }
        if (reach.isEmpty) reach.set(0f, 0f, Drawings.SIZE.toFloat(), Drawings.SIZE.toFloat())
        filled.clear()
        picked = -1
        isFocusable = !coloured
        stopHint()
        growing = -1
        flashPart = -1
        this.coloured = coloured
        contentDescription = spec.thing
        invalidate()
    }

    /** The colour a part shows now: its own colour when shown coloured or already filled in. */
    fun colourOf(index: Int): String? = filled[index]

    /** Floods part [index] with [colour], growing from the last touch. */
    fun fill(index: Int, colour: String) {
        filled[index] = colour
        growing = index
        growColour = colour
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 420
            addUpdateListener {
                growRadius = 300f * (it.animatedValue as Float)
                if (it.animatedFraction >= 1f) growing = -1
                invalidate()
            }
            start()
        }
    }

    /** Shows [colour] on part [index] for a moment, then takes it away: not that colour. */
    fun flash(index: Int, colour: String) {
        flashPart = index
        flashColour = colour
        ValueAnimator.ofFloat(0.9f, 0f).apply {
            duration = 700
            addUpdateListener {
                flashAlpha = it.animatedValue as Float
                if (it.animatedFraction >= 1f) flashPart = -1
                invalidate()
            }
            start()
        }
    }

    /** A golden line pulses round part [index], to show where to look. */
    fun hint(index: Int) {
        stopHint()
        hintPart = index
        hintAnim = ValueAnimator.ofFloat(0f, 1f, 0f).apply {
            duration = 900
            repeatCount = 4
            addUpdateListener {
                hintPhase = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    fun stopHint() {
        hintAnim?.cancel()
        hintAnim = null
        hintPart = -1
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Square: as wide as it may be, unless that is taller than it may be
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val side = when {
            MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED -> w
            MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED -> h
            else -> min(w, h)
        }
        setMeasuredDimension(
            if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) w else side,
            if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) h else side,
        )
    }

    override fun onDraw(canvas: Canvas) {
        val spec = drawing ?: return
        val side = min(width, height).toFloat()
        val left = (width - side) / 2f
        val top = (height - side) / 2f
        val radius = side * 0.08f
        canvas.drawRoundRect(left + 2, top + 2, left + side - 2, top + side - 2, radius, radius, paper)
        paperEdge.strokeWidth = side / 160f
        canvas.drawRoundRect(left + 2, top + 2, left + side - 2, top + side - 2, radius, radius, paperEdge)
        // The page to colour gets a printed frame and the picture's name, like a colouring book;
        // the small coloured picture to copy shows just the drawing
        val page = !coloured && side > 120 * resources.displayMetrics.density
        val nameRoom = if (page) side * 0.15f else 0f
        if (page) {
            val inset = side * 0.045f
            frame.strokeWidth = side / 180f
            canvas.drawRoundRect(left + inset, top + inset, left + side - inset, top + side - inset, radius * 0.7f, radius * 0.7f, frame)
            val name = spec.thing.uppercase(java.util.Locale.ROOT)
            nameFill.textSize = min(side * 0.09f, side * 0.75f / (name.length.coerceAtLeast(3) * 0.62f))
            nameEdge.textSize = nameFill.textSize
            nameEdge.strokeWidth = side / 150f
            val y = top + side - inset - nameRoom * 0.32f
            canvas.drawText(name, left + side / 2, y, nameFill)
            canvas.drawText(name, left + side / 2, y, nameEdge)
        }
        // The drawing fills the page: scaled up to where its lines reach, centred in the room
        val pad = side * (if (page) 0.09f else 0.06f)
        val roomW = side - 2 * pad
        val roomH = side - 2 * pad - nameRoom
        val scale = min(roomW / reach.width(), roomH / reach.height())
        box.reset()
        box.setTranslate(-reach.centerX(), -reach.centerY())
        box.postScale(scale, scale)
        box.postTranslate(left + side / 2, top + pad + roomH / 2)
        box.invert(inverse)
        canvas.save()
        canvas.concat(box)
        // Bold outlines a small hand can follow, the same thickness on any screen
        outline.strokeWidth = (side / 75f) / scale
        for ((i, part) in spec.parts.withIndex()) {
            val path = paths[i]
            when (part.kind) {
                PartSpec.INK -> {
                    fillPaint.color = INK
                    canvas.drawPath(path, fillPaint)
                }
                PartSpec.LINE -> canvas.drawPath(path, outline)
                else -> {
                    val paintable = paintable(part)
                    val shown = when {
                        !paintable || coloured -> part.colour
                        growing == i -> null
                        else -> filled[i]
                    }
                    fillPaint.color = shown?.let { Palette.of(it) } ?: Color.WHITE
                    canvas.drawPath(path, fillPaint)
                    if (growing == i) {
                        canvas.save()
                        canvas.clipPath(path)
                        clipPath.reset()
                        clipPath.addCircle(growX, growY, growRadius, Path.Direction.CW)
                        fillPaint.color = Palette.of(growColour)
                        canvas.drawPath(clipPath, fillPaint)
                        canvas.restore()
                    }
                    if (flashPart == i) {
                        fillPaint.color = Palette.of(flashColour)
                        fillPaint.alpha = (255 * flashAlpha).toInt()
                        canvas.drawPath(path, fillPaint)
                        fillPaint.alpha = 255
                    }
                    canvas.drawPath(path, outline)
                }
            }
        }
        if (picked >= 0 && isFocused && !coloured) {
            pickPaint.strokeWidth = (side / 50f) / scale
            canvas.drawPath(paths[picked], pickPaint)
        }
        if (hintPart >= 0) {
            hintPaint.strokeWidth = ((side / 60f) / scale) * (1f + hintPhase)
            hintPaint.alpha = (120 + 135 * hintPhase).toInt()
            canvas.drawPath(paths[hintPart], hintPaint)
        }
        canvas.restore()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (coloured || onPartTapped == null) return false
        if (event.action == MotionEvent.ACTION_DOWN) return true
        if (event.action != MotionEvent.ACTION_UP) return true
        val spec = drawing ?: return true
        val point = floatArrayOf(event.x, event.y)
        inverse.mapPoints(point)
        val x = point[0].toInt()
        val y = point[1].toInt()
        // The topmost part to colour under the finger; eyes and other small parts let it through
        val hit = spec.parts.indices.reversed().firstOrNull { i ->
            paintable(spec.parts[i]) && regions[i].contains(x, y)
        } ?: nearest(spec, point[0], point[1])
        if (hit != null) {
            growX = point[0]
            growY = point[1]
            performClick()
            onPartTapped?.invoke(hit)
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    // ---- the TV remote: left and right pick a part, OK colours it --------------------------------

    private fun parts() = drawing?.parts?.indices?.filter { paintable(drawing!!.parts[it]) }.orEmpty()

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        if (gainFocus && picked < 0) picked = parts().firstOrNull { filled[it] == null } ?: parts().firstOrNull() ?: -1
        invalidate()
    }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if (coloured || onPartTapped == null) return super.onKeyDown(keyCode, event)
        val list = parts()
        if (list.isEmpty()) return super.onKeyDown(keyCode, event)
        val at = list.indexOf(picked).coerceAtLeast(0)
        when (keyCode) {
            android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> picked = list[(at + 1) % list.size]
            android.view.KeyEvent.KEYCODE_DPAD_LEFT -> picked = list[(at - 1 + list.size) % list.size]
            android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER -> {
                if (picked < 0) picked = list.first()
                val b = regions[picked].bounds
                growX = b.exactCenterX()
                growY = b.exactCenterY()
                onPartTapped?.invoke(picked)
            }
            else -> return super.onKeyDown(keyCode, event)
        }
        invalidate()
        return true
    }

    /** Small fingers miss thin parts: the part to colour whose edge is closest, within reach. */
    private fun nearest(spec: DrawingSpec, x: Float, y: Float): Int? {
        var best: Int? = null
        var bestDistance = REACH
        for (i in spec.parts.indices) {
            if (!paintable(spec.parts[i])) continue
            val bounds = regions[i].bounds
            val dx = maxOf(bounds.left - x, 0f, x - bounds.right)
            val dy = maxOf(bounds.top - y, 0f, y - bounds.bottom)
            val d = hypot(dx, dy)
            if (d < bestDistance) {
                // Close to the box: check the part itself around the touch
                for (r in 2..REACH.toInt() step 2) {
                    if (ring(i, x, y, r)) {
                        if (r < bestDistance) {
                            bestDistance = r.toFloat()
                            best = i
                        }
                        break
                    }
                }
            }
        }
        return best
    }

    private fun ring(i: Int, x: Float, y: Float, r: Int): Boolean {
        for (k in 0 until 12) {
            val a = Math.PI * 2 * k / 12
            if (regions[i].contains((x + r * Math.cos(a)).toInt(), (y + r * Math.sin(a)).toInt())) return true
        }
        return false
    }

    /** A part the child colours: white parts only in free colouring. */
    fun paintable(part: PartSpec) = part.kind == PartSpec.PAINT && (free || part.colour != "white")

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        hintAnim?.cancel()
    }

    companion object {
        private const val INK = 0xFF141414.toInt()
        /** How far, in picture units, a tap may land from a part and still colour it. */
        private const val REACH = 12f
    }
}
