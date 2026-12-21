package com.skd.dictionary.utils

/**
 * Everything the colour games say, built the same way here and in tools/read_aloud/colour_lines.py,
 * which records each line once so the app plays it in the storyteller's voice.
 */
object ColourLines {

    fun notThat(colour: String) = "That is $colour. Try again!"

    fun askPaint(thing: String) = "Colour the $thing just like the picture!"

    /** Nursery colours freely, in any colours. */
    fun askFree(thing: String) = "Colour the $thing with your favourite colours!"

    const val DONE_FREE = "What a beautiful picture!"

    const val TRY_ANOTHER = "Look at the picture, and try another colour."

    const val PICK_FIRST = "Pick a colour first!"

    fun donePaint(thing: String) = "You coloured the $thing just like the picture!"

    fun askPop(colour: String) = "Pop the $colour balloon!"

    /** Game names, said when a tile is tapped. */
    const val GAME_POP = "Colour balloons"
    const val GAME_PAINT = "Colour match"
    const val GAME_FREE = "Colouring"
    const val COLOUR_TIME = "Colour time!"
}
