package com.skd.dictionary.utils

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.random.Random

/**
 * Paints new pictures for "Create my story" with AI Horde, a free picture maker run by volunteers
 * that needs no account and no key.
 *
 * Only the fixed, kid-safe description from [StoryMaker.picturePrompt] is sent: never the child's
 * name or anything typed. Adult pictures are switched off and blurred out by the service, and a
 * picture it marks as censored is thrown away. When the service is busy or slow, nothing is shown
 * and the story keeps its ready-made picture.
 */
class LivePainter {

    @Volatile private var round = 0
    private val asked = mutableListOf<String>()

    /**
     * Asks for one picture for each description, on a background thread, and calls [onPicture]
     * (on that thread) for each one that arrives within [giveUpMs], then [onDone] once nothing more
     * will come (straight away when the phone is offline). A newer [paint] or [stop] cancels the
     * older pictures, and then neither is called.
     */
    fun paint(
        prompts: List<String?>,
        giveUpMs: Long = GIVE_UP_MS,
        onDone: () -> Unit = {},
        onPicture: (page: Int, Bitmap) -> Unit,
    ) {
        stop()
        val mine = ++round
        Thread {
            val jobs = prompts.mapIndexedNotNull { page, prompt ->
                if (prompt == null || mine != round) return@mapIndexedNotNull null
                val id = try { ask(prompt) } catch (e: Exception) { null } ?: return@mapIndexedNotNull null
                if (mine != round) {
                    cancel(listOf(id))
                    return@mapIndexedNotNull null
                }
                synchronized(asked) { asked += id }
                page to id
            }.toMutableList()
            val end = System.currentTimeMillis() + giveUpMs
            while (jobs.isNotEmpty() && mine == round && System.currentTimeMillis() < end) {
                Thread.sleep(POLL_MS)
                val each = jobs.iterator()
                while (each.hasNext()) {
                    if (mine != round) break
                    val (page, id) = each.next()
                    val done = try { isDone(id) } catch (e: Exception) { null }
                    if (done == true) {
                        each.remove()
                        val bitmap = try { fetch(id) } catch (e: Exception) { null }
                        if (bitmap != null && mine == round) onPicture(page, bitmap)
                    } else if (done == null) {
                        each.remove() // the service forgot it, or it failed
                    }
                }
            }
            if (mine == round) {
                cancelAll()
                onDone()
            }
        }.start()
    }

    /** Stops waiting and lets the service know the pictures are no longer wanted. */
    fun stop() {
        round++
        // Take the old pictures off the list now, so a newer round's pictures are never cancelled
        val ids = synchronized(asked) { asked.toList().also { asked.clear() } }
        if (ids.isNotEmpty()) Thread { cancel(ids) }.start()
    }

    private fun cancelAll() = cancel(synchronized(asked) { asked.toList().also { asked.clear() } })

    private fun cancel(ids: List<String>) {
        ids.forEach { id -> try { call("DELETE", "/generate/status/$id", null) } catch (e: Exception) { } }
    }

    private fun ask(prompt: String): String? {
        val body = JSONObject()
            .put("prompt", prompt)
            .put("params", JSONObject()
                .put("width", 640).put("height", 384)
                .put("steps", 4).put("cfg_scale", 1).put("sampler_name", "k_euler")
                .put("seed", Random.nextInt(1, 1_000_000_000).toString()).put("n", 1))
            .put("models", JSONArray().put(MODEL))
            .put("nsfw", false).put("censor_nsfw", true)
            .put("r2", true).put("shared", false)
            .put("slow_workers", true)
        return call("POST", "/generate/async", body)?.optString("id")?.takeIf { it.isNotBlank() }
    }

    /** True when the picture is ready, false while it is still waiting, null if it is gone. */
    private fun isDone(id: String): Boolean? {
        val check = call("GET", "/generate/check/$id", null) ?: return null
        if (check.optBoolean("faulted") || !check.optBoolean("is_possible", true)) return null
        return check.optBoolean("done")
    }

    private fun fetch(id: String): Bitmap? {
        val generations = call("GET", "/generate/status/$id", null)?.optJSONArray("generations") ?: return null
        val g = generations.optJSONObject(0) ?: return null
        if (g.optBoolean("censored")) return null
        val img = g.optString("img")
        val bytes = when {
            img.startsWith("https://") -> download(img)
            img.isNotBlank() -> Base64.decode(img, Base64.DEFAULT)
            else -> null
        } ?: return null
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    private fun download(address: String): ByteArray? {
        val connection = URL(address).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            if (connection.responseCode != 200) null
            else connection.inputStream.use { it.readBytes().takeIf { b -> b.size < MAX_BYTES } }
        } finally {
            connection.disconnect()
        }
    }

    private fun call(method: String, path: String, body: JSONObject?): JSONObject? {
        val connection = URL(API + path).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = method
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("apikey", ANONYMOUS)
            connection.setRequestProperty("Client-Agent", "wordbloom-android:1:anon")
            connection.setRequestProperty("Accept", "application/json")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            if (connection.responseCode !in 200..299) null
            else JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val API = "https://aihorde.net/api/v2"
        /** AI Horde's shared "anonymous" key: no account, lowest place in the queue. */
        private const val ANONYMOUS = "0000000000"
        private const val MODEL = "Flux.1-Schnell fp8 (Compact)"
        const val GIVE_UP_MS = 75_000L
        private const val POLL_MS = 4_000L
        private const val MAX_BYTES = 8 * 1024 * 1024
    }
}
