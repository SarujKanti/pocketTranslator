package com.skd.dictionary.utils

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

/** The choices made on the settings sheet, remembered between launches. */
class AppSettings(context: Context) {

    private val prefs =
        context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** One of AppCompatDelegate's MODE_NIGHT_* values; by default the app follows the device. */
    var themeMode: Int
        get() = prefs.getInt(KEY_THEME, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        set(value) = prefs.edit().putInt(KEY_THEME, value).apply()

    /** How thick the Learn tab's pencil draws, from 1 (finest) to [PENCIL_LEVELS]. */
    var pencilThickness: Int
        get() = prefs.getInt(KEY_PENCIL, DEFAULT_PENCIL).coerceIn(1, PENCIL_LEVELS)
        set(value) = prefs.edit().putInt(KEY_PENCIL, value).apply()

    companion object {
        const val PENCIL_LEVELS = 5
        const val DEFAULT_PENCIL = 3

        /** How much thicker or thinner than the middle level each level draws. */
        private val PENCIL_SCALES = floatArrayOf(0.45f, 0.7f, 1f, 1.4f, 1.8f)

        fun pencilScale(level: Int): Float = PENCIL_SCALES[level.coerceIn(1, PENCIL_LEVELS) - 1]

        private const val KEY_THEME = "theme_mode"
        private const val KEY_PENCIL = "pencil_thickness"
    }
}
