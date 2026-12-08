package com.skd.dictionary.utils

import androidx.annotation.StringRes
import com.skd.dictionary.R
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

    /** In the order of the language list: English first, then as on the Translate tab. */
    val all: List<Alphabet> = listOf(english)
}
