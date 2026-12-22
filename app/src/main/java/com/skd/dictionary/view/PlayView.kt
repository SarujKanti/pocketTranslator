package com.skd.dictionary.view

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.skd.dictionary.R
import com.skd.dictionary.utils.Alphabet
import com.skd.dictionary.utils.CoverageMask
import com.skd.dictionary.utils.LetterStrokes
import com.skd.dictionary.utils.Pt
import com.skd.dictionary.utils.Stroke
import com.skd.dictionary.utils.SkeletonStrokes
import com.skd.dictionary.utils.StrokeTracker
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The Play board. A toy shows how a letter is drawn, then the child drives it over the letter.
 *
 * Letters are traced line by line: the toy waits beside the letter, the child brings it to the
 * glowing start and drives it along the dotted line to the star, then on to the next line.
 * English letters have their lines written out; for every other script the lines are found from
 * the shape of the letter itself ([SkeletonStrokes]). Should that find nothing, the child colours
 * the shape in instead; the colour only ever lands on the letter, and the letter is done once
 * enough of it is coloured.
 */
class PlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    /** The script being practised. */
    var alphabet: Alphabet? = null
        set(value) {
            if (field != value) {
                field = value
                value?.let { glyphPaint.textLocale = it.locales.first() }
                rebuild()
            }
        }

    /** The letter to trace. Changing it starts again. */
    var letter: String = ""
        set(value) {
            if (field != value) {
                field = value
                rebuild()
            }
        }

    var toy: Toy = Toy.Car
        set(value) {
            field = value
            invalidate()
        }

    /** Called a moment after the letter is finished. */
    var onComplete: (() -> Unit)? = null

    private val density = resources.displayMetrics.density

    private fun color(id: Int) = ContextCompat.getColor(context, id)

    private val bodyColor = color(R.color.play_body)
    private val dotsColor = color(R.color.play_dots)
    private val goColor = color(R.color.play_go)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textSize = REFERENCE_SIZE
    }

    // ---- what is on the board ----

    /** Strokes in view pixels, or null for a letter that is coloured in. */
    /** The letter's own shape, drawn behind the lines of a script that is not English. */
    private var ghost: Path? = null
    private var trailWidth = TRAIL_WIDTH
    private var lines: List<Stroke>? = null
    private var tracker: StrokeTracker? = null
    /** Board units to pixels, and where the 360 x 440 board sits in the view. */
    private var unit = 1f
    private var originX = 0f
    private var originY = 0f

    private val letterPath = Path()
    private var mask: CoverageMask? = null
    private val ink = Path()
    private var brush = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var hasLast = false
    private var pen = false
    private var share = 0f

    private var park = Pt(0f, 0f)
    private var tipX = 0f
    private var tipY = 0f
    private var angle = 0f

    // ---- demo, touch and finishing ----

    private var flat: List<Pair<Int, Pt>> = emptyList()
    private var demoAt = -1
    private var held = false
    private var finished = false
    private var generation = 0

    private val demoTick = object : Runnable {
        override fun run() {
            demoAt++
            if (demoAt >= flat.size + DEMO_PAUSE) {
                stopDemo()
                return
            }
            val k = min(demoAt, flat.lastIndex)
            val (_, p) = flat[k]
            val (_, q) = flat[max(0, k - 1)]
            tipX = p.x
            tipY = p.y
            if (p != q) angle = Math.toDegrees(atan2((p.y - q.y).toDouble(), (p.x - q.x).toDouble())).toFloat()
            invalidate()
            postDelayed(this, DEMO_MS)
        }
    }

    private val isDemoing get() = demoAt >= 0

    private val beginDemo = Runnable { if (lines != null && !finished) startDemo() }

    /** Starts the letter again and shows how it is drawn. */
    fun restart() = rebuild()

    private fun stopDemo() {
        removeCallbacks(demoTick)
        demoAt = -1
        tipX = park.x
        tipY = park.y
        angle = 0f
        tracker?.reset(park)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuild()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(driveTick)
        removeCallbacks(demoTick)
        removeCallbacks(beginDemo)
        super.onDetachedFromWindow()
    }

    private fun rebuild() {
        removeCallbacks(driveTick)
        driveAt = -1
        removeCallbacks(demoTick)
        removeCallbacks(beginDemo)
        generation++
        demoAt = -1
        held = false
        finished = false
        ink.reset()
        pen = false
        hasLast = false
        share = 0f
        angle = 0f
        lines = null
        ghost = null
        trailWidth = TRAIL_WIDTH
        tracker = null
        mask = null
        flat = emptyList()
        if (width == 0 || height == 0 || letter.isEmpty()) {
            invalidate()
            return
        }
        val strokes = LetterStrokes.of(letter)
        when {
            strokes != null -> buildStrokes(strokes, null)
            // Numbers (1 to 10 in 123) are written the way pre-schools teach them, not found from the font
            letter.all { it in '0'..'9' } -> buildDigits()
            !buildTraced() -> buildShape()
        }
        tipX = park.x
        tipY = park.y
        invalidate()
    }

    // ---- line by line ----

    /** [shape] is the letter's outline in board units, for scripts whose lines were found from it. */
    private fun buildStrokes(
        strokes: List<Stroke>,
        shape: Path?,
        boardWidth: Float = LetterStrokes.WIDTH,
        boardHeight: Float = LetterStrokes.HEIGHT
    ) {
        val side = SIDE_DP * density
        unit = min((width - 2 * side) / boardWidth, (height - 2 * side) / boardHeight)
        originX = (width - boardWidth * unit) / 2f
        originY = (height - boardHeight * unit) / 2f
        val drawn = strokes.map { line -> line.map { Pt(originX + it.x * unit, originY + it.y * unit) } }
        ghost = shape?.let { outline ->
            Path(outline).apply { transform(Matrix().apply { setScale(unit, unit); postTranslate(originX, originY) }) }
        }
        lines = drawn
        flat = drawn.flatMapIndexed { n, line -> line.map { n to it } }
        park = parkingSpot(drawn.flatten(), drawn[0][0])
        tracker = StrokeTracker(drawn, near = NEAR * unit, grab = GRAB * unit, park = park)
        // A short wait so the child sees the board first, then the demo.
        demoAt = -1
        postDelayed(beginDemo, DEMO_DELAY)
    }

    /**
     * The number's lines from [com.skd.dictionary.utils.DigitStrokes], side by side for 10, scaled
     * to the size of a capital letter on the letters' board, so the track, its dots and the start
     * mark are the same size as for ABC and the number reads like a printed one.
     */
    private fun buildDigits() {
        val digit = com.skd.dictionary.utils.DigitStrokes
        val scale = (LetterStrokes.HEIGHT * 0.72f) / digit.HEIGHT
        val w = digit.WIDTH * scale
        val boardWidth = maxOf(LetterStrokes.WIDTH, w * letter.length + 80f)
        val left = (boardWidth - w * letter.length) / 2f
        val top = (LetterStrokes.HEIGHT - digit.HEIGHT * scale) / 2f
        val strokes = letter.flatMapIndexed { i, c ->
            digit.of(c).map { line -> line.map { Pt(left + (it.x + i * digit.WIDTH) * scale, top + it.y * scale) } }
        }
        buildStrokes(strokes, null, boardWidth, LetterStrokes.HEIGHT)
    }

    /**
     * Finds the lines of a letter from its shape. Returns false when none can be found, so the
     * letter is coloured in instead.
     */
    private fun buildTraced(): Boolean {
        val alphabet = alphabet ?: return false

        // The letter gets a board the shape of the view, so a wide letter can use the width and
        // is not squeezed into the tall board the English letters are drawn on.
        val side = SIDE_DP * density
        val boardWidth = SCRIPT_BOARD_WIDTH
        val boardHeight = (boardWidth * (height - 2 * side) / (width - 2 * side)).coerceIn(SCRIPT_BOARD_MIN, SCRIPT_BOARD_MAX)
        val key = alphabet.name + ":" + letter + ":" + boardHeight.toInt() / 8

        val shape = Path()
        glyphPaint.textSize = REFERENCE_SIZE
        glyphPaint.getTextPath(letter, 0, letter.length, 0f, 0f, shape)
        val bounds = RectF()
        shape.computeBounds(bounds, true)
        if (bounds.isEmpty) return false

        // As big as fits, but a small mark is not blown up to the size of a whole letter.
        val room = RectF(GLYPH_MARGIN, GLYPH_MARGIN, boardWidth - GLYPH_MARGIN, boardHeight - GLYPH_MARGIN)
        var scale = min(room.width() / bounds.width(), room.height() / bounds.height())
        val sample = Path()
        glyphPaint.getTextPath(alphabet.topSample, 0, alphabet.topSample.length, 0f, 0f, sample)
        val box = RectF()
        sample.computeBounds(box, true)
        if (!box.isEmpty) scale = min(scale, GLYPH_GROWTH * min(room.width() / box.width(), room.height() / box.height()))
        val matrix = Matrix()
        matrix.setScale(scale, scale)
        matrix.postTranslate(room.centerX() - bounds.centerX() * scale, room.centerY() - bounds.centerY() * scale)
        shape.transform(matrix)

        val result = if (traced.containsKey(key)) traced[key] else {
            val columns = ceil(boardWidth / GRID_CELL).toInt()
            val rows = ceil(boardHeight / GRID_CELL).toInt()
            val bitmap = Bitmap.createBitmap(columns, rows, Bitmap.Config.ARGB_8888)
            val pixels = IntArray(columns * rows)
            try {
                val canvas = Canvas(bitmap)
                canvas.scale(1f / GRID_CELL, 1f / GRID_CELL)
                paint.style = Paint.Style.FILL
                paint.pathEffect = null
                paint.color = 0xFF000000.toInt()
                canvas.drawPath(shape, paint)
                bitmap.getPixels(pixels, 0, columns, 0, 0, columns, rows)
            } finally {
                bitmap.recycle()
            }
            val ink = BooleanArray(columns * rows) { (pixels[it] ushr 24) > 127 }
            SkeletonStrokes.trace(
                ink, columns, rows, GRID_CELL, alphabet.isRightToLeft, alphabet.headline,
                order = alphabet.order?.invoke(letter)
            )
                .also { traced[key] = it }
        }
        if (result == null) return false
        trailWidth = max(TRAIL_WIDTH, result.thickness * 1.25f)
        buildStrokes(result.strokes, shape, boardWidth, boardHeight)
        return true
    }



    private fun startDemo() {
        if (flat.isEmpty() || held) return
        removeCallbacks(demoTick)
        demoAt = 0
        post(demoTick)
    }

    /**
     * Where the toy waits before the child picks it up: clear of the letter, and near the start
     * of the first line.
     */
    private fun parkingSpot(points: List<Pt>, start: Pt): Pt {
        val marginX = 46f * toyScale()
        val marginY = 38f * toyScale()
        var best = start
        var bestScore = Float.NEGATIVE_INFINITY
        val step = 8f * unit
        var x = marginX
        while (x <= width - marginX) {
            var y = marginY
            while (y <= height - marginY) {
                var clear = Float.MAX_VALUE
                for (p in points) clear = min(clear, hypot(x - p.x, y - p.y))
                val away = hypot(x - start.x, y - start.y)
                // Clear of the letter matters most, then being close to the start.
                val score = min(clear, 76f * unit) * 4f - away
                if (score > bestScore) {
                    bestScore = score
                    best = Pt(x, y)
                }
                y += step
            }
            x += step
        }
        return best
    }

    // ---- other scripts: colour the shape in ----

    private fun buildShape() {
        val side = SIDE_DP * density
        val bottom = BOTTOM_DP * density
        glyphPaint.textSize = REFERENCE_SIZE
        glyphPaint.getTextPath(letter, 0, letter.length, 0f, 0f, letterPath)
        val bounds = RectF()
        letterPath.computeBounds(bounds, true)
        if (bounds.isEmpty) return

        val room = RectF(side, side, width - side, height - bottom)
        val scale = min(room.width() / bounds.width(), room.height() / bounds.height())
        val matrix = Matrix()
        matrix.setScale(scale, scale)
        matrix.postTranslate(
            room.centerX() - bounds.centerX() * scale,
            room.centerY() - bounds.centerY() * scale
        )
        letterPath.transform(matrix)
        brush = max(MIN_BRUSH_DP * density, REFERENCE_SIZE * scale * BRUSH_SHARE)

        val cell = CELL_DP * density
        val columns = (width / cell).toInt() + 1
        val rows = (height / cell).toInt() + 1
        val bitmap = Bitmap.createBitmap(columns, rows, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(columns * rows)
        try {
            val canvas = Canvas(bitmap)
            canvas.scale(1f / cell, 1f / cell)
            paint.style = Paint.Style.FILL
            paint.color = 0xFF000000.toInt()
            canvas.drawPath(letterPath, paint)
            bitmap.getPixels(pixels, 0, columns, 0, 0, columns, rows)
        } finally {
            bitmap.recycle()
        }
        mask = CoverageMask(columns, rows, cell) { column, row ->
            (pixels[row * columns + column] ushr 24) > 127
        }
        park = Pt(PARK_X_DP * density, height - PARK_Y_DP * density)
    }

    // ---- drawing ----

    /** A toy is about 74dp wide, but never more than about a quarter of a short board. */
    /** Where the toy's middle may go so the whole toy, turned any way, stays on the board. */
    private fun keepInside(): RectF {
        val m = TOY_HALF * toyScale()
        return if (width > 2 * m && height > 2 * m) RectF(m, m, width - m, height - m)
        else RectF(width / 2f, height / 2f, width / 2f, height / 2f)
    }

    private fun toyScale() = min(density * TOY_DP_PER_UNIT, min(width, height) * TOY_BOARD_SHARE / TOY_UNITS)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val strokes = lines
        if (strokes != null) drawStrokes(canvas, strokes) else drawShape(canvas)
        if (letter.isNotEmpty() && width > 0) drawToy(canvas)
    }

    private fun drawStrokes(canvas: Canvas, strokes: List<Stroke>) {
        val tracker = tracker ?: return
        if (LetterStrokes.isSmall(letter)) drawRules(canvas)

        val shape = ghost
        val route = Path()
        paint.pathEffect = null
        paint.color = bodyColor
        if (shape != null) {
            // A script that is not English: the letter itself sits behind the lines.
            paint.style = Paint.Style.FILL
            canvas.drawPath(shape, paint)
        } else {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = BODY_WIDTH * unit
            for (line in strokes) canvas.drawPath(pathOf(line, line.lastIndex, route), paint)
        }

        // The colour the toy leaves behind: faint while it is only being shown, and never
        // outside the letter.
        paint.style = Paint.Style.STROKE
        paint.color = toy.trail
        paint.strokeWidth = trailWidth * unit
        canvas.save()
        if (shape != null) canvas.clipPath(shape)
        if (isDemoing) {
            paint.alpha = 90
            var first = 0
            strokes.forEach { line ->
                val shown = min(demoAt, flat.lastIndex) - first
                if (shown > 0) canvas.drawPath(pathOf(line, min(shown, line.lastIndex), route), paint)
                first += line.size
            }
            paint.alpha = 255
        } else {
            strokes.forEachIndexed { n, line ->
                if (tracker.reached[n] > 0) canvas.drawPath(pathOf(line, tracker.reached[n], route), paint)
            }
        }
        canvas.restore()
        if (!isDemoing && !finished) drawGuide(canvas, strokes, tracker)
    }

    /** The dots to follow, the star to reach and the glow to start from. */
    private fun drawGuide(canvas: Canvas, strokes: List<Stroke>, tracker: StrokeTracker) {
        val line = strokes.getOrNull(tracker.current) ?: return
        val at = tracker.reached[tracker.current]
        val start = line[at]
        val end = line.last()

        val rest = Path()
        rest.moveTo(line[at].x, line[at].y)
        for (i in at + 1..line.lastIndex) rest.lineTo(line[i].x, line[i].y)
        paint.color = dotsColor
        paint.strokeWidth = 7f * unit
        paint.pathEffect = DashPathEffect(floatArrayOf(0.1f, 16f * unit), 0f)
        canvas.drawPath(rest, paint)
        paint.pathEffect = null

        drawStar(canvas, end.x, end.y)

        if (!held) {
            paint.style = Paint.Style.FILL
            paint.color = goColor
            paint.alpha = 72
            canvas.drawCircle(start.x, start.y, 40f * unit, paint)
            paint.alpha = 255
            paint.style = Paint.Style.STROKE
            if (hypot(tipX - start.x, tipY - start.y) > 44f * unit) {
                // A soft path showing where to bring the toy.
                paint.color = goColor
                paint.alpha = 128
                paint.strokeWidth = 5f * unit
                paint.pathEffect = DashPathEffect(floatArrayOf(0.1f, 14f * unit), 0f)
                canvas.drawLine(tipX, tipY, start.x, start.y, paint)
                paint.pathEffect = null
                paint.alpha = 255
            }
        }
    }

    private fun drawStar(canvas: Canvas, x: Float, y: Float) {
        val star = Path()
        for (i in 0 until 10) {
            val r = (if (i % 2 == 1) 9f else 20f) * unit
            val a = PI / 5 * i - PI / 2
            val px = x + (r * cos(a)).toFloat()
            val py = y + (r * sin(a)).toFloat()
            if (i == 0) star.moveTo(px, py) else star.lineTo(px, py)
        }
        star.close()
        paint.style = Paint.Style.FILL
        paint.color = color(R.color.play_sun)
        canvas.drawPath(star, paint)
        paint.style = Paint.Style.STROKE
        paint.color = 0xFFFFFFFF.toInt()
        paint.strokeWidth = 3f * unit
        canvas.drawPath(star, paint)
    }

    /** The four writing lines small letters sit on. */
    private fun drawRules(canvas: Canvas) {
        val left = originX + 12f * unit
        val right = originX + (LetterStrokes.WIDTH - 12f) * unit
        paint.style = Paint.Style.STROKE
        paint.color = color(R.color.play_rule)
        paint.strokeWidth = 2f * unit
        for (y in floatArrayOf(LetterStrokes.Rules.TOP, LetterStrokes.Rules.LOW)) {
            canvas.drawLine(left, originY + y * unit, right, originY + y * unit, paint)
        }
        paint.strokeWidth = 3f * unit
        paint.pathEffect = DashPathEffect(floatArrayOf(14f * unit, 12f * unit), 0f)
        val x = originY + LetterStrokes.Rules.X_HEIGHT * unit
        canvas.drawLine(left, x, right, x, paint)
        paint.pathEffect = null
        paint.color = color(R.color.play_base)
        paint.strokeWidth = 4f * unit
        val base = originY + LetterStrokes.Rules.BASE * unit
        canvas.drawLine(left, base, right, base, paint)
    }

    private fun drawShape(canvas: Canvas) {
        if (mask == null) return
        paint.style = Paint.Style.FILL
        paint.pathEffect = null
        paint.color = bodyColor
        canvas.drawPath(letterPath, paint)
        if (!ink.isEmpty) {
            canvas.save()
            canvas.clipPath(letterPath)
            paint.style = Paint.Style.STROKE
            paint.color = toy.trail
            paint.strokeWidth = brush * 2f
            canvas.drawPath(ink, paint)
            canvas.restore()
        }

        // The fill meter along the bottom edge fills as the letter is coloured.
        val left = METER_SIDE_DP * density
        val right = width - left
        val y = height - METER_BOTTOM_DP * density
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 8f * density
        paint.color = bodyColor
        canvas.drawLine(left, y, right, y, paint)
        if (share > 0f) {
            paint.color = color(R.color.play_sun)
            canvas.drawLine(left, y, left + (right - left) * share, y, paint)
        }
        if (!held && ink.isEmpty) {
            paint.style = Paint.Style.FILL
            paint.color = goColor
            paint.alpha = 46
            canvas.drawCircle(tipX, tipY, 44f * toyScale(), paint)
            paint.alpha = 255
        }
    }

    private fun drawToy(canvas: Canvas) {
        canvas.save()
        canvas.translate(tipX, tipY)
        val s = toyScale()
        canvas.scale(s, s)
        if (toy.turns) canvas.rotate(angle)
        toy.draw(canvas)
        canvas.restore()
    }

    private fun pathOf(line: Stroke, upTo: Int, into: Path): Path {
        into.reset()
        into.moveTo(line[0].x, line[0].y)
        for (i in 1..upTo) into.lineTo(line[i].x, line[i].y)
        return into
    }

    // ---- the TV remote: OK drives the toy along the letter by itself ----

    private var driveAt = -1
    private val driveTick = object : Runnable {
        override fun run() {
            if (finished || driveAt < 0 || driveAt >= flat.size) {
                // Coloured in by the remote: whatever it covered counts
                if (driveAt >= flat.size && !finished && tracker == null) finish()
                driveAt = -1
                return
            }
            val (line, p) = flat[driveAt]
            // A new line starts with the pencil lifted
            if (driveAt > 0 && flat[driveAt - 1].first != line) {
                pen = false
                hasLast = false
                tracker?.carry(p)
            }
            move(p)
            driveAt++
            invalidate()
            postDelayed(this, DEMO_MS)
        }
    }

    init {
        isFocusable = true
    }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if (keyCode != android.view.KeyEvent.KEYCODE_DPAD_CENTER && keyCode != android.view.KeyEvent.KEYCODE_ENTER) {
            return super.onKeyDown(keyCode, event)
        }
        if (letter.isEmpty() || finished || flat.isEmpty() || driveAt >= 0) return true
        removeCallbacks(beginDemo)
        if (isDemoing) stopDemo()
        tracker?.carry(flat.first().second)
        driveAt = 0
        post(driveTick)
        return true
    }

    // ---- touch ----

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (letter.isEmpty() || finished) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                removeCallbacks(beginDemo)
                if (isDemoing) stopDemo()
                val p = Pt(event.x, event.y)
                val tracker = tracker
                if (tracker != null) {
                    // Touching anywhere but the toy does nothing: pick it up first.
                    held = tracker.canGrab(p)
                    if (held) follow(p)
                } else {
                    held = true
                    colour(p)
                }
            }

            MotionEvent.ACTION_MOVE -> if (held) {
                for (i in 0 until event.historySize) {
                    move(Pt(event.getHistoricalX(i), event.getHistoricalY(i)))
                }
                move(Pt(event.x, event.y))
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                held = false
                pen = false
                hasLast = false
            }
        }
        invalidate()
        return true
    }

    private fun move(p: Pt) {
        if (tracker != null) follow(p) else colour(p)
    }

    private fun follow(p: Pt) {
        val tracker = tracker ?: return
        tracker.carry(p)
        // Off the line the toy goes where the finger goes, but never past the edge of the board,
        // so it can't be dragged out of sight.
        if (!tracker.onLine && !tracker.isDone) keepInside().let { tracker.keepIn(it.left, it.top, it.right, it.bottom) }
        tipX = tracker.tip.x
        tipY = tracker.tip.y
        angle = tracker.angle
        if (tracker.isDone) finish()
    }

    private fun colour(p: Pt) {
        val mask = mask ?: return
        val touched = if (hasLast) mask.stroke(lastX, lastY, p.x, p.y, brush) else mask.dab(p.x, p.y, brush)
        if (touched || pen) {
            if (pen) ink.lineTo(p.x, p.y) else {
                ink.moveTo(p.x, p.y)
                ink.lineTo(p.x + 0.1f, p.y)
            }
            pen = true
        }
        if (hasLast && hypot(p.x - lastX, p.y - lastY) > 3f) {
            angle = Math.toDegrees(atan2((p.y - lastY).toDouble(), (p.x - lastX).toDouble())).toFloat()
        }
        lastX = p.x
        lastY = p.y
        hasLast = true
        val box = keepInside()
        tipX = p.x.coerceIn(box.left, box.right)
        tipY = p.y.coerceIn(box.top, box.bottom)
        share = min(1f, mask.progress / CoverageMask.DONE_AT)
        if (mask.isDone) finish()
    }

    private fun finish() {
        if (finished) return
        finished = true
        held = false
        val mine = generation
        postDelayed({ if (mine == generation) onComplete?.invoke() }, FINISH_DELAY)
    }

    private companion object {
        const val REFERENCE_SIZE = 100f

        /** The lines found for each letter, kept so a letter is only worked out once. */
        val traced = HashMap<String, SkeletonStrokes.Result?>()

        /**
         * The board of a letter that is not English is this wide, and as tall as the view needs;
         * the letter keeps this much clear of the edge, and may grow to this many times the size
         * the script's sample letter would fill.
         */
        const val SCRIPT_BOARD_WIDTH = 360f
        const val SCRIPT_BOARD_MIN = 100f
        const val SCRIPT_BOARD_MAX = 560f
        const val GLYPH_MARGIN = 16f
        const val GLYPH_GROWTH = 1.5f

        /** Board units to a cell of the picture the lines are found from. */
        const val GRID_CELL = 3f

        /** How far a finger may stray from a line, and how close to the toy it picks it up (board units). */
        /** Half the length of the longest toy, in toy units, so a turned toy still fits. */
        const val TOY_HALF = 46f
        const val NEAR = 29f
        const val GRAB = 58f

        const val BODY_WIDTH = 66f
        const val TRAIL_WIDTH = 46f

        /** A toy is about 82 units wide; this makes it about 74dp. */
        const val TOY_DP_PER_UNIT = 0.9f
        const val TOY_BOARD_SHARE = 0.28f
        const val TOY_UNITS = 82f

        const val SIDE_DP = 12f
        /** Room left under a coloured-in letter for the meter and the waiting toy. */
        const val BOTTOM_DP = 84f
        const val PARK_X_DP = 52f
        const val PARK_Y_DP = 42f
        const val METER_SIDE_DP = 24f
        const val METER_BOTTOM_DP = 14f
        const val CELL_DP = 4f
        const val MIN_BRUSH_DP = 14f
        const val BRUSH_SHARE = 0.07f

        const val DEMO_MS = 28L
        const val DEMO_DELAY = 500L
        const val DEMO_PAUSE = 18
        const val FINISH_DELAY = 700L
    }
}
