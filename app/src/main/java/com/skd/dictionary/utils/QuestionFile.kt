package com.skd.dictionary.utils

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.concurrent.Executors

/**
 * The questions of the Numbers games, the word games (Play) and the Quiz come only from the
 * question file on the app's GitHub page, as the user chose: new questions are added there every
 * day, and the phone fetches them at most once a day and keeps them, so they also work offline
 * once fetched. Only the question files come down; nothing about the child goes up.
 *
 * The page has questions/index.txt, a line for each file with the day it last changed, then the
 * files: en/quiz_nursery.txt and the like (the app's quiz and play lines) and numbers/ukg_add.txt
 * (one Numbers round a line, see [parseNumberRound]).
 */
object QuestionFile {
    private const val TAG = "QuestionFile"
    const val BASE = "https://sarujkanti.github.io/pocketTranslator/questions/"
    private const val PREFS = "question_file"
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private fun folder(context: Context) = File(context.filesDir, "questions").apply { mkdirs() }

    /** The lines of file [path] ("en/quiz_lkg.txt") as last fetched, or none. */
    fun rows(context: Context, path: String): List<String> = try {
        File(folder(context), path).takeIf { it.exists() }?.readLines()
            ?.map { it.trimEnd() }?.filter { it.isNotBlank() && !it.startsWith("#") }.orEmpty()
    } catch (e: Exception) {
        emptyList()
    }

    /**
     * Fetches the files that changed since last time, once a day (or now, when [force]).
     * [done] runs on the main thread, with true when the files could be checked.
     */
    fun refresh(context: Context, force: Boolean = false, done: ((Boolean) -> Unit)? = null) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = Calendar.getInstance().let { it.get(Calendar.YEAR) * 1000 + it.get(Calendar.DAY_OF_YEAR) }
        if (!force && prefs.getInt("fetched_day", -1) == today) {
            done?.let { main.post { it(true) } }
            return
        }
        worker.execute {
            val ok = try {
                val index = fetch("index.txt")
                val dir = folder(app)
                val edit = prefs.edit()
                for (line in index.lines()) {
                    val cells = line.split("\t")
                    val path = cells.getOrNull(0)?.trim().orEmpty()
                    val version = cells.getOrNull(1)?.trim().orEmpty()
                    // Only plain names under the question folder are taken
                    if (!path.matches(Regex("[a-z]+/[a-z0-9_]+\\.txt"))) continue
                    val file = File(dir, path)
                    if (file.exists() && prefs.getString("v_$path", "") == version) continue
                    val text = fetch(path)
                    file.parentFile?.mkdirs()
                    val part = File(file.path + ".part")
                    part.writeText(text)
                    part.renameTo(file)
                    edit.putString("v_$path", version)
                }
                edit.putInt("fetched_day", today).apply()
                true
            } catch (e: Exception) {
                Log.w(TAG, "questions not fetched", e)
                false
            }
            done?.let { main.post { it(ok) } }
        }
    }

    private fun fetch(path: String): String {
        val connection = URL(BASE + path).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        connection.useCaches = false
        try {
            if (connection.responseCode != 200) error("HTTP ${connection.responseCode} for $path")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    /**
     * One Numbers round from a line of the question file: cells split by tabs (game, prompt,
     * answers, right, said, after, thing, groups, sum, tap to count, groups are answers, take away,
     * train), lists split by "¦". A line that does not read right gives null.
     */
    fun parseNumberRound(line: String): NumberRound? = try {
        val c = line.split("\t")
        fun list(i: Int) = c.getOrNull(i).orEmpty().split("¦").filter { it.isNotEmpty() }
        val thing = list(6).takeIf { it.size == 3 }?.let { Countable(it[0], it[1], it[2]) }
        val answers = list(2)
        val right = c[3].toInt()
        if (answers.isEmpty() || right !in answers.indices) null else NumberRound(
            game = c[0], prompt = c[1], answers = answers, right = right, said = list(4), after = c[5],
            thing = thing, groups = list(7).map { it.toInt() }, sum = c.getOrNull(8).orEmpty(),
            tapToCount = c.getOrNull(9) == "1", groupsAreAnswers = c.getOrNull(10) == "1",
            takeAway = c.getOrNull(11)?.toIntOrNull() ?: 0, train = list(12),
        )
    } catch (e: Exception) {
        null
    }
}
