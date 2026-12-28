package com.skd.dictionary.utils

import android.content.Context
import java.util.Calendar
import kotlin.random.Random

/**
 * Remembers on the phone which questions a child has had, bank by bank (a subject, a level and a
 * language), so a question does not come back until the whole bank has been used; then the bank
 * starts over. Each day the questions come in a new order. Nothing leaves the phone.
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
     * Picks [count] questions of [all] in today's order and marks them as had. Ones this child has
     * not had come first; when too few are left, old ones make up the number and the bank starts
     * over, so a game is never empty while new questions have not arrived.
     */
    fun <T> fresh(context: Context, bank: String, all: List<T>, count: Int, key: (T) -> String): List<T> {
        if (all.isEmpty()) return emptyList()
        val random = Random(today(bank).nextLong() + System.nanoTime() % 1000)
        val (picked, startOver) = pick(all, seen(context, bank), count, random, key)
        if (startOver) forget(context, bank)
        mark(context, bank, picked.map(key))
        return picked
    }

    /** The questions for a round, and whether the bank has been used up and starts over. */
    fun <T> pick(all: List<T>, had: Set<String>, count: Int, random: Random, key: (T) -> String): Pair<List<T>, Boolean> {
        val (old, new) = all.partition { key(it) in had }
        val first = new.shuffled(random).take(count)
        if (first.size == count) return first to false
        return first + old.shuffled(random).take(count - first.size) to true
    }
}
