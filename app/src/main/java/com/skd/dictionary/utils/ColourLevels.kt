package com.skd.dictionary.utils

/** Which colouring pictures each class gets in Read's Colouring: every class its own set. */
object ColourLevels {

    /** Nursery: one part to fill (an all-white picture like the egg too, coloured any way). LKG: two colours to copy. UKG: three or more colours to copy. */
    fun pictures(all: Collection<DrawingSpec>, level: String): List<DrawingSpec> {
        val colours = when (level) {
            "nursery" -> 0..1
            "lkg" -> 2..2
            else -> 3..Int.MAX_VALUE
        }
        return all.filter { it.paintParts.size in colours }
    }
}
