package com.skd.dictionary.utils

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

/** The choices made in Settings, remembered between launches. */
class AppSettings(context: Context) {

    private val prefs =
        context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** One of AppCompatDelegate's MODE_NIGHT_* values; by default the app follows the device. */
    var themeMode: Int
        get() = prefs.getInt(KEY_THEME, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        set(value) = prefs.edit().putInt(KEY_THEME, value).apply()

    /** How thick the Learn tab's pencil draws, from 1 (finest) to [PENCIL_LEVELS]. */
    var pencilThickness: Int
        get() = prefs.getInt(KEY_PENCIL, DEFAULT_PENCIL).coerceIn(1, PENCIL_LEVELS)
        set(value) = prefs.edit().putInt(KEY_PENCIL, value).apply()

    /** Which way the Learn tab is used: [MODE_PLAY], [MODE_TRACE] or [MODE_WRITE]. */
    var learnMode: Int
        get() = prefs.getInt(KEY_MODE, MODE_PLAY).coerceIn(MODE_PLAY, MODE_WRITE)
        set(value) = prefs.edit().putInt(KEY_MODE, value).apply()

    /** True once the welcome screen has been left, by signing in or skipping. */
    var welcomeSeen: Boolean
        get() = prefs.getBoolean("welcome_seen", false)
        set(value) = prefs.edit().putBoolean("welcome_seen", value).apply()

    /** True while the Learn tab's Advance switch is on: the Indian languages, with Trace and Write. */
    var advanceLearn: Boolean
        get() = prefs.getBoolean("advance_learn", false)
        set(value) = prefs.edit().putBoolean("advance_learn", value).apply()

    /** The Indian language last picked there, as its place in the list of alphabets. */
    var advanceLanguage: Int
        get() = prefs.getInt("advance_language", 1)
        set(value) = prefs.edit().putInt("advance_language", value).apply()

    /** The child's class: 0 Nursery, 1 LKG, 2 UKG. */
    var classIndex: Int
        get() = prefs.getInt("class_index", 0).coerceIn(0, 2)
        set(value) = prefs.edit().putInt("class_index", value).apply()

    /** The daily play time a parent has set, in minutes; 0 is no limit. */
    var playMinutes: Int
        get() = prefs.getInt("play_minutes", 0)
        set(value) = prefs.edit().putInt("play_minutes", value).apply()

    /** The story ("story") or rhyme ("poem") last opened in a class: where the child stopped. */
    /** The School English lessons finished in a class, by id. Each is worth a star. */
    fun doneLessons(level: String): Set<String> = prefs.getStringSet("school_$level", emptySet()).orEmpty()

    fun lessonDone(level: String, id: String) {
        val done = doneLessons(level)
        if (id !in done) prefs.edit().putStringSet("school_$level", done + id).apply()
    }

    fun lessonStars(): Int = prefs.all.entries
        .filter { it.key.startsWith("school_") }
        .sumOf { (it.value as? Set<*>)?.size ?: 0 }

    fun lastRead(kind: String, level: String): String? = prefs.getString("last_${kind}_$level", null)

    fun setLastRead(kind: String, level: String, title: String) =
        prefs.edit().putString("last_${kind}_$level", title).apply()

    /** The toy the child drives in Play mode, by name. */
    var toyName: String
        get() = prefs.getString(KEY_TOY, null) ?: "Car"
        set(value) = prefs.edit().putString(KEY_TOY, value).apply()

    /** How a story book looks: a comic book (true) or a picture book like a school reader. */
    var comicStory: Boolean
        get() = prefs.getBoolean(KEY_COMIC, true)
        set(value) = prefs.edit().putBoolean(KEY_COMIC, value).apply()

    /** True when a poem starts again each time it ends. */
    var repeatPoem: Boolean
        get() = prefs.getBoolean(KEY_REPEAT, false)
        set(value) = prefs.edit().putBoolean(KEY_REPEAT, value).apply()

    /** The poems marked with a heart, by file name. */
    val favouritePoems: Set<String>
        get() = prefs.getStringSet(KEY_FAVOURITES, emptySet()).orEmpty()

    /** Gives [poem] a heart, or takes it away. Returns true if it has one now. */
    fun toggleFavourite(poem: String): Boolean {
        val liked = favouritePoems
        // The stored set must be a new one: changes to the one read back are not saved.
        prefs.edit().putStringSet(KEY_FAVOURITES, if (poem in liked) liked - poem else liked + poem).apply()
        return poem !in liked
    }

    /** The letters of [alphabet] the child has finished in Play mode. */
    fun finishedLetters(alphabet: String): Set<String> =
        prefs.getStringSet(KEY_DONE + alphabet, emptySet()).orEmpty()

    /** One star for each finished letter, over every alphabet. */
    fun stars(): Int = prefs.all.entries
        .filter { it.key.startsWith(KEY_DONE) }
        .sumOf { (it.value as? Set<*>)?.size ?: 0 }

    /** Remembers a finished letter. Returns true if it is the first time. */
    fun finish(alphabet: String, letter: String): Boolean {
        val done = finishedLetters(alphabet)
        if (letter in done) return false
        // The stored set must be a new one: changes to the one read back are not saved.
        prefs.edit().putStringSet(KEY_DONE + alphabet, done + letter).apply()
        return true
    }

    companion object {
        const val MODE_PLAY = 0
        const val MODE_TRACE = 1
        const val MODE_WRITE = 2

        const val PENCIL_LEVELS = 5
        const val DEFAULT_PENCIL = 3

        /** How much thicker or thinner than the middle level each level draws. */
        private val PENCIL_SCALES = floatArrayOf(0.45f, 0.7f, 1f, 1.4f, 1.8f)

        fun pencilScale(level: Int): Float = PENCIL_SCALES[level.coerceIn(1, PENCIL_LEVELS) - 1]

        private const val KEY_THEME = "theme_mode"
        private const val KEY_PENCIL = "pencil_thickness"
        private const val KEY_MODE = "learn_mode"
        private const val KEY_TOY = "toy"
        private const val KEY_REPEAT = "repeat_poem"
        private const val KEY_COMIC = "comic_story"
        private const val KEY_FAVOURITES = "favourite_poems"
        private const val KEY_DONE = "finished_"
    }
}
