package com.skd.dictionary.view

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import com.skd.dictionary.R
import com.skd.dictionary.utils.SplashTimeline
import kotlin.math.min

/**
 * The WordBloom logo of the splash screen: the name pops in, the rays above "oo" spring out, the
 * line under it rises, and the two eyes blink.
 *
 * Everything is placed in the units of the original logo picture, then scaled to the view.
 */
class SplashLogoView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {

    private val wordmark = load(R.drawable.wordbloom_wordmark)
    private val rays = load(R.drawable.wordbloom_rays)
    private val tagline = load(R.drawable.wordbloom_tagline)

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val lidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 560f, 0f, 645f, 0xFFFFD21F.toInt(), 0xFFF2AC00.toInt(), Shader.TileMode.CLAMP)
    }
    private val lashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 7f
        strokeCap = Paint.Cap.ROUND
        color = 0xFF0036A0.toInt()
    }

    /** The white of each eye, without the blue bar that joins the two rings. */
    private val eyes: List<Pair<RectF, Path>> = listOf(816f to 602.5f, 954.5f to 603f).map { (x, y) ->
        val box = RectF(x - EYE_RADIUS, y - EYE_RADIUS, x + EYE_RADIUS, y + EYE_RADIUS)
        val bar = Path().apply {
            moveTo(852f, 584f)
            quadTo(885f, 565f, 920f, 584f)
            lineTo(916f, 608f)
            quadTo(885f, 593f, 855f, 608f)
            close()
        }
        box to Path().apply {
            addOval(box, Path.Direction.CW)
            op(bar, Path.Op.DIFFERENCE)
        }
    }
    private val lid = Path()

    private val pop = OvershootInterpolator(1.6f)
    private val rise = DecelerateInterpolator()
    private var time = 0L
    private var animator: ValueAnimator? = null

    /** Runs the animation from the beginning. With animations turned off it shows the finished logo. */
    fun play() {
        animator?.cancel()
        animator = ValueAnimator.ofInt(0, SplashTimeline.DURATION.toInt()).apply {
            duration = SplashTimeline.DURATION
            interpolator = LinearInterpolator()
            addUpdateListener {
                time = (it.animatedValue as Int).toLong()
                invalidate()
            }
            start()
        }
    }

    /** Shows the finished logo, with its eyes open, without any movement. */
    fun showStill() {
        animator?.cancel()
        time = SplashTimeline.DURATION
        invalidate()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        var width = MeasureSpec.getSize(widthMeasureSpec)
        var height = (width * ART.height() / ART.width()).toInt()
        if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            val available = MeasureSpec.getSize(heightMeasureSpec)
            if (height > available) {
                height = available
                width = (height * ART.width() / ART.height()).toInt()
            }
        }
        setMeasuredDimension(width, height)
    }

    override fun onDraw(canvas: Canvas) {
        val scale = min(width / ART.width(), height / ART.height())
        canvas.save()
        canvas.scale(scale, scale)
        canvas.translate(-ART.left, -ART.top)
        drawName(canvas)
        drawTagline(canvas)
        canvas.restore()
    }

    private fun drawName(canvas: Canvas) {
        val shown = SplashTimeline.progress(time, 0, 600)
        val size = 0.7f + 0.3f * pop.getInterpolation(shown)
        canvas.save()
        canvas.scale(size, size, ART.centerX(), WORDMARK.centerY())
        bitmapPaint.alpha = (255 * min(1f, shown * 2f)).toInt()
        canvas.drawBitmap(wordmark, null, WORDMARK, bitmapPaint)
        drawEyelids(canvas)

        // the rays grow out of the point between the eyes' rings
        val spring = SplashTimeline.progress(time, 550, 450)
        if (spring > 0f) {
            val grown = pop.getInterpolation(spring)
            canvas.scale(grown, grown, RAYS.centerX(), RAYS.bottom)
            bitmapPaint.alpha = 255
            canvas.drawBitmap(rays, null, RAYS, bitmapPaint)
        }
        canvas.restore()
    }

    private fun drawTagline(canvas: Canvas) {
        val shown = rise.getInterpolation(SplashTimeline.progress(time, 750, 500))
        if (shown <= 0f) return
        bitmapPaint.alpha = (255 * shown).toInt()
        canvas.save()
        canvas.translate(0f, 36f * (1f - shown))
        canvas.drawBitmap(tagline, null, TAGLINE, bitmapPaint)
        canvas.restore()
        bitmapPaint.alpha = 255
    }

    /** The upper lid comes down and the lower one up, to meet in a smiling closed eye. */
    private fun drawEyelids(canvas: Canvas) {
        val closed = SplashTimeline.eyesClosed(time)
        if (closed <= 0f) return
        for ((box, white) in eyes) {
            val meet = box.top + box.height() * 0.6f
            val upper = box.top + (meet - box.top) * closed
            val lower = box.bottom - (box.bottom - meet) * closed
            val dip = 16f * closed
            drawLid(canvas, box, white, from = box.top - 2f, edge = upper, dip = dip)
            drawLid(canvas, box, white, from = box.bottom + 2f, edge = lower, dip = dip)

            lid.reset()
            lid.moveTo(box.left + 8f, upper - dip * 0.5f)
            lid.quadTo(box.centerX(), upper + dip, box.right - 8f, upper - dip * 0.5f)
            canvas.save()
            canvas.clipPath(white)
            canvas.drawPath(lid, lashPaint)
            canvas.restore()
        }
    }

    /**
     * Fills the white of an eye between [from] and a curved [edge]. The shape is cut to the eye
     * before it is drawn, rather than clipped, so that its rim stays smooth.
     */
    private fun drawLid(canvas: Canvas, box: RectF, white: Path, from: Float, edge: Float, dip: Float) {
        lid.reset()
        lid.moveTo(box.left - 2f, from)
        lid.lineTo(box.right + 2f, from)
        lid.lineTo(box.right + 2f, edge - dip)
        lid.quadTo(box.centerX(), edge + dip, box.left - 2f, edge - dip)
        lid.close()
        lid.op(white, Path.Op.INTERSECT)
        canvas.drawPath(lid, lidPaint)
    }

    private fun load(id: Int): Bitmap =
        BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply { inScaled = false })

    private companion object {
        const val EYE_RADIUS = 41f
        // Where the pieces sat in the logo picture
        val WORDMARK = RectF(30f, 415f, 1220f, 750f)
        val RAYS = RectF(795f, 415f, 980f, 515f)
        val TAGLINE = RectF(100f, 765f, 1180f, 855f)
        /** The whole drawing, with room around it for the pop. */
        val ART = RectF(20f, 390f, 1230f, 865f)
    }
}
