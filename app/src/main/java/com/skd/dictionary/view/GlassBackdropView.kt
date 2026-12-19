package com.skd.dictionary.view

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import com.skd.dictionary.R
import kotlin.math.cos
import kotlin.math.sin

/**
 * The page behind the sign-in glass: a soft sky-to-sand wash with three slowly drifting blobs of
 * colour, so the glass pane in front has something to show through.
 */
class GlassBackdropView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {

    private class Orb(val colour: Int, val x: Float, val y: Float, val size: Float, val phase: Float)

    private val orbs = listOf(
        Orb(ContextCompat.getColor(context, R.color.login_orb_blue), 0.15f, 0.14f, 0.62f, 0f),
        Orb(ContextCompat.getColor(context, R.color.login_orb_yellow), 0.92f, 0.5f, 0.55f, 2.1f),
        Orb(ContextCompat.getColor(context, R.color.login_orb_violet), 0.12f, 0.95f, 0.58f, 4.2f)
    )
    private val top = ContextCompat.getColor(context, R.color.login_bg_top)
    private val bottom = ContextCompat.getColor(context, R.color.login_bg_bottom)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shaders = HashMap<Orb, RadialGradient>()
    private var wash: LinearGradient? = null
    private var turn = 0f

    private val drift = ValueAnimator.ofFloat(0f, (2 * Math.PI).toFloat()).apply {
        duration = 22_000
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            turn = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        wash = LinearGradient(0f, 0f, 0f, h.toFloat(), top, bottom, Shader.TileMode.CLAMP)
        shaders.clear()
        val reach = maxOf(w, h).toFloat()
        // Each blob is drawn around (0, 0) and moved with the canvas, so no shader is made per frame
        orbs.forEach { shaders[it] = RadialGradient(0f, 0f, it.size * reach, it.colour, 0x00FFFFFF and it.colour, Shader.TileMode.CLAMP) }
    }

    override fun onDraw(canvas: Canvas) {
        paint.shader = wash
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        val reach = maxOf(width, height).toFloat()
        orbs.forEach { orb ->
            val shader = shaders[orb] ?: return@forEach
            val sway = reach * 0.04f
            canvas.save()
            canvas.translate(
                orb.x * width + sin(turn + orb.phase) * sway,
                orb.y * height + cos(turn * 0.8f + orb.phase) * sway
            )
            paint.shader = shader
            canvas.drawCircle(0f, 0f, orb.size * reach, paint)
            canvas.restore()
        }
        paint.shader = null
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!drift.isStarted) drift.start()
    }

    override fun onDetachedFromWindow() {
        drift.cancel()
        super.onDetachedFromWindow()
    }
}
