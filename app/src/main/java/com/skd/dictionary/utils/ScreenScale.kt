package com.skd.dictionary.utils

import android.content.Context
import android.content.res.Configuration
import kotlin.math.max
import kotlin.math.min

/**
 * Big tablets show the app at phone sizes, so text and buttons look tiny there.
 * On screens wider than 720dp everything is drawn a little larger (up to 1.3x),
 * while the screen still counts as a tablet (600dp or more) for tablet layouts.
 */
object ScreenScale {
    private const val START_DP = 720
    private const val TARGET_DP = 620f
    private const val MAX_SCALE = 1.3f

    fun scaleFor(smallestWidthDp: Int): Float =
        if (smallestWidthDp < START_DP) 1f else min(MAX_SCALE, smallestWidthDp / TARGET_DP)

    fun wrap(base: Context): Context {
        val res = base.resources
        val conf = Configuration(res.configuration)
        val scale = scaleFor(conf.smallestScreenWidthDp)
        if (scale <= 1f) return base
        conf.densityDpi = (res.displayMetrics.densityDpi * scale).toInt()
        conf.screenWidthDp = (conf.screenWidthDp / scale).toInt()
        conf.screenHeightDp = (conf.screenHeightDp / scale).toInt()
        conf.smallestScreenWidthDp = max(600, (conf.smallestScreenWidthDp / scale).toInt())
        return base.createConfigurationContext(conf)
    }
}
