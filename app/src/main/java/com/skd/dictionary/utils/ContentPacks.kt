package com.skd.dictionary.utils

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.android.play.core.assetpacks.AssetPackException
import com.google.android.play.core.assetpacks.AssetPackLocation
import com.google.android.play.core.assetpacks.AssetPackManager
import com.google.android.play.core.assetpacks.AssetPackManagerFactory
import com.google.android.play.core.assetpacks.AssetPackState
import com.google.android.play.core.assetpacks.AssetPackStateUpdateListener
import com.google.android.play.core.assetpacks.model.AssetPackStatus
import java.io.File
import java.io.InputStream
import java.util.concurrent.CopyOnWriteArraySet

/**
 * The stories and rhymes of each class that are downloaded from Google Play when needed, like
 * Lingokids does, so the app itself stays small.
 *
 * tools/packs/split_packs.py moves each class's recordings into a Play download pack
 * (packs/read_<language>_<class>), keeping their paths, and lists the packs in
 * assets/read/packs.txt. A few starter recordings per class stay in the app. Pictures and texts
 * always stay in the app, so every title still shows and opens offline.
 *
 * Once a pack is on the phone, its files are read from the folder Play put them in ([file]).
 * A preview APK has no packs: it carries their files inside, so everything is found in the app's
 * own assets and nothing is downloaded. Google Play hosts the packs for free; nothing about the
 * child is sent when one is downloaded.
 */
object ContentPacks {

    /** Create my story's storyteller voice. */
    const val VOICE = "story_voice"
    /** The voice's file, in the app (preview) or in the [VOICE] pack. */
    const val VOICE_FILE = "tts/voice.onnx"

    /** One download pack: the stories and rhymes of [level] in [language], about [bytes] big. */
    data class Pack(val name: String, val language: String, val level: String, val bytes: Long)

    private var packs: List<Pack>? = null
    @Volatile private var locations: Map<String, AssetPackLocation>? = null
    private val listeners = CopyOnWriteArraySet<(AssetPackState) -> Unit>()
    private var listening = false

    private val update = AssetPackStateUpdateListener { state ->
        // A pack that has just arrived (or gone) moves the files
        if (state.status() == AssetPackStatus.COMPLETED || state.status() == AssetPackStatus.NOT_INSTALLED) {
            locations = null
        }
        listeners.forEach { it(state) }
    }

    private fun manager(context: Context): AssetPackManager =
        AssetPackManagerFactory.getInstance(context.applicationContext)

    /** The class packs listed in assets/read/packs.txt. */
    fun all(context: Context): List<Pack> = packs ?: try {
        context.assets.open("read/packs.txt").bufferedReader().useLines { lines ->
            lines.map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .mapNotNull { line ->
                    val p = line.split("|").map { it.trim() }
                    if (p.size < 4) null else Pack(p[0], p[1], p[2], p[3].toLongOrNull() ?: 0L)
                }
                .toList()
        }
    } catch (e: Exception) {
        emptyList()
    }.also { packs = it }

    /** The pack of the stories and rhymes of class [level] in [language], when there is one. */
    fun forLevel(context: Context, language: String, level: String): Pack? =
        all(context).firstOrNull { it.language == language && it.level == level }

    /** True when pack [name]'s files can be read now: downloaded, or inside a preview APK. */
    fun isReady(context: Context, name: String): Boolean {
        val marker = if (name == VOICE) VOICE_FILE else "read/packs/$name"
        return inApp(context, marker) || file(context, marker) != null
    }

    /** True when [path] is in the app's own assets. */
    fun inApp(context: Context, path: String): Boolean = try {
        context.assets.open(path).close()
        true
    } catch (e: Exception) {
        false
    }

    /** True when [path] can be read, from the app or from a downloaded pack. */
    fun exists(context: Context, path: String) = inApp(context, path) || file(context, path) != null

    /** [path] from the app, or else from a downloaded pack; null when neither has it. */
    fun open(context: Context, path: String): InputStream? = try {
        context.assets.open(path)
    } catch (e: Exception) {
        file(context, path)?.inputStream()
    }

    /** The file of asset [path] in a downloaded pack, or null. */
    fun file(context: Context, path: String): File? {
        for (location in locations(context).values) {
            val root = location.assetsPath() ?: continue
            val file = File(root, path)
            if (file.isFile) return file
        }
        return null
    }

    private fun locations(context: Context): Map<String, AssetPackLocation> = locations ?: try {
        manager(context).packLocations.orEmpty()
    } catch (e: Throwable) {
        // No Play Store on this phone, or a preview: no packs
        emptyMap()
    }.also { locations = it }

    /** Calls [listener] on the main thread as packs download. */
    fun addListener(context: Context, listener: (AssetPackState) -> Unit) {
        listen(context)
        listeners += listener
    }

    /** Hears every pack's progress, so a pack that arrives is found at once. */
    private fun listen(context: Context) {
        if (listening) return
        try {
            manager(context).registerListener(update)
            listening = true
        } catch (e: Throwable) {
            // No Play Store here
        }
    }

    fun removeListener(listener: (AssetPackState) -> Unit) {
        listeners -= listener
    }

    /**
     * Starts downloading [names]. [onFail] gets Play's error code when it can't start (no
     * internet, or the app was not installed from Google Play).
     */
    fun download(context: Context, names: List<String>, onFail: (Int) -> Unit = {}) {
        if (names.isEmpty()) return
        listen(context)
        try {
            manager(context).fetch(names)
                .addOnFailureListener { e -> onFail((e as? AssetPackException)?.errorCode ?: -1) }
        } catch (e: Throwable) {
            onFail(-1)
        }
    }

    /**
     * Quietly gets class [level] of [language] on the phone when on Wi-Fi, so it is ready to be
     * read aloud before it is opened. On mobile data nothing is downloaded without asking.
     */
    fun prefetch(context: Context, language: String, level: String) {
        val pack = forLevel(context, language, level) ?: return
        if (!isReady(context, pack.name) && onWifi(context)) download(context, listOf(pack.name))
    }

    /** Deletes downloaded pack [name] from the phone; [done] runs when it is gone. */
    fun remove(context: Context, name: String, done: () -> Unit) {
        try {
            manager(context).removePack(name).addOnCompleteListener {
                locations = null
                done()
            }
        } catch (e: Throwable) {
            done()
        }
    }

    /** The download state of [names] (size, how far along), for Settings' downloads list. */
    fun states(context: Context, names: List<String>, done: (Map<String, AssetPackState>) -> Unit) {
        try {
            manager(context).getPackStates(names)
                .addOnSuccessListener { done(it.packStates()) }
                .addOnFailureListener { done(emptyMap()) }
        } catch (e: Throwable) {
            done(emptyMap())
        }
    }

    /**
     * When Play waits for Wi-Fi or asks before a big download on mobile data, shows Play's own
     * question so a grown-up can say yes.
     */
    @Suppress("DEPRECATION")
    fun askIfNeeded(activity: Activity, state: AssetPackState) {
        if (state.status() == AssetPackStatus.WAITING_FOR_WIFI ||
            state.status() == AssetPackStatus.REQUIRES_USER_CONFIRMATION
        ) {
            try {
                manager(activity).showConfirmationDialog(activity)
            } catch (e: Throwable) {
                // Play can't ask here; the download waits for Wi-Fi
            }
        }
    }

    /** True on Wi-Fi or another connection that isn't paid by the megabyte. */
    fun onWifi(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    /** "12 MB", rounded up, for a download's size. */
    fun megabytes(bytes: Long): String = "${((bytes + 999_999) / 1_000_000).coerceAtLeast(1)} MB"
}
