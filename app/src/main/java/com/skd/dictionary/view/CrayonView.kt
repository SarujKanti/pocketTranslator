package com.skd.dictionary.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

/** A wax crayon of [colour] standing in its tray; the [chosen] one stands taller. */
class CrayonView(context: Context, private val colour: Int) : View(context) {

    var chosen = false
        set(value) {
            field = value
            isSelected = value
            invalidate()
        }

    private val wax = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x55000000
        strokeJoin = Paint.Join.ROUND
        strokeWidth = resources.displayMetrics.density
    }
    private val tip = Path()
    private val body = RectF()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val rise = if (chosen) 0f else h * 0.16f
        val left = w * 0.12f
        val right = w * 0.88f
        val shoulder = rise + h * 0.24f

        // The sharpened point
        tip.reset()
        tip.moveTo(left, shoulder)
        tip.lineTo(w * 0.40f, rise + h * 0.04f)
        tip.quadTo(w * 0.5f, rise - h * 0.005f, w * 0.60f, rise + h * 0.04f)
        tip.lineTo(right, shoulder)
        tip.close()
        wax.color = colour
        canvas.drawPath(tip, wax)
        canvas.drawPath(tip, edge)

        // The stick, running out of the bottom of the tray
        body.set(left, shoulder, right, h + h * 0.1f)
        canvas.drawRoundRect(body, w * 0.1f, w * 0.1f, wax)
        // Light down one side makes it round
        wax.color = Color.WHITE
        wax.alpha = 60
        canvas.drawRect(left + w * 0.08f, shoulder, left + w * 0.22f, h, wax)
        wax.alpha = 255
        canvas.drawRoundRect(body, w * 0.1f, w * 0.1f, edge)

        // Its paper sleeve, two dark rings
        wax.color = Color.BLACK
        wax.alpha = 45
        canvas.drawRect(left, shoulder + h * 0.12f, right, shoulder + h * 0.16f, wax)
        canvas.drawRect(left, shoulder + h * 0.44f, right, shoulder + h * 0.48f, wax)
        wax.alpha = 255
    }
}
