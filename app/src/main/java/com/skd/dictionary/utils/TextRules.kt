package com.skd.dictionary.utils

/** Rules about the text typed on the home screen. */
object TextRules {

    const val MAX_LENGTH = 500

    private val word = Regex("[A-Za-z]+(['-][A-Za-z]+)*")

    /**
     * [text] without letters from other scripts, for when English is being typed.
     * Digits, punctuation, spaces and emoji are kept.
     */
    fun keepEnglish(text: CharSequence): String {
        val kept = StringBuilder()
        var index = 0
        while (index < text.length) {
            val codePoint = Character.codePointAt(text, index)
            when (Character.UnicodeScript.of(codePoint)) {
                Character.UnicodeScript.LATIN,
                Character.UnicodeScript.COMMON,
                Character.UnicodeScript.INHERITED -> kept.appendCodePoint(codePoint)

                else -> Unit
            }
            index += Character.charCount(codePoint)
        }
        return kept.toString()
    }

    /** The word to look up in the dictionary, or null if [text] is more than one word. */
    fun dictionaryWord(text: String): String? =
        text.trim().trimEnd('.', '!', '?', ',').takeIf { word.matches(it) }
}
