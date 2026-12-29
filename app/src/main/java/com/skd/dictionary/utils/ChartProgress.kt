package com.skd.dictionary.utils

import android.content.Context

/** Which chart pictures the child has tapped and heard, kept on this phone. */
object ChartProgress {

    private const val PREFS = "chart_progress"
    private const val HEARD = "heard"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun heard(context: Context): Set<String> = prefs(context).getStringSet(HEARD, null).orEmpty().toSet()

    fun add(context: Context, id: String) {
        val now = heard(context)
        if (id !in now) prefs(context).edit().putStringSet(HEARD, now + id).apply()
    }

    /** How many of [pictures] are among those [heard]. */
    fun count(pictures: List<ChartPicture>, heard: Set<String>) = pictures.count { it.id in heard }
}
