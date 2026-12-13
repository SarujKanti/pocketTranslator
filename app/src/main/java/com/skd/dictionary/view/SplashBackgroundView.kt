package com.skd.dictionary.view

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import com.skd.dictionary.R
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The sky and garden behind the splash logo, made to fit any screen from one tall picture.
 *
 * The clouds stay at the top and the plants at the bottom, and the plain colour between them
 * stretches to fill the gap. A screen wider than the picture gets mirrored copies side by side,
 * so nothing is cut off or squashed when the phone is sideways.
 */
class SplashBackgroundView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {

    private val picture = BitmapFactory.decodeResource(
        resources, R.drawable.wordbloom_splash_bg, BitmapFactory.Options().apply { inScaled = false }
    )
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val source = Rect()
    private val target = Rect()

    override fun onDraw(canvas: Canvas) {
        // As wide as the screen, unless that would make the clouds and plants too tall for it
        val scale = min(width / picture.width.toFloat(), height / SHORTEST)
        val tile = (picture.width * scale).roundToInt()
        if (tile <= 0) return

        val skyBottom = (SKY_END * scale).roundToInt()
        val gardenTop = height - ((picture.height - GARDEN_START) * scale).roundToInt()

        // The picture as drawn sits against the right edge, so the sun stays in the corner
        var right = width
        var mirrored = false
        while (right > 0) {
            val left = right - tile
            canvas.save()
            if (mirrored) canvas.scale(-1f, 1f, left + tile / 2f, 0f)
            drawBand(canvas, 0, SKY_END, left, 0, right, skyBottom)
            drawBand(canvas, SKY_END, GARDEN_START, left, skyBottom, right, gardenTop)
            drawBand(canvas, GARDEN_START, picture.height, left, gardenTop, right, height)
            canvas.restore()
            right = left
            mirrored = !mirrored
        }
    }

    private fun drawBand(
        canvas: Canvas, from: Int, to: Int, left: Int, top: Int, right: Int, bottom: Int
    ) {
        source.set(0, from, picture.width, to)
        target.set(left, top, right, bottom)
        canvas.drawBitmap(picture, source, target, paint)
    }

    private companion object {
        // Rows of the picture: the clouds end above SKY_END and the plants start below GARDEN_START
        const val SKY_END = 450
        const val GARDEN_START = 1080
        /** The least height, in picture rows, that a screen is treated as having. */
        const val SHORTEST = 1000f
    }
}
