package com.skd.dictionary.view

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import com.skd.dictionary.utils.Drawings
import com.skd.dictionary.utils.PartSpec
import com.skd.dictionary.utils.Sketch
import com.skd.dictionary.utils.SketchCoverage
import com.skd.dictionary.utils.SketchPart
import kotlin.math.hypot
import kotlin.math.min
import kotlin.random.Random

/**
 * A [Sketch] on white paper. With [coloured] on it shows the picture as drawn, for a card. With it
 * off it is a colouring page: the child drags a finger and the crayon follows, staying inside the
 * lines of the shapes of the same colour as the one the stroke began in.
 */
class SketchView(context: Context, private val coloured: Boolean) : View(context) {

    /** The crayon in hand. */
    var crayon = Color.RED

    /** With it on, the finger rubs colour out. */
    var erasing = false

    /** Runs once, when nearly all of the picture is coloured. */
    var onDone: (() -> Unit)? = null

    private var sketch: Sketch? = null
    /** Each part's shape in the drawing's own box, and on the screen. */
    private var art: List<Path> = emptyList()
    private var shapes: List<Path> = emptyList()
    private val box = Matrix()
    /** The part of the drawing's box the picture takes up, edges and all: what is fitted to the view. */
    private var frame = RectF()
    private var scale = 1f
    private var coverage: SketchCoverage? = null
    private var praised = false
    /** Half the width of the crayon's line in this picture. */
    private var brush = BRUSH
    /** The wax is kept smaller than a big screen, to spare memory. */
    private var waxScale = 1f
    private val whole = RectF()

    /** One line of the finger: [colour] 0 rubs out. Points are x, y pairs in the drawing's box. */
    private class Stroke(val colour: Int, var group: Int) {
        val points = mutableListOf<Int>()
    }

    private val strokes = mutableListOf<Stroke>()
    private var drawing: Stroke? = null

    /** A sheet of wax for each group of shapes that share a colour. */
    private val layers = mutableMapOf<Int, Pair<Bitmap, Canvas>>()
    private val waxes = mutableMapOf<Int, Paint>()

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
    private val rubber = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }

    fun show(picture: Sketch) {
        sketch = picture
        contentDescription = picture.title
        brush = if (picture.parts.count { it.paintable } > MANY_PARTS) FINE_BRUSH else BRUSH
        art = picture.parts.map { part -> Drawings.path(PartSpec(PartSpec.LINE, "", part.shapes)) }
        frame = frameOf(picture, art)
        strokes.clear()
        praised = false
        coverage = if (coloured) null else coverageOf(picture)
        build()
    }

    private fun frameOf(picture: Sketch, paths: List<Path>): RectF {
        val all = RectF()
        val one = RectF()
        paths.forEachIndexed { i, path ->
            path.computeBounds(one, true)
            val edge = picture.parts[i].width / 2 + HALO
            one.inset(-edge, -edge)
            all.union(one)
        }
        return all
    }

    private fun coverageOf(picture: Sketch): SketchCoverage {
        val clip = android.graphics.Region(0, 0, BOX, BOX)
        val regions = picture.parts.indices.map { i ->
            if (!picture.parts[i].paintable) null
            else android.graphics.Region().apply { setPath(solid(picture, art, i, 1f), clip) }
        }
        val side = (BOX / SPOT).toInt()
        val owners = IntArray(side * side) { spot ->
            val x = ((spot % side) * SPOT + SPOT / 2).toInt()
            val y = ((spot / side) * SPOT + SPOT / 2).toInt()
            regions.indices.reversed().firstOrNull { regions[it]?.contains(x, y) == true } ?: -1
        }
        // White shapes, such as the clouds, may be left as they are
        val counted = BooleanArray(picture.parts.size) { picture.parts[it].paintable && picture.parts[it].argb != Color.WHITE }
        return SketchCoverage(side, SPOT, owners, counted)
    }

    /** The area part [i] covers: a band's thick line, made into a shape. */
    private fun solid(picture: Sketch, paths: List<Path>, i: Int, times: Float): Path {
        val part = picture.parts[i]
        var shape = paths[i]
        if (part.kind == SketchPart.BAND) {
            val wide = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = part.width * times
            }
            val outline = Path().also { wide.getFillPath(shape, it) }
            // Where the line crosses itself, keep one clean edge
            shape = Path().apply { op(outline, Path(), Path.Op.UNION) }
        }
        if (part.clip) shape = Path(shape).apply { op(paths[0], Path.Op.INTERSECT) }
        return shape
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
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

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = build()

    /** Fits the picture to the view and colours it again as far as it had been. */
    private fun build() {
        val picture = sketch ?: return
        if (width <= 0 || height <= 0 || frame.isEmpty) return
        // As big as the view allows: the box's own margins are left off
        scale = min(width / frame.width(), height / frame.height())
        waxScale = min(1f, WAX_SIDE / maxOf(width, height))
        whole.set(0f, 0f, width.toFloat(), height.toFloat())
        box.setScale(scale, scale)
        box.postTranslate(width / 2f - frame.centerX() * scale, height / 2f - frame.centerY() * scale)
        val screen = art.map { Path(it).apply { transform(box) } }
        shapes = picture.parts.indices.map { solid(picture, screen, it, scale) }
        layers.values.forEach { it.first.recycle() }
        layers.clear()
        waxes.clear()
        coverage?.clear()
        strokes.forEach(::replay)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val picture = sketch ?: return
        if (shapes.size != picture.parts.size) return
        // A white border round the whole picture, so it stands out on the coloured paper, light or dark
        if (!coloured) picture.parts.forEachIndexed { i, part -> edge(canvas, shapes[i], Color.WHITE, part.width + HALO * 2) }
        picture.parts.forEachIndexed { i, part ->
            canvas.save()
            if (part.clip && !part.paintable) canvas.clipPath(shapes[0])
            val path = shapes[i]
            when {
                coloured -> drawAsIs(canvas, part, i)
                part.paintable -> {
                    fill.color = Color.WHITE
                    canvas.drawPath(path, fill)
                    layers[part.argb]?.let { (wax, _) ->
                        canvas.save()
                        canvas.clipPath(path)
                        canvas.drawBitmap(wax, null, whole, smooth)
                        canvas.restore()
                    }
                    edge(canvas, path, INK, if (part.kind == SketchPart.BAND) BAND_EDGE else maxOf(part.width, EDGE))
                }
                part.kind == SketchPart.LINE -> edge(canvas, path, INK, if (part.argb == INK) part.width else min(part.width, EDGE + 2))
                part.kind == SketchPart.INK -> { fill.color = part.argb; canvas.drawPath(path, fill) }
                part.kind == SketchPart.DOT -> {
                    fill.color = Color.WHITE
                    canvas.drawPath(path, fill)
                    edge(canvas, path, INK, DOT_EDGE)
                }
            }
            canvas.restore()
        }
    }

    /** The picture in its own colours. */
    private fun drawAsIs(canvas: Canvas, part: SketchPart, i: Int) {
        val path = shapes[i]
        fill.color = part.argb
        when (part.kind) {
            SketchPart.LINE, SketchPart.SHINE -> edge(canvas, path, part.argb, part.width)
            SketchPart.FILL -> {
                canvas.drawPath(path, fill)
                if (part.width > 0f) edge(canvas, path, INK, part.width)
            }
            else -> canvas.drawPath(path, fill)
        }
    }

    private fun edge(canvas: Canvas, path: Path, colour: Int, width: Float) {
        stroke.color = colour
        stroke.strokeWidth = width * scale
        canvas.drawPath(path, stroke)
    }

    // ── The finger ──

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (coloured || sketch == null) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true)
                drawing = Stroke(if (erasing) 0 else crayon, NONE).also { strokes += it }
                reach(event.x, event.y)
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.historySize) reach(event.getHistoricalX(0, i), event.getHistoricalY(0, i))
                reach(event.x, event.y)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                drawing?.let { if (it.points.isEmpty()) strokes.remove(it) }
                drawing = null
                if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
                check()
            }
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    /** Takes the stroke on to the screen point. */
    private fun reach(screenX: Float, screenY: Float) {
        val line = drawing ?: return
        val x = (screenX - box.value(Matrix.MTRANS_X)) / scale
        val y = (screenY - box.value(Matrix.MTRANS_Y)) / scale
        val tens = line.points
        if (tens.size >= 2 && hypot(x - tens[tens.size - 2] / 10f, y - tens[tens.size - 1] / 10f) < NEXT_POINT) return
        if (line.colour != 0 && line.group == NONE) {
            // A stroke that starts off the picture takes the colour of the first shape it meets
            val part = coverage?.partAt(x, y, brush) ?: -1
            if (part < 0) return
            line.group = sketch!!.parts[part].argb
        }
        tens += (x * 10).toInt()
        tens += (y * 10).toInt()
        segment(line, tens.size - 2)
        invalidate()
    }

    /** Draws the piece of [line] that ends at the point starting at [at]. */
    private fun segment(line: Stroke, at: Int) {
        val picture = sketch ?: return
        val x = line.points[at] / 10f
        val y = line.points[at + 1] / 10f
        val fromX = if (at >= 2) line.points[at - 2] / 10f else x
        val fromY = if (at >= 2) line.points[at - 1] / 10f else y
        val point = floatArrayOf(fromX, fromY, x, y).also(box::mapPoints)
        val wide = brush * 2 * scale
        if (line.colour == 0) {
            rubber.strokeWidth = wide
            layers.values.forEach { (_, wax) -> dab(wax, point, rubber) }
        } else {
            layer(line.group)?.let { dab(it, point, wax(line.colour).apply { strokeWidth = wide }) }
        }
        // Note which spots are coloured now, along the whole piece
        val steps = (hypot(x - fromX, y - fromY) / (brush / 2)).toInt() + 1
        for (k in 1..steps) {
            val px = fromX + (x - fromX) * k / steps
            val py = fromY + (y - fromY) * k / steps
            if (line.colour == 0) coverage?.erase(px, py, brush)
            else coverage?.paint(px, py, brush) { picture.parts[it].argb == line.group }
        }
    }

    private fun dab(canvas: Canvas, point: FloatArray, paint: Paint) {
        paint.style = Paint.Style.FILL
        canvas.drawCircle(point[2], point[3], paint.strokeWidth / 2, paint)
        paint.style = Paint.Style.STROKE
        canvas.drawLine(point[0], point[1], point[2], point[3], paint)
    }

    private fun layer(group: Int): Canvas? {
        if (width <= 0 || height <= 0) return null
        return layers.getOrPut(group) {
            val w = (width * waxScale).toInt().coerceAtLeast(1)
            val h = (height * waxScale).toInt().coerceAtLeast(1)
            val sheet = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            // Drawn on in the view's own measure. Worked out here: inside the canvas, "width" is its own
            val across = w / width.toFloat()
            val down = h / height.toFloat()
            sheet to Canvas(sheet).apply { scale(across, down) }
        }.second
    }

    /** Wax of [colour] with the grain a real crayon leaves. */
    private fun wax(colour: Int): Paint = waxes.getOrPut(colour) {
        val grain = Random(colour)
        val pixels = IntArray(GRAIN * GRAIN) {
            val thin = grain.nextInt(100) < 22
            (colour and 0x00FFFFFF) or ((if (thin) 90 else 255) shl 24)
        }
        val tile = Bitmap.createBitmap(pixels, GRAIN, GRAIN, Bitmap.Config.ARGB_8888)
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
                // Grain a hand can see on a dense screen
                setLocalMatrix(Matrix().apply { setScale(2f, 2f) })
            }
        }
    }

    private fun replay(line: Stroke) {
        for (at in line.points.indices step 2) segment(line, at)
    }

    private fun check() {
        if (praised || (coverage?.share() ?: 0f) < FINISHED) return
        praised = true
        onDone?.invoke()
    }

    /** Takes all the colour off. */
    fun clear() {
        strokes.clear()
        praised = false
        build()
    }

    /** What has been coloured, to keep through a turn of the screen. */
    fun save(): IntArray {
        val out = mutableListOf<Int>()
        strokes.forEach { s ->
            out += s.colour
            out += s.group
            out += s.points.size
            out.addAll(s.points)
        }
        return out.toIntArray()
    }

    fun restore(saved: IntArray) {
        strokes.clear()
        var at = 0
        while (at + 2 < saved.size) {
            val line = Stroke(saved[at], saved[at + 1])
            val count = saved[at + 2]
            for (i in 0 until count) line.points += saved[at + 3 + i]
            at += 3 + count
            strokes += line
        }
        build()
        // A picture finished before the turn is not praised again
        praised = (coverage?.share() ?: 0f) >= FINISHED
    }

    // ── A TV remote has no finger: OK colours the next shape ──

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (coloured || (keyCode != KeyEvent.KEYCODE_DPAD_CENTER && keyCode != KeyEvent.KEYCODE_ENTER)) {
            return super.onKeyDown(keyCode, event)
        }
        val part = coverage?.unfinished() ?: -1
        if (part < 0) return true
        val group = sketch!!.parts[part].argb
        val line = Stroke(crayon, group).also { strokes += it }
        // Scribble to and fro over the whole box; only this colour's shapes take it
        var left = true
        var y = 0f
        while (y <= BOX) {
            line.points += if (left) 0 else (BOX * 10)
            line.points += (y * 10).toInt()
            line.points += if (left) (BOX * 10) else 0
            line.points += (y * 10).toInt()
            left = !left
            y += brush
        }
        replay(line)
        invalidate()
        check()
        return true
    }

    private fun Matrix.value(index: Int) = FloatArray(9).also(::getValues)[index]

    private companion object {
        const val BOX = 300
        const val INK = 0xFF253047.toInt()
        /** Outline widths on a colouring page, in the drawing's box. */
        /** The thinnest edge round a shape to colour. */
        const val EDGE = 3f
        const val BAND_EDGE = 6f
        const val DOT_EDGE = 2f
        const val HALO = 6f
        /** Half the width of the crayon's line: fat, for a small finger; finer for busy scenes. */
        const val BRUSH = 14f
        const val FINE_BRUSH = 9f
        const val MANY_PARTS = 12
        const val WAX_SIDE = 900f
        const val NEXT_POINT = 2.5f
        const val SPOT = 6f
        const val GRAIN = 48
        const val NONE = 0
        const val FINISHED = 0.75f
    }
}
