package com.skd.dictionary.view

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.ScrollView

/**
 * A scroll view that never grows past [maxShare] of the room its parent gives it, so the words
 * laid over a picture leave the rest of the picture to be seen. Longer words scroll.
 */
class CappedScrollView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    ScrollView(context, attrs) {

    var maxShare = if (id == com.skd.dictionary.R.id.letterGridScroll) 0.34f else 0.5f

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val room = MeasureSpec.getSize(heightMeasureSpec)
        val capped = MeasureSpec.makeMeasureSpec((room * maxShare).toInt(), MeasureSpec.AT_MOST)
        super.onMeasure(widthMeasureSpec, if (room > 0) capped else heightMeasureSpec)
    }
}
