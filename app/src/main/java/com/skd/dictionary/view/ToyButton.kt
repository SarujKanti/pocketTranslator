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
        // A low, wide button (under the board) has the name beside the toy; otherwise it goes below.
        val beside = width >= height * BESIDE_FROM

        // The pencil is tall and drawn from its tip; the others are wide and centred.
        val pencil = toy == Toy.Pencil
        val boxW = if (pencil) 66f else 82f
        val boxH = if (pencil) 76f else 60f
        val centerX = if (pencil) 25f else -3f
        val centerY = if (pencil) -32f else 0f

        val labelHeight = 14f * density
        val roomW = if (beside) 34f * density else width - 16f * density
        val roomH = if (beside) height - 12f * density else height - labelHeight - 10f * density
        val scale = min(roomW / boxW, roomH / boxH)

        // Where the middle of the toy and of the name go
        val gap = 6f * density
        val textWidth = labelPaint.measureText(label)
        val left = (width - (roomW + gap + textWidth)) / 2f
        val toyX = if (beside) left + roomW / 2f else width / 2f
        val toyY = if (beside) height / 2f else 5f * density + roomH / 2f
        val textX = if (beside) left + roomW + gap + textWidth / 2f else width / 2f
        val textY = if (beside) height / 2f - (labelPaint.ascent() + labelPaint.descent()) / 2f
        else height - 7f * density

        canvas.save()
        canvas.translate(toyX - centerX * scale, toyY - centerY * scale)
        canvas.scale(scale, scale)
        toy.draw(canvas)
        canvas.restore()

        canvas.drawText(label, textX, textY, labelPaint)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private companion object {
        /** How many times wider than tall a button is before the name moves beside the toy. */
        const val BESIDE_FROM = 1.6f
    }
}
