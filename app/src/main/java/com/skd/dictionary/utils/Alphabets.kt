package com.skd.dictionary.utils

import androidx.annotation.StringRes
import com.skd.dictionary.R
import com.skd.dictionary.constant.StringConstant
import java.util.Locale

/**
 * One letter on the Learn tab.
 *
 * @param glyph what is drawn on the board
 * @param reading how it sounds, in English letters
 * @param spoken what the speech engine says, when the glyph alone would not do
 */
data class Letter(val glyph: String, val reading: String, val spoken: String = glyph)

/** A set of letters picked with one side of the switch, e.g. vowels. */
data class LetterGroup(@StringRes val label: Int, val letters: List<Letter>)

/**
 * @param nativeName the language's name in its own script
 * @param locales voices to try, best first
 * @param topSample a letter whose height gives the upper guide line
 * @param midSample a letter whose height gives the dashed middle line, if the script has one
 */
data class Alphabet(
    val name: String,
    val nativeName: String,
    val locales: List<Locale>,
    val groups: List<LetterGroup>,
    val topSample: String,
    val midSample: String? = null
)

/** The alphabets that can be practised. */
object Alphabets {

    /** Parses "glyph reading, glyph reading, …". A reading may itself contain spaces. */
    private fun letters(list: String): List<Letter> = list.split(",").map {
        val entry = it.trim()
        Letter(entry.substringBefore(' '), entry.substringAfter(' ').trim())
    }

    private fun vowels(list: List<Letter>) = LetterGroup(R.string.group_vowels, list)

    private fun consonants(list: List<Letter>) = LetterGroup(R.string.group_consonants, list)

    private fun indian(code: String) = listOf(Locale(code, StringConstant.INDIA))

    private val english = Alphabet(
        name = "English",
        nativeName = "ABC",
        locales = listOf(Locale.US),
        groups = listOf(
            LetterGroup(R.string.case_upper, ('A'..'Z').map { Letter("$it", "$it", "$it") }),
            // Speaking the capital avoids the engine reading "a" as the article.
            LetterGroup(R.string.case_lower, ('a'..'z').map { Letter("$it", "$it", "${it.uppercaseChar()}") })
        ),
        topSample = "H",
        midSample = "x"
    )

    // Devanagari consonants shared by Hindi and Marathi, from ka to ha.
    private val devanagariConsonants = letters(
        """क ka, ख kha, ग ga, घ gha, ङ nga, च cha, छ chha, ज ja, झ jha, ञ nya,
        ट Ta, ठ Tha, ड Da, ढ Dha, ण Na, त ta, थ tha, द da, ध dha, न na,
        प pa, फ pha, ब ba, भ bha, म ma, य ya, र ra, ल la, व va, श sha, ष Sha, स sa, ह ha"""
    )

    private val devanagariVowels = letters(
        """अ a, आ aa, इ i, ई ee, उ u, ऊ oo, ऋ ri, ए e, ऐ ai, ओ o, औ au, अं an, अः ah"""
    )

    private val hindi = Alphabet(
        name = StringConstant.HINDI,
        nativeName = "हिंदी",
        locales = indian(StringConstant.SHORT_HINDI),
        groups = listOf(
            vowels(devanagariVowels),
            consonants(devanagariConsonants + letters("क्ष ksha, त्र tra, ज्ञ gya, श्र shra"))
        ),
        topSample = "क"
    )

    private val marathi = Alphabet(
        name = StringConstant.MARATHI,
        nativeName = "मराठी",
        locales = indian(StringConstant.SHORT_MARATHI),
        groups = listOf(
            vowels(devanagariVowels + letters("ॲ a, ऑ aw")),
            consonants(devanagariConsonants + letters("ळ La, क्ष ksha, ज्ञ dnya"))
        ),
        topSample = "क"
    )

    /** In the order of the language list: English first, then as on the Translate tab. */
    val all: List<Alphabet> = listOf(english, hindi, marathi)
}
