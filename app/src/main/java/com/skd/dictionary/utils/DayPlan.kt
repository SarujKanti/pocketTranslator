package com.skd.dictionary.utils

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.skd.dictionary.R
import com.skd.dictionary.fragment.HomePlace
import java.util.Calendar

/** What the Home screen suggests for each day of the week, so every day has its own little theme. */
object DayPlan {

    /** One day. Its circle takes turns through [pictures], or through [letters] when it has those. */
    data class Day(
        val place: HomePlace,
        @StringRes val name: Int,
        @StringRes val theme: Int,
        @StringRes val invite: Int,
        @DrawableRes val pictures: List<Int> = emptyList(),
        val letters: List<String> = emptyList(),
    )

    /** The plan for [weekday], one of [Calendar]'s SUNDAY to SATURDAY. */
    fun of(weekday: Int): Day = when (weekday) {
        Calendar.MONDAY -> Day(
            HomePlace.ENGLISH, R.string.day_monday, R.string.day_theme_abc, R.string.day_invite_abc,
            letters = listOf("A", "B", "C"),
        )
        Calendar.TUESDAY -> Day(
            HomePlace.NUMBERS, R.string.day_tuesday, R.string.day_theme_maths, R.string.day_invite_maths,
            letters = listOf("1", "2", "3"),
        )
        Calendar.WEDNESDAY -> Day(
            HomePlace.RHYMES, R.string.day_wednesday, R.string.day_theme_rhymes, R.string.day_invite_rhymes,
            pictures = listOf(R.drawable.word_drum, R.drawable.word_moon, R.drawable.word_umbrella),
        )
        Calendar.THURSDAY -> Day(
            HomePlace.WORDS, R.string.day_thursday, R.string.day_theme_words, R.string.day_invite_words,
            pictures = listOf(R.drawable.word_apple, R.drawable.word_ball, R.drawable.word_cat),
        )
        Calendar.FRIDAY -> Day(
            HomePlace.STORIES, R.string.day_friday, R.string.day_theme_stories, R.string.day_invite_stories,
            pictures = listOf(R.drawable.word_book, R.drawable.word_lion, R.drawable.word_rabbit),
        )
        Calendar.SATURDAY -> Day(
            HomePlace.CHARTS, R.string.day_saturday, R.string.day_theme_charts, R.string.day_invite_charts,
            pictures = listOf(
                R.drawable.chart_animals_lion, R.drawable.chart_birds_peacock,
                R.drawable.chart_fruits_mango, R.drawable.chart_vehicles_car,
            ),
        )
        else -> Day(
            HomePlace.COLOURING, R.string.day_sunday, R.string.day_theme_colouring, R.string.day_invite_colouring,
            pictures = listOf(R.drawable.word_rainbow, R.drawable.word_butterfly, R.drawable.word_kite),
        )
    }
}
