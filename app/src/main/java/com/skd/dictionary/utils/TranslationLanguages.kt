package com.skd.dictionary.utils

import com.google.mlkit.nl.translate.TranslateLanguage
import java.util.Locale

/**
 * A language the home screen can translate from or into.
 *
 * @param code the on-device translator's code for it.
 * @param locale used for voice input and for reading text aloud.
 */
data class TranslationLanguage(
    val name: String,
    val nativeName: String,
    val code: String,
    val locale: Locale
)

/** English and the Indian languages. Any two of them can be paired. */
object TranslationLanguages {

    val english = TranslationLanguage("English", "English", TranslateLanguage.ENGLISH, Locale.US)

    private val nativeNames = mapOf(
        "Hindi" to "हिंदी",
        "Tamil" to "தமிழ்",
        "Telugu" to "తెలుగు",
        "Kannada" to "ಕನ್ನಡ",
        "Bengali" to "বাংলা",
        "Marathi" to "मराठी",
        "Gujarati" to "ગુજરાતી",
        "Urdu" to "اردو"
    )

    val all: List<TranslationLanguage> = listOf(english) +
        LanguageConstants.indianLanguages.map { (name, code) ->
            TranslationLanguage(name, nativeNames.getValue(name), code, Locale(code, "IN"))
        }

    /** The language with this name, or English if there is none. */
    fun named(name: String?): TranslationLanguage = all.firstOrNull { it.name == name } ?: english

    /**
     * The (from, to) pair after the user picks [picked] on one side. The two sides are
     * never the same: picking the other side's language swaps them.
     */
    fun choose(
        from: TranslationLanguage,
        to: TranslationLanguage,
        picked: TranslationLanguage,
        isSource: Boolean
    ): Pair<TranslationLanguage, TranslationLanguage> = when {
        isSource -> picked to (if (picked == to) from else to)
        else -> (if (picked == from) to else from) to picked
    }
}
