package com.skd.dictionary.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.skd.dictionary.R
import kotlin.math.min

/** A toy and its name on a card. The chosen toy's card is highlighted (see [isSelected]). */
class ToyButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var toy: Toy = Toy.Car
        set(value) {
            field = value
            contentDescription = context.getString(value.label)
            invalidate()
        }

    private val density = resources.displayMetrics.density

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_primary)
        textAlign = Paint.Align.CENTER
        textSize = 12f * density
        isFakeBoldText = true
    }

    init {
        setBackgroundResource(R.drawable.bg_toy)
        isClickable = true
        isFocusable = true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val label = context.getString(toy.label)
        val labelHeight = 14f * density
        val room = height - labelHeight - 10f * density

        // The pencil is tall and drawn from its tip; the others are wide and centred.
        val pencil = toy == Toy.Pencil
        val boxW = if (pencil) 66f else 82f
        val boxH = if (pencil) 76f else 60f
        val centerX = if (pencil) 25f else -3f
        val centerY = if (pencil) -32f else 0f
        val scale = min((width - 16f * density) / boxW, room / boxH)

        canvas.save()
        canvas.translate(width / 2f - centerX * scale, 6f * density + room / 2f - centerY * scale)
        canvas.scale(scale, scale)
        toy.draw(canvas)
        canvas.restore()

        canvas.drawText(label, width / 2f, height - 9f * density, labelPaint)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

}
