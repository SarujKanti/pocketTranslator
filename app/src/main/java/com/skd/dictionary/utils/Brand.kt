package com.skd.dictionary.utils

import android.content.Context
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import androidx.core.content.ContextCompat
import com.skd.dictionary.R

object Brand {
    /** The app's name in the logo's two colours: "Word" in blue, "Bloom" in yellow. */
    fun name(context: Context): CharSequence {
        val name = context.getString(R.string.app_name)
        return SpannableString(name).apply {
            val at = name.indexOf("Bloom")
            if (at >= 0) {
                setSpan(
                    ForegroundColorSpan(ContextCompat.getColor(context, R.color.brand_bloom)),
                    at, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }
    }
}
