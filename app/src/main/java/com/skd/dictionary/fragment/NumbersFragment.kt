package com.skd.dictionary.fragment

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import com.skd.dictionary.R
import com.skd.dictionary.utils.ClipPlayer
import com.skd.dictionary.utils.NumberGames
import com.skd.dictionary.utils.ReadGames
import com.skd.dictionary.utils.ReadingCatalogue
import com.skd.dictionary.ui.AgeChoice
import com.skd.dictionary.ui.NumberTile
import com.skd.dictionary.ui.NumbersMenu
import com.skd.dictionary.ui.WordbloomTheme

/**
 * The Numbers tab, after Learn: maths for Nursery, LKG and UKG as the Indian pre-school syllabus
 * has it. A chip picks the age group; its tiles open the number chart, writing numbers, the
 * times tables (UKG) and the number games (see [NumberGames]).
 */
class NumbersFragment : Fragment(R.layout.fragment_numbers) {

    /** The age group shown; Compose redraws the menu when it changes. */
    private var level by mutableIntStateOf(0)
    /** Goes up when stars may have changed, so the menu reads them again. */
    private var starsSeen by mutableIntStateOf(0)
    private var clips: ClipPlayer? = null
    private var screen: NumberScreen? = null
    private var cheers: Map<String, List<String>> = emptyMap()
    private var onScreen = false

    private val prefs get() = requireContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val levelName get() = LEVELS[level]

    private val back = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = closeScreen()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        level = prefs.getInt(KEY_LEVEL, 0).coerceIn(LEVELS.indices)
        clips = ClipPlayer(requireContext()).apply { pace = 0.92f }
        cheers = try {
            ReadGames.parseCheers(requireContext().assets.open("read/en/cheers.txt").bufferedReader().use { it.readText() })
        } catch (e: Exception) {
            emptyMap()
        }
        val ages = LEVELS.map { name ->
            val age = ReadingCatalogue.groups.first { ReadGames.level(it) == name }
            AgeChoice(age.name, getString(R.string.read_ages, age.ages))
        }
        view.findViewById<ComposeView>(R.id.numbersMenu).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                WordbloomTheme {
                    // Read so a change of stars draws the tiles again
                    @Suppress("UNUSED_VARIABLE") val seen = starsSeen
                    NumbersMenu(
                        ages = ages,
                        level = level,
                        about = getString(ABOUT[level]),
                        tiles = tilesOf(level),
                        onLevel = { picked ->
                            level = picked
                            prefs.edit().putInt(KEY_LEVEL, picked).apply()
                        },
                        onOpen = { game ->
                            if (screen == null) {
                                clips?.sound(ClipPlayer.POP)
                                open(game)
                            }
                        },
                    )
                }
            }
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, back)
    }

    /** A tile for each game and screen of the age group, with its stars so far. */
    private fun tilesOf(level: Int): List<NumberTile> {
        val name = LEVELS[level]
        return NumberGames.TILES.getValue(name).map { g ->
            val (title, icon) = NumberGames.NAMES_OF.getValue(g)
            NumberTile(g, title, icon, learn = g in LEARN, stars = prefs.getInt("stars_${name}_$g", 0))
        }
    }

    private fun starsKey(game: String) = "stars_${levelName}_$game"

    private fun open(game: String) {
        val root = view as? FrameLayout ?: return
        val clips = clips ?: return
        val name = levelName
        screen = when (game) {
            NumberGames.CHART -> NumberChartScreen(root, clips, name, ::closeScreen)
            NumberGames.TRACE -> NumberTraceScreen(root, clips, name, ::closeScreen)
            NumberGames.TABLE_CHART -> TableChartScreen(root, clips, ::closeScreen)
            else -> NumberGameScreen(root, clips, name, game, cheers, onStars = { earned ->
                if (earned > prefs.getInt(starsKey(game), 0)) prefs.edit().putInt(starsKey(game), earned).apply()
            }, onClose = ::closeScreen)
        }
        updateBack()
    }

    private fun closeScreen() {
        screen?.close()
        screen = null
        updateBack()
        starsSeen++
    }

    /** Told by the activity when the tab is shown or hidden. */
    fun setOnScreen(visible: Boolean) {
        onScreen = visible
        if (!visible) screen?.pause()
        updateBack()
    }

    private fun updateBack() {
        back.isEnabled = onScreen && screen != null
    }

    override fun onPause() {
        super.onPause()
        screen?.pause()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        screen?.close()
        screen = null
        clips?.release()
        clips = null
    }

    companion object {
        private const val PREFS = "wordbloom_numbers"
        private const val KEY_LEVEL = "level"
        private val LEVELS = listOf("nursery", "lkg", "ukg")
        private val ABOUT = listOf(R.string.numbers_about_nursery, R.string.numbers_about_lkg, R.string.numbers_about_ukg)
        private val LEARN = setOf(NumberGames.CHART, NumberGames.TRACE, NumberGames.TABLE_CHART)
    }
}
