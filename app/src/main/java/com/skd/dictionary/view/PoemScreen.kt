package com.skd.dictionary.view

import android.content.res.Configuration
import android.view.View
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import com.skd.dictionary.R
import com.skd.dictionary.ui.PoemActions
import com.skd.dictionary.ui.PoemPlayer
import com.skd.dictionary.ui.PoemUi
import com.skd.dictionary.ui.WordbloomTheme
import com.skd.dictionary.utils.PoemTheme

/**
 * How an opened poem looks, drawn with Jetpack Compose ([PoemPlayer]): back, title and heart on
 * top, the picture, the words on a card in the poem's colours, and Read Along, previous, play, next
 * and Repeat below. It only shows things; what the buttons do is decided by whoever owns it, through
 * the on… callbacks.
 */
class PoemScreen(val root: View) {

    private val context = root.context
    private val dark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES

    /** The picture, with its characters and weather. */
    val stage = StoryStageView(context)
    private val scene = PoemSceneView(context)
    private val ui = PoemUi()

    var onBack: () -> Unit = {}
    var onHeart: () -> Unit = {}
    var onColour: () -> Unit = {}
    var onReadAlong: () -> Unit = {}
    var onPlay: () -> Unit = {}
    var onPrevious: () -> Unit = {}
    var onNext: () -> Unit = {}
    var onRepeat: () -> Unit = {}
    private var onLine: (Int) -> Unit = {}

    init {
        root.findViewById<ComposeView>(R.id.poemCompose).setContent {
            WordbloomTheme {
                PoemPlayer(
                    ui,
                    PoemActions(
                        onBack = { onBack() }, onHeart = { onHeart() }, onColour = { onColour() },
                        onReadAlong = { onReadAlong() }, onPlay = { onPlay() },
                        onPrevious = { onPrevious() }, onNext = { onNext() }, onRepeat = { onRepeat() },
                        onLine = { onLine(it) },
                    ),
                    stage,
                    scene,
                )
            }
        }
    }

    /**
     * Shows [poem] under its [heading] in [theme]'s colours; a tap on a line calls [onLine] with
     * where that line starts.
     */
    fun show(heading: String, poem: String, theme: PoemTheme, onLine: (Int) -> Unit) {
        this.onLine = onLine
        applyColours(theme)
        ui.title = heading
        ui.words = poem
        ui.chips = PoemTheme.places(poem, theme.keywords).mapIndexed { index, place ->
            place to Color(ColorUtils.setAlphaComponent(CHIPS[index % CHIPS.size], if (dark) 0x55 else 0x99))
        }
        ui.line = null
        ui.word = null
        ui.opened++
        root.isVisible = true
    }

    fun hide() {
        root.isVisible = false
    }

    /** Puts a soft band behind the line from [from] to [to], or takes it away when [to] is 0. */
    fun showLine(from: Int, to: Int) {
        ui.line = if (to <= from || to > ui.words.length) null else from until to
    }

    /** Fills in the word at [place], the one being said or sung; null fills in none. */
    fun showWord(place: IntRange?) {
        ui.word = place?.takeIf { it.last < ui.words.length }
    }

    /** Play shows Pause while the poem is sung; Read Along is filled in while it is read. */
    fun showButtons(singing: Boolean, reading: Boolean, repeating: Boolean) {
        ui.singing = singing
        ui.reading = reading
        ui.repeating = repeating
    }

    /** An arrow with nowhere to go is faded and cannot be tapped. */
    fun showArrows(hasPrevious: Boolean, hasNext: Boolean) {
        ui.hasPrevious = hasPrevious
        ui.hasNext = hasNext
    }

    fun showHeart(liked: Boolean) {
        ui.liked = liked
    }

    /** The colour game button, for rhymes that have one. */
    fun showColour(has: Boolean) {
        ui.hasColour = has
    }

    private fun applyColours(theme: PoemTheme) {
        val surface = ContextCompat.getColor(context, R.color.surface)
        val page = ContextCompat.getColor(context, R.color.bg_learn)
        // The poem's colour is deep; on a dark screen it is lightened so it can be read.
        val main = if (dark) ColorUtils.blendARGB(theme.main, WHITE, 0.6f) else theme.main
        // Rounding can leave a blend a shade see-through, and the list behind would show.
        val paper = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(page, main, if (dark) 0.08f else 0.04f), 255)
        ui.fill = Color(theme.main)
        ui.main = Color(main)
        ui.paper = Color(paper)
        ui.surface = Color(surface)
        ui.soft = Color(ColorUtils.blendARGB(surface, main, if (dark) 0.14f else 0.05f))
        ui.edge = Color(ColorUtils.blendARGB(surface, main, 0.22f))
        ui.lineTint = Color(ColorUtils.setAlphaComponent(main, if (dark) 0x40 else 0x22))
        scene.show(theme.copy(main = main), dark)
    }

    private companion object {
        const val WHITE = 0xFFFFFFFF.toInt()
        /** Amber, sky and lilac, for the picked-out words. */
        val CHIPS = intArrayOf(0xFFFFC93C.toInt(), 0xFF7FDBF5.toInt(), 0xFFC9A6FF.toInt())
    }
}
