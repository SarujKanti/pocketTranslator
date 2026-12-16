package com.skd.dictionary.utils

import android.graphics.Canvas
import android.graphics.Paint
import android.text.Layout
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ReplacementSpan
import androidx.emoji2.text.EmojiCompat
import kotlin.math.ceil

/**
 * Newer emoji on old Android. Text views made with AppCompat handle this by themselves;
 * these helpers cover text set on plain views and text drawn straight onto a canvas.
 */
object EmojiText {

    /** The text with any emoji this phone lacks swapped for drawable ones. */
    fun of(text: CharSequence): CharSequence = try {
        if (EmojiCompat.isConfigured() && EmojiCompat.get().loadState == EmojiCompat.LOAD_STATE_SUCCEEDED) {
            EmojiCompat.get().process(text) ?: text
        } else text
    } catch (e: RuntimeException) {
        text
    }

    private val layouts = object : LinkedHashMap<String, StaticLayout>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, StaticLayout>) = size > 48
    }

    /** Like Canvas.drawText, but emoji the phone lacks still show. */
    fun draw(canvas: Canvas, text: String, x: Float, baseline: Float, paint: Paint) {
        val done = of(text)
        if (done !is Spanned || done.getSpans(0, done.length, ReplacementSpan::class.java).isEmpty()) {
            canvas.drawText(text, x, baseline, paint)
            return
        }
        val key = "$text|${paint.textSize}|${paint.color}|${paint.alpha}"
        val layout = layouts.getOrPut(key) {
            val tp = TextPaint(paint).apply { textAlign = Paint.Align.LEFT }
            val width = ceil(Layout.getDesiredWidth(done, tp)).toInt().coerceAtLeast(1)
            StaticLayout.Builder.obtain(done, 0, done.length, tp, width).setIncludePad(false).build()
        }
        val width = layout.width.toFloat()
        val left = when (paint.textAlign) {
            Paint.Align.CENTER -> x - width / 2f
            Paint.Align.RIGHT -> x - width
            else -> x
        }
        canvas.save()
        canvas.translate(left, baseline - layout.getLineBaseline(0))
        layout.draw(canvas)
        canvas.restore()
    }
}
