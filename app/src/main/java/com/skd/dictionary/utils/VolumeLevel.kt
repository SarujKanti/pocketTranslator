package com.skd.dictionary.utils

/**
 * How loud the phone's media volume is, which is what the letters and words are spoken at.
 * Kept apart from the audio service so the rules can be tested.
 *
 * @param current the volume step now, 0 when muted
 * @param max the loudest step the phone has
 */
class VolumeLevel(val current: Int, val max: Int) {

    /** Nothing can be heard. */
    val isMuted: Boolean get() = current <= 0

    /** A fifth of the way up, or less: too quiet for a child to hear a voice in a room. */
    val isLow: Boolean get() = max > 0 && current * LOW_SHARE <= max

    /** The step to turn it up to: about half way, and always louder than it is now. */
    val target: Int get() = ((max + 1) / 2).coerceAtLeast(current + 1).coerceAtMost(max)

    private companion object {
        const val LOW_SHARE = 5
    }
}
