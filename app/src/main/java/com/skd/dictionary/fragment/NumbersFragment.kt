package com.skd.dictionary.fragment

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.fragment.app.Fragment
import com.skd.dictionary.R
import com.skd.dictionary.utils.ClipPlayer
import com.skd.dictionary.utils.NumberGames
import com.skd.dictionary.utils.ReadGames
import com.skd.dictionary.view.GameMenu

/**
 * The Numbers tab, after Learn: maths for Nursery, LKG and UKG as the Indian pre-school syllabus
 * has it. A chip picks the age group; its tiles open the number chart, writing numbers, the
 * times tables (UKG) and the number games (see [NumberGames]).
 */
class NumbersFragment : Fragment(R.layout.fragment_numbers) {

    private var level = 0
    private var clips: ClipPlayer? = null
    private var screen: NumberScreen? = null
    private var tiles: LinearLayout? = null
    private var cheers: Map<String, List<String>> = emptyMap()
    private var onScreen = false
    /** Whether the menu must be built again before it is next seen. */
    private var stale = true

    private val prefs get() = requireContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val levelName get() = LEVELS[level]

    private val back = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = closeScreen()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        level = com.skd.dictionary.utils.AppSettings(requireContext()).classIndex
        clips = ClipPlayer(requireContext()).apply { pace = 0.92f }
        cheers = try {
            ReadGames.parseCheers(requireContext().assets.open("read/en/cheers.txt").bufferedReader().use { it.readText() })
        } catch (e: Exception) {
            emptyMap()
        }
        tiles = view.findViewById(R.id.numbersTiles)
        showTiles()
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, back)
    }

    /** The class picked on the Home screen, with the game [game] opened when one is given. */
    fun showClass(index: Int, game: String? = null) {
        if (view == null) return
        if (screen != null) closeScreen()
        level = index.coerceIn(LEVELS.indices)
        showTiles()
        if (game != null && game in NumberGames.TILES.getValue(levelName)) open(game)
    }

    /** A big card for each game and screen of the age group, with its stars so far. */
    private fun showTiles() {
        stale = true
        // Every screen is made as the app starts: the menu waits until Maths is opened
        val box = tiles ?: return
        if (!onScreen) return
        stale = false
        val items = NumberGames.TILES.getValue(levelName).map { g ->
            val (name, icon) = NumberGames.NAMES_OF.getValue(g)
            val (picture, sign) = LOOKS[g] ?: (0 to icon)
            GameMenu.Item(
                name, picture, sign, stars = prefs.getInt(starsKey(g), 0),
                note = if (g in LEARN) getString(R.string.numbers_learn) else null,
            ) {
                if (screen == null) {
                    clips?.sound(ClipPlayer.POP)
                    open(g)
                }
            }
        }
        val sides = resources.getDimension(R.dimen.game_side_padding) / resources.displayMetrics.density
        GameMenu.fill(box, items, sides.toInt())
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
        showTiles()
    }

    /** Told by the activity when the tab is shown or hidden. */
    fun setOnScreen(visible: Boolean) {
        onScreen = visible
        if (!visible) screen?.pause() else if (stale) showTiles()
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
        tiles = null
    }

    companion object {
        private const val PREFS = "wordbloom_numbers"
        private val LEVELS = listOf("nursery", "lkg", "ukg")
        private val LEARN = setOf(NumberGames.CHART, NumberGames.TRACE, NumberGames.TABLE_CHART)

        /** Each game's drawing on the menu, or the short sign that stands for it. */
        private val LOOKS: Map<String, Pair<Int, String>> = mapOf(
            NumberGames.CHART to (0 to "123"), NumberGames.TRACE to (R.drawable.word_pencil to ""),
            NumberGames.COUNT to (R.drawable.word_apple to ""), NumberGames.FIND to (R.drawable.ic_game_search to ""),
            NumberGames.MORE to (R.drawable.ic_game_scales to ""), NumberGames.NEXT to (R.drawable.word_train to ""),
            NumberGames.ADD to (0 to "+"), NumberGames.TAKE to (0 to "−"),
            NumberGames.SIGN to (R.drawable.word_alligator to ""), NumberGames.TABLES to (0 to "×"),
            NumberGames.TABLE_CHART to (0 to "2×3"), NumberGames.NAMES to (0 to "one"),
        )
    }
}
