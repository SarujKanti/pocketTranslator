package com.skd.dictionary.fragment

import android.graphics.Bitmap
import android.view.View
import com.skd.dictionary.utils.AppSettings
import com.skd.dictionary.utils.ClipPlayer
import com.skd.dictionary.utils.PoemTheme
import com.skd.dictionary.utils.ReadAloudPlayer
import com.skd.dictionary.utils.SpokenPart
import com.skd.dictionary.view.PoemScreen

/**
 * Runs the screen of an opened poem. Read Along plays the plain voice and Play plays the sung
 * version, both lighting up the line and the word being heard; a tap on a line plays that line.
 * [turn] is asked for the poem before (-1) or after (1) the open one.
 */
class PoemReader(
    root: View,
    private val settings: AppSettings,
    private val clips: ClipPlayer,
    private val warnIfQuiet: () -> Unit,
    private val turn: (Int) -> Unit,
    onBack: () -> Unit,
    onSay: (String) -> Unit,
    /** True when rhyme [String] has a colour game. */
    private val hasColour: (String) -> Boolean = { false },
    /** Opens the colour game of rhyme [String]. */
    private val playColour: (String) -> Unit = {},
) : ReadAloudPlayer.Listener {

    private val context = root.context
    private val screen = PoemScreen(root)
    private val player = ReadAloudPlayer(root.context, this)

    private var slug: String? = null
    private var title = ""
    private var words = ""
    /** True when the sung version is the one loaded; false for the plain voice. */
    private var sung = true
    /** True while a single tapped line plays, which Repeat must not start again. */
    private var oneLine = false
    private var part: SpokenPart? = null

    init {
        screen.back.setOnClickListener { onBack() }
        screen.heart.setOnClickListener {
            slug?.let { screen.showHeart(settings.toggleFavourite(it)) }
        }
        screen.readAlong.setOnClickListener { listen(sung = false) }
        screen.play.setOnClickListener { listen(sung = true) }
        screen.previous.setOnClickListener { turn(-1) }
        screen.next.setOnClickListener { turn(1) }
        screen.repeat.setOnClickListener {
            settings.repeatPoem = !settings.repeatPoem
            showButtons()
        }
        screen.colour.setOnClickListener {
            slug?.let {
                player.pause()
                clips.sound(ClipPlayer.POP)
                playColour(it)
            }
        }
        screen.stage.onSay = { word ->
            player.pause()
            onSay(word)
        }
    }

    /**
     * Shows the poem [name]. When another poem was being heard, this one carries on the same way.
     */
    fun open(name: String, heading: String, poem: String, hasPrevious: Boolean, hasNext: Boolean) {
        val carryOn = if (player.isPlaying && !oneLine) sung else null
        slug = name
        title = heading
        words = poem

        val stage = screen.stage
        stage.setStory(heading, poem, "poem", name)
        screen.show(heading, poem, PoemTheme.of(name, poem, colourOf(stage.firstPicture)), ::playLine)
        stage.setWeather(weatherFor(poem))
        stage.showClap(true) { clips.sound(ClipPlayer.CLAP) }
        screen.showArrows(hasPrevious, hasNext)
        screen.showHeart(name in settings.favouritePoems)
        screen.colour.visibility = if (hasColour(name)) View.VISIBLE else View.GONE
        load(sung = true)
        carryOn?.let { listen(it) }
    }

    fun pause() = player.pause()

    fun close() {
        player.stop()
        screen.stage.setWeather(null)
        screen.stage.setPlaying(false, withNotes = false)
        screen.hide()
        slug = null
    }

    fun release() {
        player.release()
        slug = null
    }

    private fun load(sung: Boolean) {
        val name = slug ?: return
        this.sung = sung
        oneLine = false
        part = null
        player.load("poem", name, title, words, music = sung)
        showButtons()
    }

    /** Plays the sung or the plain version from where it is, or pauses it if it is playing. */
    private fun listen(sung: Boolean) {
        if (this.sung != sung) {
            load(sung)
        } else if (player.isPlaying) {
            player.pause()
            return
        }
        oneLine = false
        warnIfQuiet()
        clips.stopSpeaking()
        player.play()
    }

    /** Plays the line that starts at [offset], then stops. */
    private fun playLine(offset: Int) {
        val parts = player.spokenParts
        val index = parts.indexOfFirst { !it.isTitle && offset >= it.from && offset < it.to }
            .takeIf { it >= 0 } ?: parts.indexOfFirst { !it.isTitle && it.from >= offset }
        if (index < 0) return
        warnIfQuiet()
        clips.stopSpeaking()
        oneLine = true
        player.playPart(index)
    }

    override fun onPart(part: SpokenPart?) {
        this.part = part?.takeIf { !it.isTitle && it.to <= words.length }
        screen.showWord(null)
        val line = this.part
        if (line == null) {
            screen.showLine(0, 0)
            return
        }
        screen.showLine(line.from, line.to)
        val lines = player.spokenParts.filter { !it.isTitle }
        screen.stage.showPart(words.substring(line.from, line.to), lines.indexOf(line).coerceAtLeast(0), lines.size)
    }

    override fun onPlayingChanged(playing: Boolean) {
        screen.stage.setPlaying(playing, withNotes = sung)
        showButtons()
    }

    override fun onFinished() {
        screen.showWord(null)
        showButtons()
        if (!oneLine) com.skd.dictionary.utils.KidRecord.finished(context, "poem", title)
        if (settings.repeatPoem && !oneLine) player.play()
    }

    override fun onTick(positionMs: Int) {
        val line = part ?: return
        if (line.endMs <= line.startMs) return
        val spoken = WORD.findAll(words.substring(line.from, line.to)).toList()
        if (spoken.isEmpty()) return
        // Longer words take longer: the time of the line is shared out by their length.
        val fraction = ((positionMs - line.startMs).toFloat() / (line.endMs - line.startMs)).coerceIn(0f, 0.999f)
        val weights = spoken.map { it.value.length + 2 }
        var reach = fraction * weights.sum()
        var index = 0
        while (index < spoken.lastIndex && reach >= weights[index]) {
            reach -= weights[index]
            index++
        }
        val word = spoken[index].range
        screen.showWord(line.from + word.first..line.from + word.last)
    }

    private fun showButtons() = screen.showButtons(
        singing = player.isPlaying && sung,
        reading = player.isPlaying && !sung,
        repeating = settings.repeatPoem
    )

    /** The colour [picture] is mostly made of, from a small copy of it. */
    private fun colourOf(picture: Bitmap?): Int? {
        picture ?: return null
        val small = Bitmap.createScaledBitmap(picture, SAMPLE_WIDTH, SAMPLE_HEIGHT, true)
        val pixels = IntArray(SAMPLE_WIDTH * SAMPLE_HEIGHT)
        small.getPixels(pixels, 0, SAMPLE_WIDTH, 0, 0, SAMPLE_WIDTH, SAMPLE_HEIGHT)
        return PoemTheme.deepColour(pixels)
    }

    /** What falls over a poem's picture: rain, snow, stars or leaves, from what it is about. */
    private fun weatherFor(poem: String): String {
        val text = poem.lowercase()
        fun has(vararg keys: String) = keys.any { Regex("\\b$it").containsMatchIn(text) }
        return when {
            has("rain", "shower", "drizzl") -> "💧"
            has("snow", "winter", "frost") -> "❄️"
            has("star", "twinkl", "moon", "night", "sleep", "bed") -> "✨"
            has("tree", "leaf", "leaves", "garden", "flower", "bush") -> "🍃"
            has("sea", "sail", "fish", "boat", "swim") -> "💦"
            else -> "✨"
        }
    }

    private companion object {
        const val SAMPLE_WIDTH = 48
        const val SAMPLE_HEIGHT = 27
        val WORD = Regex("[A-Za-z][A-Za-z'’-]*")
    }
}
