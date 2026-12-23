package com.skd.dictionary.utils

import android.content.Context
import java.util.Calendar
import kotlin.random.Random

/**
 * Remembers on the phone which questions a child has had, bank by bank (a subject, a level and a
 * language), so a question does not come back until the whole bank has been used. Each day the
 * fresh questions come in a new order. Nothing leaves the phone.
 */
object QuestionDiary {
    private const val PREFS = "question_diary"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun seen(context: Context, bank: String): Set<String> =
        prefs(context).getStringSet("seen_$bank", emptySet()).orEmpty()

    fun mark(context: Context, bank: String, keys: Collection<String>) {
        if (keys.isEmpty()) return
        val now = seen(context, bank) + keys
        prefs(context).edit().putStringSet("seen_$bank", now).apply()
    }

    fun forget(context: Context, bank: String) {
        prefs(context).edit().remove("seen_$bank").apply()
    }

    /** A random order that is the same all day and different the next day, per bank. */
    fun today(bank: String): Random {
        val c = Calendar.getInstance()
        val day = c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR)
        return Random(day * 31 + bank.hashCode())
    }

    /**
     * Picks [count] questions of [all] that this child has not had yet, in today's order, and
     * marks them as had. When fewer than [count] are left, the bank starts over (the ones not yet
     * had still come first).
     */
    fun <T> fresh(context: Context, bank: String, all: List<T>, count: Int, key: (T) -> String): List<T> {
        if (all.isEmpty()) return emptyList()
        val random = Random(today(bank).nextLong() + System.nanoTime() % 1000)
        val had = seen(context, bank)
        val unseen = all.filter { key(it) !in had }.shuffled(random)
        val picked = if (unseen.size >= count) {
            unseen.take(count)
        } else {
            // The bank is used up: start it again, after the last few that were still new
            forget(context, bank)
            val keys = unseen.map(key).toSet()
            unseen + all.filter { key(it) !in keys }.shuffled(random).take(count - unseen.size)
        }
        mark(context, bank, picked.map(key))
        return picked
    }
}
