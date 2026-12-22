package com.skd.dictionary.utils

/** Which colouring pictures each class gets in Read's Colouring: every class its own set. */
object ColourLevels {

    /** Nursery: one colour to fill. LKG: two colours to copy. UKG: three or more colours to copy. */
    fun pictures(all: Collection<DrawingSpec>, level: String): List<DrawingSpec> {
        val colours = when (level) {
            "nursery" -> 1..1
            "lkg" -> 2..2
            else -> 3..Int.MAX_VALUE
        }
        return all.filter { it.paintParts.size in colours }
    }
}
