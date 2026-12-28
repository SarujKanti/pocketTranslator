package com.skd.dictionary.utils

import android.content.Context
import java.util.Calendar

/**
 * The daily play time a parent can set. The time the app is on screen is counted for each day, on
 * this phone only. When it reaches the limit the child is asked to rest; a grown-up can give more.
 */
object ScreenTime {
    private const val PREFS = "screen_time"
    /** What the Settings row offers, in minutes; 0 is no limit. */
    val CHOICES = listOf(0, 15, 30, 45, 60)
    const val EXTRA_MINUTES = 15

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun today() = Calendar.getInstance().let { it.get(Calendar.YEAR) * 1000 + it.get(Calendar.DAY_OF_YEAR) }

    private fun used(context: Context): Long =
        prefs(context).let { if (it.getInt("day", 0) == today()) it.getLong("used", 0) else 0 }

    private fun extra(context: Context): Long =
        prefs(context).let { if (it.getInt("day", 0) == today()) it.getLong("extra", 0) else 0 }

    private fun save(context: Context, used: Long, extra: Long) {
        prefs(context).edit().putInt("day", today()).putLong("used", used).putLong("extra", extra).apply()
    }

    fun add(context: Context, seconds: Long) = save(context, used(context) + seconds, extra(context))

    /** A grown-up gives [EXTRA_MINUTES] more, counted from now. */
    fun extend(context: Context) {
        val limit = AppSettings(context).playMinutes * 60L
        val used = used(context)
        save(context, used, maxOf(0, used - limit) + EXTRA_MINUTES * 60L)
    }

    fun isOver(context: Context) = over(AppSettings(context).playMinutes, used(context), extra(context))

    fun over(limitMinutes: Int, usedSeconds: Long, extraSeconds: Long) =
        limitMinutes > 0 && usedSeconds >= limitMinutes * 60L + extraSeconds
}
