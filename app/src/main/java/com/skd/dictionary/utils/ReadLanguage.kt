package com.skd.dictionary.utils

import android.content.Context
import com.skd.dictionary.constant.StringConstant
import java.util.Locale

/**
 * The language the Read tab is showing. Each language keeps its texts, games and voices in its own
 * folder under assets/read (read/en, read/hi, read/te). Pictures and background sounds that a
 * language does not have of its own are taken from English, so a retold story reuses the pictures
 * of the English one with the same file name.
 */
object ReadLanguage {

    /** English is the language the app was first written for; it keeps its coin locks. */
    const val ENGLISH = "en"
    private const val ENGLISH_NAME = "English"

    /** Language name as the Learn tab lists it, mapped to its folder. */
    private val folders = mapOf(
        ENGLISH_NAME to ENGLISH,
        StringConstant.HINDI to "hi",
        StringConstant.TELUGU to "te"
    )

    var code: String = ENGLISH
        private set

    val isEnglish get() = code == ENGLISH

    val root get() = "read/$code"

    val locale: Locale
        get() = when (code) {
            "hi" -> Locale("hi", "IN")
            "te" -> Locale("te", "IN")
            else -> Locale.US
        }

    fun isReady(languageName: String) = languageName in folders

    /** The folder code of [languageName]; English when it has nothing to read yet. */
    fun codeOf(languageName: String) = folders[languageName] ?: ENGLISH

    fun select(languageName: String) {
        code = folders[languageName] ?: ENGLISH
    }

    fun nameOf(code: String) = folders.entries.firstOrNull { it.value == code }?.key ?: ENGLISH_NAME

    /** The path of [relative] in this language's folder. */
    fun path(relative: String) = "$root/$relative"

    /** This language's copy of [relative] if it has one, otherwise the English one. */
    fun withFallback(context: Context, relative: String): String {
        val own = path(relative)
        if (isEnglish || exists(context, own)) return own
        return "read/$ENGLISH/$relative"
    }

    fun exists(context: Context, path: String): Boolean {
        val slash = path.lastIndexOf('/')
        val dir = if (slash < 0) "" else path.substring(0, slash)
        val file = path.substring(slash + 1)
        return try {
            context.assets.list(dir)?.contains(file) == true
        } catch (e: Exception) {
            false
        }
    }
}
