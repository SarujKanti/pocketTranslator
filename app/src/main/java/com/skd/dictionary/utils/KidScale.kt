package com.skd.dictionary.utils

import android.content.Context
import android.content.res.Configuration

/**
 * Keeps the app's letters within the size its screens are laid out for. A phone set to very big
 * letters still gets bigger letters, up to [MAX_FONT], but the cards, buttons and charts no longer
 * spill off the screen or cut their words.
 */
object KidScale {
    const val MAX_FONT = 1.15f

    fun wrap(base: Context): Context {
        val now = base.resources.configuration
        if (now.fontScale <= MAX_FONT) return base
        val capped = Configuration(now).apply { fontScale = MAX_FONT }
        return base.createConfigurationContext(capped)
    }
}
