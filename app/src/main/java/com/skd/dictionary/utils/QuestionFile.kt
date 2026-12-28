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
 * The questions of the Numbers games, the word games (Play) and the Quiz. A copy travels inside the
 * app (assets/questions), so there is always a game to play. New questions are added on the app's
 * GitHub page; the phone fetches them at most once a day, keeps them, and uses them from then on.
 * Fetching never holds a game up. Only the question files come down; nothing about the child goes up.
 *
 * The page has questions/index.txt, a line for each file with the day it last changed, then the
 * files: en/quiz_nursery.txt and the like (the app's quiz and play lines) and numbers/ukg_add.txt
 * (one Numbers round a line, see [parseNumberRound]).
 */
object QuestionFile {
    private const val TAG = "QuestionFile"
    const val BASE = "https://sarujkanti.github.io/pocketTranslator/questions/"

    /**
     * The same files at other addresses, tried in turn when one can't be reached: some mobile
     * networks and phones can't reach github.io, so the same branch is also read through jsDelivr's
     * free mirror and GitHub's raw file address.
     */
    private val MIRRORS = listOf(
        BASE,
        "https://cdn.jsdelivr.net/gh/SarujKanti/pocketTranslator@gh-pages/questions/",
        "https://raw.githubusercontent.com/SarujKanti/pocketTranslator/gh-pages/questions/",
    )

    /** Why the last fetch failed: the phone is offline, or the question page couldn't be reached. */
    enum class Problem { NONE, OFFLINE, UNREACHABLE }

    @Volatile var lastProblem = Problem.NONE
        private set
    private const val PREFS = "question_file"
    private val worker = Executors.newSingleThreadExecutor()
    private val main by lazy { Handler(Looper.getMainLooper()) }

    private fun folder(context: Context) = File(context.filesDir, "questions").apply { mkdirs() }

    /** The lines of file [path] ("en/quiz_lkg.txt"): as last fetched, else the app's own copy. */
    fun rows(context: Context, path: String): List<String> {
        val fetched = try {
            File(folder(context), path).takeIf { it.exists() }?.readLines().orEmpty()
        } catch (e: Exception) {
            emptyList()
        }
        return lines(fetched).ifEmpty { lines(bundled(context, path)) }
    }

    private fun bundled(context: Context, path: String): List<String> = try {
        context.assets.open("questions/$path").bufferedReader().use { it.readLines() }
    } catch (e: Exception) {
        emptyList()
    }

    private fun lines(all: List<String>) = all.map { it.trimEnd() }.filter { it.isNotBlank() && !it.startsWith("#") }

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
            var missed = false
            val ok = try {
                if (!online(app)) {
                    lastProblem = Problem.OFFLINE
                    error("offline")
                }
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
                    // One file that fails doesn't stop the others; it is tried again next time
                    val text = try { fetch(path) } catch (e: Exception) {
                        Log.w(TAG, "$path not fetched", e); missed = true; continue
                    }
                    file.parentFile?.mkdirs()
                    val part = File(file.path + ".part")
                    part.writeText(text)
                    if (!part.renameTo(file)) { file.writeText(text); part.delete() }
                    edit.putString("v_$path", version)
                }
                if (!missed) edit.putInt("fetched_day", today)
                edit.apply()
                lastProblem = Problem.NONE
                true
            } catch (e: Exception) {
                Log.w(TAG, "questions not fetched", e)
                if (lastProblem != Problem.OFFLINE) lastProblem = Problem.UNREACHABLE
                false
            }
            done?.let { main.post { it(ok) } }
        }
    }

    /** The file from the first address that answers. */
    private fun fetch(path: String): String {
        var last: Exception? = null
        for (base in MIRRORS) {
            try {
                return fetchFrom(base + path)
            } catch (e: Exception) {
                last = e
                Log.w(TAG, "$base$path: ${e.message}")
            }
        }
        throw last ?: IllegalStateException("no address for $path")
    }

    private fun fetchFrom(address: String): String {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 12_000
        connection.readTimeout = 25_000
        connection.useCaches = false
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "Wordbloom")
        try {
            if (connection.responseCode != 200) error("HTTP ${connection.responseCode}")
            val text = connection.inputStream.bufferedReader().use { it.readText() }
            if (text.isBlank()) error("empty")
            return text
        } finally {
            connection.disconnect()
        }
    }

    /** True when the phone has a network that reaches the internet. */
    fun online(context: Context): Boolean = try {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    } catch (e: Exception) {
        true
    }

    /**
     * Calls [done] on the main thread with the lines of file [path]: at once with what the phone
     * has, while today's files are fetched behind. Only a file the phone has no copy of is waited for.
     */
    fun ensure(context: Context, path: String, done: (List<String>) -> Unit) {
        val have = rows(context, path)
        if (have.isNotEmpty()) {
            done(have)
            refresh(context)
            return
        }
        refresh(context, force = true) { done(rows(context, path)) }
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
