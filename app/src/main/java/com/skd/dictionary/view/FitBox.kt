package com.skd.dictionary.view

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout

/**
 * Holds game content and shrinks it, evenly, when it is taller or wider than the room it has.
 * On small phones every answer then stays on the screen, with nothing cut off at the bottom
 * and nothing hidden under the reading buddy. On big screens nothing changes. Touches follow
 * the shrunk content, because Android maps them through each view's scale.
 */
class FitBox @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    /** How much the content was shrunk last time; 1 when it fits. */
    var fit = 1f
        private set

    /**
     * On a tablet the game is laid out at a phone's width and then drawn larger, evenly, so its
     * pictures and buttons fill the bigger screen instead of sitting small in its middle.
     */
    private fun grow(roomW: Int): Float {
        if (resources.configuration.smallestScreenWidthDp < 600) return 1f
        return (roomW / resources.displayMetrics.density / 440f).coerceIn(1f, 1.6f)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
        val g = grow((w - paddingLeft - paddingRight).coerceAtLeast(0))
        // Never wider than is comfortable: a tablet on its side keeps the game in the middle
        val widest = (WIDEST_DP * resources.displayMetrics.density).toInt()
        val roomW = minOf(((w - paddingLeft - paddingRight).coerceAtLeast(0) / g).toInt(), widest)
        val roomH = ((h - paddingTop - paddingBottom).coerceAtLeast(0) / g).toInt()
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            if (c.visibility == View.GONE) continue
            c.measure(
                MeasureSpec.makeMeasureSpec(roomW, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
            )
            // A child tagged "stretch" fills the room when it is shorter than the room.
            if (c.tag == "stretch" && c.measuredHeight < roomH) {
                c.measure(
                    MeasureSpec.makeMeasureSpec(roomW, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(roomH, MeasureSpec.EXACTLY),
                )
            }
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val roomW = (width - paddingLeft - paddingRight).coerceAtLeast(1)
        val roomH = (height - paddingTop - paddingBottom).coerceAtLeast(1)
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            if (c.visibility == View.GONE) continue
            val cw = c.measuredWidth
            val ch = c.measuredHeight
            val s = scaleFor(cw, ch, roomW, roomH, grow(roomW))
            fit = s
            val x = paddingLeft + (roomW - cw) / 2
            // Fits: centre it in the room. Too tall: start at the top, shrunk from its top middle.
            val y = if (s >= 1f) paddingTop + ((roomH - ch * s) / 2).toInt() else paddingTop
            c.layout(x, y, x + cw, y + ch)
            c.pivotX = cw / 2f
            c.pivotY = 0f
            c.scaleX = s
            c.scaleY = s
        }
    }

    companion object {
        private const val WIDEST_DP = 520

        /** The scale that makes a [cw] by [ch] block fit in [roomW] by [roomH]; never more than 1. */
        fun scaleFor(cw: Int, ch: Int, roomW: Int, roomH: Int, most: Float = 1f): Float {
            if (cw <= 0 || ch <= 0) return 1f
            return minOf(most, roomW.toFloat() / cw, roomH.toFloat() / ch)
        }
    }
}
