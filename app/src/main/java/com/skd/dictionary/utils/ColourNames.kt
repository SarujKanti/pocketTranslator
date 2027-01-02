package com.skd.dictionary.utils

/** A colour a child learns: its name and what it looks like. */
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

/** Two paints and the colour they make together. */
data class ColourMix(val first: ColourName, val second: ColourName, val makes: ColourName) {
    /** As it is said: "Red and yellow make orange." */
    val said: String get() = "${first.name} and ${second.name.lowercase()} make ${makes.name.lowercase()}."
}

object ColourNames {

    private fun named(vararg colours: Pair<String, Int>) =
        colours.map { (name, rgb) -> ColourName(name, rgb or 0xFF000000.toInt()) }

    /** The twenty colours of Nursery's "Colour Names", the first ones learnt first. Also the crayons. */
    val ALL: List<ColourName> = named(
        "Red" to 0xE53935, "Blue" to 0x1E6FE0, "Yellow" to 0xFFD21F, "Green" to 0x2FA34A,
        "Orange" to 0xFB8C00, "Purple" to 0x8E44AD, "Pink" to 0xF472B6, "Brown" to 0x9A5B30,
        "Black" to 0x222222, "White" to 0xFFFFFF, "Grey" to 0x9AA0A6, "Sky Blue" to 0x4FC3F7,
        "Navy Blue" to 0x1F2F6B, "Violet" to 0x8B6CF0, "Indigo" to 0x3F3D99, "Maroon" to 0x8B1E3F,
        "Peach" to 0xFFBE98, "Cream" to 0xFFF0C2, "Gold" to 0xD4A017, "Silver" to 0xC3C9D1,
    )

    /** LKG's "Colour Names": twenty more, none of Nursery's. */
    val MORE: List<ColourName> = named(
        "Turquoise" to 0x2EC4B6, "Teal" to 0x00796B, "Aqua" to 0x00D5E8, "Mint" to 0xA8E6C1,
        "Lime" to 0xB5DB2A, "Emerald" to 0x10A56B, "Olive" to 0x808A1F, "Lemon" to 0xFFF44F,
        "Amber" to 0xFFAE00, "Coral" to 0xFF7F6B, "Crimson" to 0xC2143C, "Rust" to 0xB7410E,
        "Magenta" to 0xD81BAE, "Plum" to 0x7B2D5C, "Lavender" to 0xC4B0F0, "Royal Blue" to 0x3454D1,
        "Beige" to 0xE8D8B0, "Tan" to 0xD2B48C, "Chocolate" to 0x5D3A1A, "Charcoal" to 0x4A4F57,
    )

    private val lightGreen = named("Light Green" to 0x9BDB8E).first()

    /** The colour called [name], from either list or made by mixing. */
    fun of(name: String): ColourName = (ALL + MORE + lightGreen).first { it.name == name }

    /** UKG's "Mix Colours": what two paints make. */
    val MIXES: List<ColourMix> = listOf(
        "Red Yellow Orange", "Blue Yellow Green", "Red Blue Purple", "Red White Pink",
        "Blue White Sky_Blue", "Black White Grey", "Red Green Brown", "Red Black Maroon",
        "Blue Black Navy_Blue", "Yellow Black Olive", "Green White Light_Green", "Yellow White Cream",
        "Orange White Peach", "Purple White Lavender", "Blue Green Teal", "Yellow Green Lime",
    ).map { row ->
        val (first, second, makes) = row.split(' ').map { of(it.replace('_', ' ')) }
        ColourMix(first, second, makes)
    }

    /** The colour of [ALL] that looks most like [argb]. */
    fun nearest(argb: Int): ColourName = ALL.minBy { c ->
        val red = (c.argb shr 16 and 255) - (argb shr 16 and 255)
        val green = (c.argb shr 8 and 255) - (argb shr 8 and 255)
        val blue = (c.argb and 255) - (argb and 255)
        2 * red * red + 4 * green * green + 3 * blue * blue
    }
}
