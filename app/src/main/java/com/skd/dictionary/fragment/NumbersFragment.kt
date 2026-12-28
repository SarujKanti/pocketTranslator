package com.skd.dictionary.fragment

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.skd.dictionary.R
import com.skd.dictionary.utils.ClipPlayer
import com.skd.dictionary.utils.NumberGames
import com.skd.dictionary.utils.ReadGames
import com.skd.dictionary.utils.ReadingCatalogue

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
    private var about: TextView? = null
    private var cheers: Map<String, List<String>> = emptyMap()
    private val swings = mutableListOf<ObjectAnimator>()
    private var onScreen = false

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
        about = view.findViewById(R.id.tvNumbersAbout)
        setUpAges(view.findViewById(R.id.numbersAges))
        showTiles()
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, back)
    }

    private fun setUpAges(row: LinearLayout) {
        val gap = (6 * resources.displayMetrics.density).toInt()
        LEVELS.forEachIndexed { index, name ->
            val age = ReadingCatalogue.groups.first { ReadGames.level(it) == name }
            val chip = layoutInflater.inflate(R.layout.item_age_group, row, false) as RadioButton
            chip.id = View.generateViewId()
            chip.isSaveEnabled = false
            val label = "${age.name}\n${getString(R.string.read_ages, age.ages)}"
            chip.text = SpannableString(label).apply {
                setSpan(RelativeSizeSpan(0.75f), age.name.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            chip.isChecked = index == level
            chip.setOnClickListener {
                level = index
                com.skd.dictionary.utils.AppSettings(requireContext()).classIndex = index
                for (i in 0 until row.childCount) (row.getChildAt(i) as RadioButton).isChecked = i == index
                showTiles()
            }
            row.addView(chip, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (index > 0) marginStart = gap
            })
        }
    }

    /** The class picked on the Home screen, with the game [game] opened when one is given. */
    fun showClass(index: Int, game: String? = null) {
        val view = view ?: return
        if (screen != null) closeScreen()
        level = index.coerceIn(LEVELS.indices)
        val row = view.findViewById<LinearLayout>(R.id.numbersAges)
        for (i in 0 until row.childCount) (row.getChildAt(i) as RadioButton).isChecked = i == level
        showTiles()
        if (game != null && game in NumberGames.TILES.getValue(levelName)) open(game)
    }

    /** A bright tile for each game and screen of the age group, with its stars so far. */
    private fun showTiles() {
        val box = tiles ?: return
        stopSwings()
        box.removeAllViews()
        about?.setText(ABOUT[level])
        val density = resources.displayMetrics.density
        val columns = resources.getInteger(R.integer.numbers_columns)
        val backs = listOf(R.drawable.bg_quiz_tile_1, R.drawable.bg_quiz_tile_2, R.drawable.bg_quiz_tile_3, R.drawable.bg_quiz_tile_4)
        val games = NumberGames.TILES.getValue(levelName)
        games.chunked(columns).forEachIndexed { r, line ->
            val row = LinearLayout(requireContext())
            box.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (140 * density).toInt()).apply {
                topMargin = (12 * density).toInt()
            })
            for (c in 0 until columns) {
                val g = line.getOrNull(c)
                if (g == null) {
                    row.addView(View(requireContext()), LinearLayout.LayoutParams(0, 1, 1f))
                    continue
                }
                val n = r * columns + c
                val (name, icon) = NumberGames.NAMES_OF.getValue(g)
                val learn = g in LEARN
                val tile = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    background = ContextCompat.getDrawable(context, backs[n % backs.size])
                    setPadding(8, 8, 8, (16 * density).toInt())
                    isClickable = true
                    isFocusable = true
                    contentDescription = name
                }
                val iconView = AppCompatTextView(requireContext()).apply { text = icon; textSize = 44f; gravity = Gravity.CENTER }
                tile.addView(iconView)
                tile.addView(AppCompatTextView(requireContext()).apply {
                    text = name
                    textSize = 17f
                    gravity = Gravity.CENTER
                    setTextColor(0xFF1A2433.toInt())
                    paint.isFakeBoldText = true
                    maxLines = 2
                })
                tile.addView(AppCompatTextView(requireContext()).apply {
                    val stars = prefs.getInt(starsKey(g), 0)
                    text = if (learn) getString(R.string.numbers_learn) else "★".repeat(stars) + "☆".repeat(3 - stars)
                    textSize = if (learn) 14f else 18f
                    gravity = Gravity.CENTER
                    setTextColor(if (learn) 0xFF006194.toInt() else if (stars > 0) 0xFFFFA000.toInt() else 0xFF9AA5B4.toInt())
                })
                row.addView(tile, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    setMargins((6 * density).toInt(), 0, (6 * density).toInt(), 0)
                })
                tile.scaleX = 0.3f; tile.scaleY = 0.3f; tile.alpha = 0f
                tile.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(70L * n).setDuration(400)
                    .setInterpolator(OvershootInterpolator(2.2f)).start()
                swings += ObjectAnimator.ofFloat(iconView, View.ROTATION, -7f, 7f).apply {
                    duration = 1100L + 130L * n
                    repeatMode = ValueAnimator.REVERSE
                    repeatCount = ValueAnimator.INFINITE
                    start()
                }
                tile.setOnClickListener {
                    if (screen != null) return@setOnClickListener
                    clips?.sound(ClipPlayer.POP)
                    open(g)
                }
            }
        }
    }

    private fun stopSwings() {
        swings.forEach { it.cancel() }
        swings.clear()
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
        stopSwings()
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
        stopSwings()
        screen?.close()
        screen = null
        clips?.release()
        clips = null
        tiles = null
        about = null
    }

    companion object {
        private const val PREFS = "wordbloom_numbers"
        private val LEVELS = listOf("nursery", "lkg", "ukg")
        private val ABOUT = listOf(R.string.numbers_about_nursery, R.string.numbers_about_lkg, R.string.numbers_about_ukg)
        private val LEARN = setOf(NumberGames.CHART, NumberGames.TRACE, NumberGames.TABLE_CHART)
    }
}
