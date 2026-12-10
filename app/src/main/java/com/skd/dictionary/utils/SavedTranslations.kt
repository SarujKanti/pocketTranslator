package com.skd.dictionary.utils

import android.content.Context
import com.google.gson.Gson
import com.google.gson.JsonSyntaxException

/** A finished translation. [source] and [target] are language names. */
data class SavedTranslation(
    val source: String,
    val target: String,
    val text: String,
    val translation: String
)

/** The translations the user bookmarked, newest first, kept on the device. */
class SavedTranslations(context: Context) {

    private val prefs = context.getSharedPreferences("saved_translations", Context.MODE_PRIVATE)

    fun all(): List<SavedTranslation> = fromJson(prefs.getString(KEY_ITEMS, null))

    fun add(item: SavedTranslation) = store(added(all(), item))

    fun remove(item: SavedTranslation) = store(all() - item)

    fun clear() = store(emptyList())

    private fun store(items: List<SavedTranslation>) {
        prefs.edit().putString(KEY_ITEMS, toJson(items)).apply()
    }

    companion object {
        private const val KEY_ITEMS = "items"
        const val LIMIT = 100

        /** [items] with [item] on top, without repeats, and no longer than [LIMIT]. */
        fun added(items: List<SavedTranslation>, item: SavedTranslation): List<SavedTranslation> =
            (listOf(item) + items.filter { it != item }).take(LIMIT)

        fun toJson(items: List<SavedTranslation>): String = Gson().toJson(items)

        /** Reads what [toJson] wrote. Anything unreadable counts as nothing saved. */
        fun fromJson(json: String?): List<SavedTranslation> {
            if (json.isNullOrEmpty()) return emptyList()
            return try {
                Gson().fromJson(json, Array<SavedTranslation>::class.java)?.toList().orEmpty()
            } catch (e: JsonSyntaxException) {
                emptyList()
            }
        }
    }
}
