package com.skd.dictionary.view

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.animation.DecelerateInterpolator
import android.widget.Checkable
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.skd.dictionary.R
import kotlin.math.abs
import kotlin.math.min

/**
 * The class tabs: one slim bar holding the three classes. The class picked is lit by a solid
 * capsule in its own colour and the others are dim; the capsule slides, changing colour on the way.
 */
class ClassTabs @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LinearLayout(context, attrs) {

    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    private val colours = listOf(
        R.color.class_nursery_from to R.color.class_nursery_to,
        R.color.class_lkg_from to R.color.class_lkg_to,
        R.color.class_ukg_from to R.color.class_ukg_to,
    ).map { (from, to) -> ContextCompat.getColor(context, from) to ContextCompat.getColor(context, to) }

    private var picked = -1

    /** Where the capsule is, counted in tabs; between two while it slides. */
    private var at = 0f

    private var slide: ValueAnimator? = null

    init {
        orientation = HORIZONTAL
        setWillNotDraw(false)
    }

    /** On a wide screen the bar stays a comfortable size instead of stretching right across. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = min(MeasureSpec.getSize(widthMeasureSpec), (WIDEST * dp).toInt())
        super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), heightMeasureSpec)
    }

    /** Moves the capsule to the tab at [index]; it slides there when the tabs are already on screen. */
    fun select(index: Int) {
        (getChildAt(index) as? Checkable)?.isChecked = true
        if (index == picked) return
        picked = index
        slide?.cancel()
        if (!isLaidOut) {
            move(index.toFloat())
            return
        }
        slide = ValueAnimator.ofFloat(at, index.toFloat()).apply {
            duration = SLIDE_MS
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { move(it.animatedValue as Float) }
        }
        // After the cards below have been rebuilt, so the slide isn't lost in that work
        post { slide?.start() }
    }

    private fun move(to: Float) {
        at = to
        val dim = ColorUtils.blendARGB(
            ContextCompat.getColor(context, R.color.text_secondary), ContextCompat.getColor(context, R.color.surface), DIM
        )
        for (i in 0 until childCount) {
            val covered = (1f - abs(i - at)).coerceIn(0f, 1f)
            (getChildAt(i) as TextView).setTextColor(ColorUtils.blendARGB(dim, Color.WHITE, covered))
        }
        invalidate()
    }

    override fun onDetachedFromWindow() {
        slide?.cancel()
        move(picked.coerceAtLeast(0).toFloat())
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (picked < 0 || childCount == 0) return
        val low = at.toInt().coerceIn(0, childCount - 1)
        val high = (low + 1).coerceAtMost(childCount - 1)
        val part = at - low
        val one = getChildAt(low)
        val other = getChildAt(high)
        val left = one.left + (other.left - one.left) * part
        val right = one.right + (other.right - one.right) * part
        val top = one.top.toFloat()
        val bottom = one.bottom.toFloat()
        val from = ColorUtils.blendARGB(colours[low].first, colours[high].first, part)
        val to = ColorUtils.blendARGB(colours[low].second, colours[high].second, part)
        // A darker edge below it, like the edge under the subject cards
        paint.color = ColorUtils.blendARGB(to, Color.BLACK, 0.2f)
        capsule(canvas, left, right, top, bottom)
        paint.color = -1
        paint.shader = LinearGradient(0f, top, 0f, bottom, from, to, Shader.TileMode.CLAMP)
        capsule(canvas, left, right, top, bottom - EDGE * dp)
        paint.shader = null
    }

    private fun capsule(canvas: Canvas, left: Float, right: Float, top: Float, bottom: Float) {
        box.set(left, top, right, bottom)
        canvas.drawRoundRect(box, box.height() / 2, box.height() / 2, paint)
    }

    private companion object {
        const val SLIDE_MS = 240L
        const val WIDEST = 420
        const val DIM = 0.2f
        const val EDGE = 3
    }
}
