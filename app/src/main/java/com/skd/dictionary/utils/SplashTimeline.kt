package com.skd.dictionary.utils

/**
 * When each part of the splash screen moves, in milliseconds from its start. Kept apart from the
 * drawing so it can be tested.
 */
object SplashTimeline {

    /** How long the whole animation runs; the app opens when it is over. */
    const val DURATION = 2800L

    private const val LID_DOWN = 110L
    private const val LID_SHUT = 80L
    private const val LID_UP = 140L

    /** When the eyes start to blink: once, then twice in a row. */
    private val blinks = longArrayOf(1150L, 1900L, 2230L)

    /** How shut the eyes are at [time]: 0 is wide open, 1 is shut. */
    fun eyesClosed(time: Long): Float {
        for (start in blinks) {
            val t = time - start
            when {
                t < 0 -> Unit
                t < LID_DOWN -> return t / LID_DOWN.toFloat()
                t < LID_DOWN + LID_SHUT -> return 1f
                t < LID_DOWN + LID_SHUT + LID_UP -> return 1f - (t - LID_DOWN - LID_SHUT) / LID_UP.toFloat()
            }
        }
        return 0f
    }

    /** How far a part that starts at [start] and takes [length] has come at [time], from 0 to 1. */
    fun progress(time: Long, start: Long, length: Long): Float =
        ((time - start) / length.toFloat()).coerceIn(0f, 1f)
}
