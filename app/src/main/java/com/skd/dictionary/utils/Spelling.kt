package com.skd.dictionary.utils

/** One step of spelling a word aloud: what is said, and the places in the word it covers. */
data class SpellStep(val said: String, val places: IntRange)

object Spelling {

    /**
     * How a teacher spells [word]: letter by letter, two of the same together as "double L".
     * Spaces and hyphens are passed over, as in "Ice cream" and "X-ray".
     */
    fun steps(word: String): List<SpellStep> {
        val steps = mutableListOf<SpellStep>()
        var at = 0
        while (at < word.length) {
            val letter = word[at].uppercaseChar()
            if (!letter.isLetter()) {
                at++
                continue
            }
            val twice = at + 1 < word.length && word[at + 1].uppercaseChar() == letter
            steps += if (twice) SpellStep("double $letter", at..at + 1) else SpellStep("$letter", at..at)
            at += if (twice) 2 else 1
        }
        return steps
    }
}
