package com.skd.dictionary.utils

import android.content.Context
import android.os.SystemClock
import org.json.JSONObject

/**
 * What the child does in the app, for the parents' report: time spent in each part, the stories
 * and rhymes opened, every game's and quiz's score with the best one, and the letters traced.
 * It is kept on this phone only and never sent anywhere.
 */
object KidRecord {
    private const val PREFS = "kid_record"

    /** The parts of the app timed for the report. */
    const val STORIES = "stories"
    const val RHYMES = "rhymes"
    const val COLOURING = "colouring"
    const val LETTERS = "letters"
    const val WORDS = "words"
    const val CHARTS = "charts"
    const val NUMBERS = "numbers"
    const val PLAY = "play"
    const val QUIZ = "quiz"
    const val CREATE = "create"

    private var part: String? = null
    private var since = 0L
    /** The part that was being timed when the app went to the background. */
    private var paused: String? = null

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun map(context: Context, name: String): JSONObject =
        try { JSONObject(prefs(context).getString(name, "{}") ?: "{}") } catch (e: Exception) { JSONObject() }

    private fun save(context: Context, name: String, value: JSONObject) {
        prefs(context).edit().putString(name, value.toString()).apply()
    }

    // ---- time ----------------------------------------------------------------------------------

    /** Starts timing [what]; whatever was timed before stops. */
    fun begin(context: Context, what: String) {
        if (part == what) return
        end(context)
        part = what
        since = SystemClock.elapsedRealtime()
    }

    /** Stops timing and adds the time to its part. */
    fun end(context: Context) {
        val what = part ?: return
        val seconds = (SystemClock.elapsedRealtime() - since) / 1000
        part = null
        // Very short visits and a screen left open for hours are not counted as time spent
        if (seconds < 3) return
        val time = map(context, "time")
        time.put(what, time.optLong(what) + seconds.coerceAtMost(MAX_VISIT_S))
        save(context, "time", time)
    }

    /** The app went to the background: the clock stops, and starts again when it comes back. */
    fun pause(context: Context) {
        paused = part
        end(context)
    }

    fun resume(context: Context) {
        paused?.let { begin(context, it) }
        paused = null
    }

    /** Seconds spent in each part, most first. */
    fun time(context: Context): List<Pair<String, Long>> {
        val time = map(context, "time")
        return time.keys().asSequence().map { it to time.optLong(it) }.sortedByDescending { it.second }.toList()
    }

    // ---- stories and rhymes ---------------------------------------------------------------------

    fun opened(context: Context, kind: String, title: String) {
        val list = map(context, "opened_$kind")
        list.put(title, list.optInt(title) + 1)
        save(context, "opened_$kind", list)
    }

    /** A story or rhyme was heard to its end. */
    fun finished(context: Context, kind: String, title: String) {
        val list = map(context, "finished_$kind")
        list.put(title, list.optInt(title) + 1)
        save(context, "finished_$kind", list)
    }

    fun finishedList(context: Context, kind: String): Map<String, Int> {
        val list = map(context, "finished_$kind")
        return list.keys().asSequence().associateWith { list.optInt(it) }
    }

    fun openedList(context: Context, kind: String): List<Pair<String, Int>> {
        val list = map(context, "opened_$kind")
        return list.keys().asSequence().map { it to list.optInt(it) }.sortedByDescending { it.second }.toList()
    }

    // ---- scores ---------------------------------------------------------------------------------

    /** One game's scores: how many times played, the last score and the best, out of [outOf]. */
    data class Score(val game: String, val label: String, val plays: Int, val last: Int, val best: Int, val outOf: Int)

    /** Saves a finished game's score; gives true when it is a new best. */
    fun score(context: Context, game: String, label: String, got: Int, outOf: Int): Boolean {
        val all = map(context, "scores")
        val old = all.optJSONObject(game)
        val best = old?.optInt("best", -1) ?: -1
        val entry = JSONObject()
            .put("label", label)
            .put("plays", (old?.optInt("plays") ?: 0) + 1)
            .put("last", got)
            .put("best", maxOf(best, got))
            .put("outOf", outOf)
        all.put(game, entry)
        save(context, "scores", all)
        return got > best
    }

    fun best(context: Context, game: String): Score? = scores(context).firstOrNull { it.game == game }

    fun scores(context: Context): List<Score> {
        val all = map(context, "scores")
        return all.keys().asSequence().mapNotNull { key ->
            val e = all.optJSONObject(key) ?: return@mapNotNull null
            Score(key, e.optString("label", key), e.optInt("plays"), e.optInt("last"), e.optInt("best"), e.optInt("outOf"))
        }.sortedBy { it.label }.toList()
    }

    // ---- letters --------------------------------------------------------------------------------

    fun traced(context: Context, alphabet: String, letter: String) {
        val all = map(context, "letters")
        val key = "$alphabet|$letter"
        all.put(key, all.optInt(key) + 1)
        save(context, "letters", all)
    }

    /** Letters traced, by alphabet: (alphabet, letter, times). */
    fun letters(context: Context): List<Triple<String, String, Int>> {
        val all = map(context, "letters")
        return all.keys().asSequence().map {
            val (alphabet, letter) = it.split("|", limit = 2).let { p -> p[0] to p.getOrElse(1) { "" } }
            Triple(alphabet, letter, all.optInt(it))
        }.sortedWith(compareBy({ it.first }, { it.second })).toList()
    }

    /** Clears the whole record, when a parent asks. */
    fun clear(context: Context) {
        part = null
        prefs(context).edit().clear().apply()
    }

    private const val MAX_VISIT_S = 2 * 60 * 60L
}
