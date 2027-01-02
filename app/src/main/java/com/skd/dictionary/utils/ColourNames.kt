package com.skd.dictionary.utils

/** A colour a Nursery child learns: its name and what it looks like. */
data class ColourName(val name: String, val argb: Int) {

    /** The name in capitals with its letters apart, as shown under the colour: "R E D". */
    val spelled: String = name.uppercase().split(' ').joinToString("   ") { it.toList().joinToString(" ") }

    /** Where in [spelled] the letter at [place] of [name] stands. */
    fun spelledAt(place: Int): Int {
        var at = 0
        for (i in 0 until place) at += if (name[i] == ' ') 0 else if (name.getOrNull(i + 1) == ' ') 4 else 2
        return at
    }
}

object ColourNames {

    /** The twenty colours of "Colour Names", the first ones learnt first. Also the crayons. */
    val ALL: List<ColourName> = listOf(
        "Red" to 0xE53935, "Blue" to 0x1E6FE0, "Yellow" to 0xFFD21F, "Green" to 0x2FA34A,
        "Orange" to 0xFB8C00, "Purple" to 0x8E44AD, "Pink" to 0xF472B6, "Brown" to 0x9A5B30,
        "Black" to 0x222222, "White" to 0xFFFFFF, "Grey" to 0x9AA0A6, "Sky Blue" to 0x4FC3F7,
        "Navy Blue" to 0x1F2F6B, "Violet" to 0x8B6CF0, "Indigo" to 0x3F3D99, "Maroon" to 0x8B1E3F,
        "Peach" to 0xFFBE98, "Cream" to 0xFFF0C2, "Gold" to 0xD4A017, "Silver" to 0xC3C9D1,
    ).map { (name, rgb) -> ColourName(name, rgb or 0xFF000000.toInt()) }

    /** The colour of [ALL] that looks most like [argb]. */
    fun nearest(argb: Int): ColourName = ALL.minBy { c ->
        val red = (c.argb shr 16 and 255) - (argb shr 16 and 255)
        val green = (c.argb shr 8 and 255) - (argb shr 8 and 255)
        val blue = (c.argb and 255) - (argb and 255)
        2 * red * red + 4 * green * green + 3 * blue * blue
    }
}
