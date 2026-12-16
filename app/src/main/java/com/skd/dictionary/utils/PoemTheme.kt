package com.skd.dictionary.utils

/** What is drawn around the words of a poem. */
enum class Scene { NIGHT, MEADOW, RAIN, ROOM }

/**
 * The look of one poem's page: its main colour, what is drawn under the words, and the few words
 * picked out in colour. Colours are opaque ARGB.
 */
data class PoemTheme(val main: Int, val scene: Scene, val keywords: List<String>) {

    companion object {

        private const val DEFAULT = 0xFF1B3A8F.toInt()

        /** Poems whose look was chosen by hand to go with their picture. */
        private val chosen = mapOf(
            "twinkle_twinkle_little_star" to theme(0xFF1B2F8C, Scene.NIGHT, "star", "world", "sky"),
            "baa_baa_black_sheep" to theme(0xFF2F6B1F, Scene.MEADOW, "sheep", "wool", "boy"),
            "johnny_johnny_yes_papa" to theme(0xFFA8481A, Scene.ROOM, "sugar", "Papa", "mouth"),
            "rain_rain_go_away" to theme(0xFF1E62A8, Scene.RAIN, "Rain", "day", "play"),
            "humpty_dumpty" to theme(0xFF9A3552, Scene.MEADOW, "wall", "horses", "again"),
            "jack_and_jill" to theme(0xFF0E6C8C, Scene.MEADOW, "hill", "water", "crown"),
            "hickory_dickory_dock" to theme(0xFF7A4A12, Scene.ROOM, "mouse", "clock", "one"),
            "little_miss_muffet" to theme(0xFF9C3A74, Scene.MEADOW, "tuffet", "spider", "away"),
            "one_two_buckle_my_shoe" to theme(0xFF2E5E86, Scene.ROOM, "shoe", "door", "hen"),
            "mary_had_a_little_lamb" to theme(0xFF46712A, Scene.MEADOW, "lamb", "snow", "school")
        )

        private fun theme(main: Long, scene: Scene, vararg keywords: String) =
            PoemTheme(main.toInt(), scene, keywords.toList())

        /**
         * The look of the poem [slug] with these [words]. A poem without a chosen look takes the
         * colour of its picture, and picks out the words its lines end on.
         */
        fun of(slug: String, words: String, pictureColour: Int? = null): PoemTheme =
            chosen[slug] ?: PoemTheme(pictureColour ?: DEFAULT, sceneFor(words), lineEnds(words))

        private val RAINY = Regex("\\b(rain|shower|drizzl)", RegexOption.IGNORE_CASE)
        private val NIGHTLY = Regex("\\b(star|moon|night|sleep)", RegexOption.IGNORE_CASE)
        private val WORD = Regex("[A-Za-z][A-Za-z'’-]*")

        private fun sceneFor(words: String) = when {
            RAINY.containsMatchIn(words) -> Scene.RAIN
            NIGHTLY.containsMatchIn(words) -> Scene.NIGHT
            else -> Scene.MEADOW
        }

        /** The last word of the first, third and fourth lines: usually the ones that rhyme. */
        private fun lineEnds(words: String): List<String> {
            val lines = words.lines().filter { it.isNotBlank() }
            return listOf(0, 2, 3)
                .mapNotNull { lines.getOrNull(it) }
                .mapNotNull { WORD.findAll(it).lastOrNull()?.value }
                .distinct()
        }

        /** Where each of [keywords] first stands in [words], leaving out any that are not there. */
        fun places(words: String, keywords: List<String>): List<IntRange> {
            val all = WORD.findAll(words).toList()
            return keywords.mapNotNull { keyword -> all.firstOrNull { it.value == keyword }?.range }
        }

        /**
         * The colour a picture is mostly made of, made deep enough to write with; null when the
         * picture is all greys.
         */
        fun deepColour(pixels: IntArray): Int? {
            val weight = FloatArray(HUES)
            for (pixel in pixels) {
                val (hue, saturation, value) = hsv(pixel)
                // Pale and very dark parts say little about a picture's colour.
                if (saturation > 0.25f && value > 0.25f) weight[(hue / 360f * HUES).toInt() % HUES] += saturation
            }
            val best = weight.indices.maxByOrNull { weight[it] } ?: return null
            if (weight[best] <= 0f) return null
            val hue = (best + 0.5f) * 360f / HUES
            // Yellows and greens look light, so they are taken darker to stay readable.
            val value = if (hue in 40f..180f) 0.40f else 0.56f
            return argb(hue, 0.75f, value)
        }

        private const val HUES = 18

        private fun hsv(pixel: Int): Triple<Float, Float, Float> {
            val r = (pixel shr 16 and 0xFF) / 255f
            val g = (pixel shr 8 and 0xFF) / 255f
            val b = (pixel and 0xFF) / 255f
            val top = maxOf(r, g, b)
            val span = top - minOf(r, g, b)
            val hue = when {
                span == 0f -> 0f
                top == r -> 60f * ((g - b) / span)
                top == g -> 60f * ((b - r) / span) + 120f
                else -> 60f * ((r - g) / span) + 240f
            }
            return Triple((hue + 360f) % 360f, if (top == 0f) 0f else span / top, top)
        }

        private fun argb(hue: Float, saturation: Float, value: Float): Int {
            fun channel(offset: Float): Int {
                val k = (offset + hue / 60f) % 6f
                val level = value - value * saturation * maxOf(0f, minOf(k, 4f - k, 1f))
                return (level * 255f + 0.5f).toInt()
            }
            return (0xFF shl 24) or (channel(5f) shl 16) or (channel(3f) shl 8) or channel(1f)
        }
    }
}
