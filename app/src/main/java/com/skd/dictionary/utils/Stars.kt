package com.skd.dictionary.utils

import android.content.Context

/** Every star the child has won: letters and school lessons finished, and the best stars of the number and word games. */
object Stars {
    /** A badge for every this many stars. */
    const val PER_BADGE = 10

    fun total(context: Context): Int =
        AppSettings(context).let { it.stars() + it.lessonStars() } + listOf("wordbloom_numbers", "wordbloom_play").sumOf { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).all.entries
                .filter { it.key.startsWith("stars_") }
                .sumOf { it.value as? Int ?: 0 }
        }
}
