package com.skd.dictionary.utils

/**
 * Splits Hindi and Telugu words into the letters a child writes: a consonant or vowel together
 * with its vowel sign, and a consonant joined to the next by a virama (क्ष, అమ్మ's మ్మ) kept as one.
 * Other words are split into single letters.
 */
object Aksharas {

    private const val DEVANAGARI_VIRAMA = '\u094D'
    private const val TELUGU_VIRAMA = '\u0C4D'

    fun isIndic(word: String) = word.any { it in '\u0900'..'\u097F' || it in '\u0C00'..'\u0C7F' }

    private fun isMark(c: Char): Boolean {
        val type = Character.getType(c)
        return type == Character.NON_SPACING_MARK.toInt() || type == Character.COMBINING_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt() || c == '\u200D' || c == '\u200C'
    }

    private fun isVirama(c: Char) = c == DEVANAGARI_VIRAMA || c == TELUGU_VIRAMA

    fun split(word: String): List<String> {
        if (!isIndic(word)) return word.filter { it.isLetter() }.map { it.toString() }
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var joinNext = false
        for (c in word) {
            if (!c.isLetter() && !isMark(c)) {
                if (current.isNotEmpty()) out += current.toString()
                current.clear()
                joinNext = false
                continue
            }
            if (isMark(c) || joinNext) {
                current.append(c)
                joinNext = isVirama(c)
                continue
            }
            if (current.isNotEmpty()) out += current.toString()
            current.clear()
            current.append(c)
        }
        if (current.isNotEmpty()) out += current.toString()
        return out
    }
}
