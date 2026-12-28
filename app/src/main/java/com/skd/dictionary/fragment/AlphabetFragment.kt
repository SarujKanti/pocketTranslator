package com.skd.dictionary.fragment

import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import android.media.AudioManager
import android.os.Bundle
import android.util.TypedValue
import android.speech.tts.TextToSpeech
import android.text.SpannableString
import android.text.style.RelativeSizeSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.CompoundButton
import android.widget.HorizontalScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import com.skd.dictionary.R
import com.skd.dictionary.adapter.LetterAdapter
import com.skd.dictionary.utils.Alphabet
import com.skd.dictionary.utils.Alphabets
import com.skd.dictionary.utils.AppSettings
import com.skd.dictionary.utils.Coins
import com.skd.dictionary.utils.Example
import com.skd.dictionary.utils.ExampleWords
import com.skd.dictionary.utils.VolumeLevel
import com.skd.dictionary.utils.Letter
import com.skd.dictionary.utils.LetterVoice
import com.skd.dictionary.utils.ScriptStrokes
import com.skd.dictionary.view.LetterBadge
import com.skd.dictionary.view.LetterGridView
import com.skd.dictionary.view.LetterMapSheet
import com.skd.dictionary.view.PlayView
import com.skd.dictionary.view.Toy
import com.skd.dictionary.view.ToyButton
import com.skd.dictionary.view.TracingView

/**
 * "Learn ABC" tab. The user picks a language and a letter, hears it, then plays a toy over it,
 * traces over its shadow or writes it on a blank board. Finished letters earn stars.
 */
class AlphabetFragment : Fragment(R.layout.fragment_alphabet) {

    private var languageIndex = 0
    private var groupIndex = 0
    private var letterIndex = 0
    private var kids = false
    private var mode = AppSettings.MODE_PLAY
    private lateinit var settings: AppSettings

    private var tracingView: TracingView? = null
    private var playView: PlayView? = null
    private var toysRow: View? = null
    private var toyButtons: List<ToyButton> = emptyList()
    private var celebrate: View? = null
    private var mapButton: TextView? = null
    /** Phones held sideways: the controls that lie over the corner of the board. */
    private var boardCorner: View? = null
    private var modeSwitch: View? = null
    private var groupGap = -1
    private var clearButton: TextView? = null
    private var mapSheet: LetterMapSheet? = null
    private var tvHint: TextView? = null
    private var tvCount: TextView? = null
    private val onCoins: (Int) -> Unit = { view?.post { showCount() } }
    // Phones have a scrolling row of letters and a group switch; tablets a grid of everything.
    private var rvLetters: RecyclerView? = null
    private var languageCard: View? = null
    private var languageScroll: View? = null
    private var languageTabs: RadioGroup? = null
    private var letterGrid: LetterGridView? = null
    private var toggleGroup: RadioGroup? = null
    private lateinit var letterAdapter: LetterAdapter

    private var tts: TextToSpeech? = null
    private var letterVoice: LetterVoice? = null
    private val warnedNoVoice = mutableSetOf<String>()
    private var volumeWarned = false
    private var volumeBar: Snackbar? = null
    private var isTtsReady = false
    private var hasVoice = false

    private val modeButtons = listOf(R.id.btnModePlay, R.id.btnModeTrace, R.id.btnModeWrite)

    private val alphabet: Alphabet
        get() = Alphabets.all[languageIndex]

    private val letters: List<Letter>
        get() = alphabet.groups[groupIndex.coerceIn(0, alphabet.groups.lastIndex)].letters

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = AppSettings(requireContext())
        kids = !settings.advanceLearn
        languageIndex = if (kids) 0 else settings.advanceLanguage.coerceIn(1, Alphabets.all.lastIndex)
        mode = modeFor(kids)
        savedInstanceState?.let {
            groupIndex = it.getInt(KEY_GROUP)
            letterIndex = it.getInt(KEY_LETTER)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_GROUP, groupIndex)
        outState.putInt(KEY_LETTER, letterIndex)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        tracingView = view.findViewById(R.id.tracingView)
        tracingView?.thickness = settings.pencilThickness
        setUpPlay(view)
        tvHint = view.findViewById(R.id.tvTracingHint)
        tvCount = view.findViewById(R.id.tvTraceCount)
        // A sign-in or sign-out changes the counts from another screen
        Coins.get(requireContext()).addListener(onCoins)

        letterAdapter = LetterAdapter { selectLetter(it) }
        rvLetters = view.findViewById<RecyclerView?>(R.id.rvLetters)?.apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            adapter = letterAdapter
            itemAnimator = null
            // The row's width is only known once it is laid out, and changes with the screen.
            addOnLayoutChangeListener { row, left, _, right, _, oldLeft, _, oldRight, _ ->
                if (right - left != oldRight - oldLeft) row.post {
                    letterAdapter.fitInto(right - left, row.resources.displayMetrics.density)
                    rvLetters?.post { rvLetters?.let { revealAround(it, letterIndex) } }
                }
            }
        }
        letterGrid = view.findViewById<LetterGridView?>(R.id.letterGrid)?.apply {
            onLetterClick = { group, index ->
                groupIndex = group
                selectLetter(index)
            }
        }

        modeSwitch = view.findViewById<RadioGroup>(R.id.toggleMode).apply {
            check(modeButtons[mode])
            setOnCheckedChangeListener { _, checkedId ->
                // The kids section has no choice to make, yet after a rotation the hidden switch
                // gets its old check back. That must not turn the game into tracing.
                if (kids) return@setOnCheckedChangeListener
                mode = modeButtons.indexOf(checkedId)
                settings.learnMode = mode
                showMode()
                if (boardShown) playView?.post { playView?.restart() }
            }
        }

        toggleGroup = view.findViewById<RadioGroup?>(R.id.toggleGroup)?.apply {
            setOnCheckedChangeListener { _, checkedId ->
                val index = GROUP_BUTTONS.indexOf(checkedId).coerceAtLeast(0)
                if (index != groupIndex) selectGroup(index)
            }
        }

        languageCard = view.findViewById(R.id.languageCard)
        view.findViewById<View>(R.id.tvChooseLanguage).visibility =
            if (resources.getBoolean(R.bool.language_card_has_title)) View.VISIBLE else View.GONE
        languageScroll = view.findViewById(R.id.languageScroll)
        // The tabs are sized from the width of their row, which is only known once it is laid out
        languageScroll?.addOnLayoutChangeListener { row, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (right - left != oldRight - oldLeft) row.post { fitTabs(right - left) }
        }
        setUpLanguageTabs(view.findViewById(R.id.languageTabs))
        view.findViewById<CompoundButton>(R.id.switchAdvance).apply {
            isChecked = !kids
            setOnCheckedChangeListener { _, checked -> setAdvance(checked) }
        }
        view.findViewById<View>(R.id.rowAdvance).setOnClickListener {
            view.findViewById<CompoundButton>(R.id.switchAdvance).toggle()
        }
        applyKids()

        view.findViewById<View>(R.id.btnPrevLetter).setOnClickListener { step(-1) }
        view.findViewById<View>(R.id.btnNextLetter).setOnClickListener { step(1) }
        clearButton = view.findViewById(R.id.btnClearBoard)
        clearButton?.setOnClickListener {
            if (boardShown) playView?.restart() else tracingView?.clear()
        }
        view.findViewById<View>(R.id.btnSayLetter).setOnClickListener { sayLetter() }
        // On a narrow phone the words of Previous and Replay need the room their icons take
        if (resources.configuration.screenWidthDp < NARROW_DP) {
            listOf(R.id.btnPrevLetter, R.id.btnClearBoard).forEach { id ->
                (view.findViewById<View>(id) as? com.google.android.material.button.MaterialButton)?.icon = null
            }
        }

        tts = TextToSpeech(requireContext()) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isTtsReady = true
                tts?.setSpeechRate(SPEECH_RATE)
                applyVoice()
            }
        }

        showAlphabet()
        sizeSwitches()
        selectLetter(letterIndex)
    }

    /**
     * True while the Play board is shown: always in the kids section, and for Trace in the other
     * languages, which are traced on the school board (green board, numbered dots, one stroke at a time).
     */
    private val boardShown: Boolean
        get() = mode == AppSettings.MODE_PLAY ||
            (mode == AppSettings.MODE_TRACE && !kids)

    /** The kids section is all Play; outside it the child traces or writes. */
    private fun modeFor(kids: Boolean) = when {
        kids -> AppSettings.MODE_PLAY
        settings.learnMode == AppSettings.MODE_PLAY -> AppSettings.MODE_TRACE
        else -> settings.learnMode
    }

    /** Shows what belongs to the current section: Play and its map, or the tracing and writing modes. */
    private fun applyKids() {
        modeSwitch?.visibility = if (kids) View.GONE else View.VISIBLE
        mapButton?.visibility = if (kids) View.VISIBLE else View.GONE
        languageCard?.visibility = if (kids) View.GONE else View.VISIBLE
        // The row names what the switch leads to: the other languages, or back to English
        view?.findViewById<TextView>(R.id.tvAdvance)
            ?.setText(if (kids) R.string.learn_advance else R.string.learn_english)
        // Alone in its row, the ABC / abc switch has no neighbour to leave a gap for.
        (toggleGroup?.layoutParams as? ViewGroup.MarginLayoutParams)?.let { params ->
            if (groupGap < 0) groupGap = params.marginStart
            params.marginStart = if (kids) 0 else groupGap
            toggleGroup?.layoutParams = params
        }
        if (!kids) (modeSwitch as? RadioGroup)?.check(modeButtons[mode])
    }

    /** Applies a pencil thickness picked in Settings. */
    /** From a Home card: the Indian languages, or the English letters, [group] 0 for ABC and 1 for abc. */
    fun openLanguages(indian: Boolean, group: Int? = null) {
        view?.findViewById<CompoundButton>(R.id.switchAdvance)?.isChecked = indian
        if (group != null) toggleGroup?.check(GROUP_BUTTONS[group])
    }

    fun setPencilThickness(level: Int) {
        tracingView?.thickness = level
    }

    /** One tab for each Indian language: its own name, with the English one under it. */
    private fun setUpLanguageTabs(tabs: RadioGroup) {
        languageTabs = tabs
        val density = resources.displayMetrics.density
        val circle = ContextCompat.getColorStateList(requireContext(), R.color.language_badge)!!
        val ink = ContextCompat.getColorStateList(requireContext(), R.color.language_badge_letter)!!
        // English is the everyday lesson, so the tabs are for the others
        Alphabets.all.withIndex().drop(1).forEach { (index, language) ->
            val tab = layoutInflater.inflate(R.layout.item_language_tab, tabs, false) as RadioButton
            tab.id = View.generateViewId()
            tab.tag = index
            tab.isSaveEnabled = false
            tab.text = language.name
            tab.contentDescription = "${language.name}, ${language.nativeName}"
            val letter = badgeLetters[language.name] ?: language.nativeName.take(1)
            val badge = LetterBadge(letter, (28 * density).toInt(), circle, ink)
            tab.setCompoundDrawablesRelativeWithIntrinsicBounds(badge, null, null, null)
            tab.setPadding((4 * density).toInt(), 0, (10 * density).toInt(), 0)
            tab.layoutParams = (tab.layoutParams as ViewGroup.MarginLayoutParams)
                .apply { marginEnd = (6 * density).toInt() }
            tabs.addView(tab)
            if (index == languageIndex) tabs.check(tab.id)
        }
        tabs.setOnCheckedChangeListener { group, checkedId ->
            val index = group.findViewById<View>(checkedId)?.tag as? Int ?: return@setOnCheckedChangeListener
            if (index != languageIndex) {
                settings.advanceLanguage = index
                selectLanguage(index)
            }
        }
        showPickedTab()
    }

    /**
     * Pads the tabs so that the row ends half way along one of them, which shows there are more to
     * swipe to. Where they all fit, they share the row instead.
     */
    private fun fitTabs(width: Int) {
        val tabs = languageTabs ?: return
        val count = tabs.childCount
        if (width <= 0 || count == 0) return
        val density = tabs.resources.displayMetrics.density
        val gap = (6 * density).toInt()
        val start = (4 * density).toInt()
        val end = (10 * density).toInt()
        val chips = (0 until count).map { tabs.getChildAt(it) as RadioButton }
        val free = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        val natural = chips.map { chip ->
            chip.setPadding(start, 0, end, 0)
            chip.measure(free, free)
            chip.measuredWidth
        }
        val total = natural.sum() + gap * (count - 1)
        val extra = if (total <= width) {
            (width - total) / count
        } else {
            // The most whole tabs that still leave half of the next, each padded to suit
            fun extraFor(whole: Int) =
                ((width - natural.take(whole).sum() - gap * whole - natural[whole] / 2) / (whole + 0.5f)).toInt()
            val tightest = -(4 * density).toInt()
            val whole = (count - 1 downTo 1).firstOrNull { extraFor(it) >= tightest } ?: 1
            extraFor(whole).coerceAtLeast(tightest)
        }
        chips.forEachIndexed { i, chip ->
            chip.setPadding(start + extra / 2, 0, end + extra - extra / 2, 0)
            chip.layoutParams = (chip.layoutParams as ViewGroup.MarginLayoutParams)
                .apply { marginEnd = if (i == count - 1) 0 else gap }
        }
        showPickedTab()
    }

    /** The lessons in the other languages have more to fit, so their switches are a little lower. */
    private fun sizeSwitches() {
        val height = resources.getDimensionPixelSize(
            if (kids) R.dimen.segment_height else R.dimen.advance_switch_height
        )
        listOfNotNull(modeSwitch, toggleGroup).forEach { switch ->
            switch.layoutParams = switch.layoutParams.apply { this.height = height }
        }
    }

    /** Scrolls the tabs so the picked language is in view. */
    private fun showPickedTab() {
        val tabs = languageTabs ?: return
        // Switching the other languages on changes the language without a tap on its tab
        tabs.findViewWithTag<RadioButton>(languageIndex)?.let { tabs.check(it.id) }
        tabs.post {
            val picked = tabs.findViewById<View>(tabs.checkedRadioButtonId) ?: return@post
            val scroller = tabs.parent as? HorizontalScrollView ?: return@post
            // Stays at the start while the picked tab shows there; otherwise the one before it leads
            val before = tabs.getChildAt(tabs.indexOfChild(picked) - 1)
            scroller.scrollTo(if (picked.right <= scroller.width) 0 else before?.left ?: 0, 0)
        }
    }

    /** Swaps between the English games and the advanced lessons in the Indian languages. */
    private fun setAdvance(on: Boolean) {
        settings.advanceLearn = on
        (activity as? HomeHost)?.learnModeChanged(on)
        kids = !on
        mode = modeFor(kids)
        tts?.stop()
        mapSheet?.dismiss()
        languageIndex = if (on) settings.advanceLanguage.coerceIn(1, Alphabets.all.lastIndex) else 0
        groupIndex = 0
        letterIndex = 0
        applyKids()
        showAlphabet()
        sizeSwitches()
        applyVoice()
        selectLetter(0)
        rvLetters?.scrollToPosition(0)
        if (on) showPickedTab()
        if (boardShown) playView?.post { playView?.restart() }
    }

    /** Switches language and starts again from its first letter. */
    private fun selectLanguage(index: Int) {
        languageIndex = index
        groupIndex = 0
        showAlphabet()
        sizeSwitches()
        applyVoice()
        selectLetter(0)
        rvLetters?.scrollToPosition(0)
        if (boardShown) playView?.post { playView?.restart() }
    }

    /** Sets up the parts of the screen that depend on the language. */
    private fun showAlphabet() {
        val direction =
            if (alphabet.isRightToLeft) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        rvLetters?.layoutDirection = direction
        letterGrid?.layoutDirection = direction

        // The switch (ABC/abc, Vowels/Consonants) is hidden for a single list of letters.
        val toggle = toggleGroup ?: return
        val groups = alphabet.groups
        toggle.visibility = if (groups.size > 1) View.VISIBLE else View.GONE
        if (groups.size > 1) {
            GROUP_BUTTONS.forEachIndexed { i, id ->
                toggle.findViewById<RadioButton>(id).apply {
                    isVisible = i < groups.size
                    if (i < groups.size) setText(groups[i].label)
                }
            }
            toggle.check(GROUP_BUTTONS[groupIndex.coerceIn(0, groups.size - 1)])
            // "Consonants" needs more room than "abc". Only in a row: sideways on a phone the
            // switch is under Trace/Write, where a weight would stretch its height instead.
            if ((toggle.parent as? LinearLayout)?.orientation == LinearLayout.HORIZONTAL) {
                toggle.layoutParams = (toggle.layoutParams as LinearLayout.LayoutParams).apply {
                    weight = if (alphabet.groupsMatch) 1f else 1.35f
                }
            }
        }
    }

    private fun selectGroup(index: Int) {
        val before = groupIndex.coerceIn(0, alphabet.groups.lastIndex)
        groupIndex = index
        // ABC to abc stays on the same letter; vowels to consonants, or to and from the numbers, starts at the beginning.
        val same = alphabet.groupsMatch && letterIndex < alphabet.groups[index].letters.size &&
            alphabet.groups[index].letters.size == alphabet.groups[before].letters.size
        selectLetter(if (same) letterIndex else 0)
    }

    /** Moves to the next or previous letter. */
    private fun step(delta: Int) {
        if (letterGrid == null) {
            selectLetter(letterIndex + delta)
            return
        }
        // With every letter on screen, Next runs on from the vowels into the consonants.
        val sizes = alphabet.groups.map { it.letters.size }
        var position = Math.floorMod(sizes.take(groupIndex).sum() + letterIndex + delta, sizes.sum())
        groupIndex = 0
        while (position >= sizes[groupIndex]) position -= sizes[groupIndex++]
        // The switch follows when Next runs on into another group
        toggleGroup?.check(GROUP_BUTTONS[groupIndex])
        selectLetter(position)
    }

    /** Selects a letter of the current group, wrapping around at either end. */
    private fun selectLetter(index: Int) {
        val current = letters
        letterIndex = Math.floorMod(index, current.size)
        hideCelebrate()
        tracingView?.alphabet = alphabet
        tracingView?.letter = current[letterIndex].glyph
        playView?.alphabet = alphabet
        playView?.letter = current[letterIndex].glyph
        letterGrid?.show(alphabet, groupIndex, letterIndex)
        letterAdapter.submit(current, letterIndex, alphabet.locales.first())
        rvLetters?.let { row -> row.post { revealAround(row, letterIndex) } }
        showMode()
    }

    /**
     * When the selected letter reaches either end of the visible row, scrolls on so the
     * next (or previous) few letters come into view.
     */
    private fun revealAround(row: RecyclerView, index: Int) {
        val layout = row.layoutManager as LinearLayoutManager
        val first = layout.findFirstCompletelyVisibleItemPosition()
        val last = layout.findLastCompletelyVisibleItemPosition()
        val end = letterAdapter.itemCount - 1
        when {
            // Not laid out yet (tab still hidden): start a few letters before the selection.
            first == RecyclerView.NO_POSITION ->
                layout.scrollToPositionWithOffset((index - LETTERS_AHEAD).coerceAtLeast(0), 0)
            index >= last -> row.smoothScrollToPosition((index + LETTERS_AHEAD).coerceAtMost(end))
            index <= first -> row.smoothScrollToPosition((index - LETTERS_AHEAD).coerceAtLeast(0))
        }
    }

    private fun showMode() {
        val playing = boardShown
        tracingView?.visibility = if (playing) View.GONE else View.VISIBLE
        playView?.visibility = if (playing) View.VISIBLE else View.GONE
        // On the school board the letter needs all the room, so the toy choice stays with Play
        toysRow?.visibility = if (mode == AppSettings.MODE_PLAY) View.VISIBLE else View.GONE
        clearButton?.setText(if (playing) R.string.replay else R.string.clear)
        hideCelebrate()

        tracingView?.showShadow = mode == AppSettings.MODE_TRACE
        showCount()
        val letter = letters[letterIndex]
        // English letters are their own reading; other scripts also show how to say them.
        val showReading = letter.reading != letter.glyph
        tvHint?.text = when {
            playing -> playHint(letter, showReading)
            mode == AppSettings.MODE_TRACE && showReading ->
                getString(R.string.hint_trace_reading, letter.glyph, letter.reading)
            mode == AppSettings.MODE_TRACE -> getString(R.string.hint_trace)
            showReading -> getString(R.string.hint_write_reading, letter.glyph, letter.reading)
            else -> getString(R.string.hint_write, letter.glyph)
        }
    }

    /** How many times this letter has been drawn, beside the teacher's line. */
    private fun showCount() {
        val chip = tvCount ?: return
        chip.visibility = if (boardShown) View.VISIBLE else View.GONE
        val times = timesDrawn(letters[letterIndex])
        val text = resources.getQuantityString(R.plurals.trace_count, times, times)
        // The number larger than the word under it
        chip.text = SpannableString(text).apply { setSpan(RelativeSizeSpan(1.5f), 0, text.indexOf('\n'), 0) }
        chip.contentDescription = resources.getQuantityString(R.plurals.trace_count_description, times, times)
    }

    private fun timesDrawn(letter: Letter): Int =
        Coins.get(requireContext()).traces(alphabet.name, letter.glyph)

    /** What the teacher says in Play mode, to match the toy. */
    private fun playHint(letter: Letter, showReading: Boolean): String {
        val toy = playView?.toy ?: Toy.Car
        if (showReading) {
            val action = when (toy) {
                Toy.Car -> R.string.play_car_it
                Toy.Rocket -> R.string.play_rocket_it
                Toy.Pencil -> R.string.play_pencil_it
            }
            return getString(R.string.hint_play_reading, letter.glyph, letter.reading, getString(action))
        }
        val hint = when (toy) {
            Toy.Car -> R.string.hint_play_car
            Toy.Rocket -> R.string.hint_play_rocket
            Toy.Pencil -> R.string.hint_play_pencil
        }
        return getString(hint, letter.glyph)
    }

    /** The toys, the celebration card and the map button. */
    private fun setUpPlay(view: View) {
        playView = view.findViewById<PlayView>(R.id.playView).apply {
            toy = Toy.entries.firstOrNull { it.name == settings.toyName } ?: Toy.Car
            onComplete = { onLetterPlayed() }
        }
        toysRow = view.findViewById(R.id.llToys)
        toyButtons = listOf(R.id.btnToyCar to Toy.Car, R.id.btnToyRocket to Toy.Rocket, R.id.btnToyPencil to Toy.Pencil)
            .map { (id, toy) ->
                view.findViewById<ToyButton>(id).also { button ->
                    button.toy = toy
                    button.setOnClickListener { pickToy(toy) }
                }
            }
        showToy()

        celebrate = view.findViewById(R.id.celebrate)
        boardCorner = view.findViewById(R.id.llBoardCorner)
        view.findViewById<View>(R.id.btnCelebrateNext).setOnClickListener { step(1) }
        view.findViewById<View>(R.id.btnCelebrateAgain).setOnClickListener {
            hideCelebrate()
            playView?.restart()
        }

        mapButton = view.findViewById(R.id.btnMap)
        mapButton?.setOnClickListener { openMap() }
        showStars()
    }

    private fun pickToy(toy: Toy) {
        settings.toyName = toy.name
        playView?.toy = toy
        showToy()
        showMode()
    }

    private fun showToy() {
        val chosen = playView?.toy
        toyButtons.forEach { it.isSelected = it.toy == chosen }
    }

    private fun showStars() {
        mapButton?.text = getString(R.string.map_button, settings.stars())
    }

    private fun openMap() {
        mapSheet?.dismiss()
        mapSheet = LetterMapSheet(requireContext(), alphabet, groupIndex, letterIndex, settings) { group, index ->
            groupIndex = group
            toggleGroup?.check(GROUP_BUTTONS[group])
            selectLetter(index)
        }.also { it.show() }
    }

    /** The child has finished the letter: a star, and the words that start with it. */
    private fun onLetterPlayed() {
        val letter = letters[letterIndex]
        settings.finish(alphabet.name, letter.glyph)
        showStars()
        countForCoins(letter)
        showCount()
        // Two of the letter's words each time, so there is something new to hear
        val shown = letter.copy(examples = ExampleWords.forTime(letter.examples, timesDrawn(letter)))
        showCelebration(shown)
        speakWords(shown)
    }

    /** Every 10 tracings of one letter earn a coin; says how many more the next one needs. */
    private fun countForCoins(letter: Letter) {
        // The tracing can finish just as the child leaves this screen.
        val context = context ?: return
        val coins = Coins.get(context)
        com.skd.dictionary.utils.KidRecord.traced(context, alphabet.name, letter.glyph)
        val earned = coins.recordTrace(alphabet.name, letter.glyph)
        val message = if (earned) {
            resources.getQuantityString(R.plurals.coin_earned, coins.balance, coins.balance)
        } else if (coins.reachedDailyLimit() &&
            coins.tracesToNextCoin(alphabet.name, letter.glyph) == Coins.TRACES_PER_COIN
        ) {
            getString(R.string.coin_daily_limit)
        } else {
            val left = coins.tracesToNextCoin(alphabet.name, letter.glyph)
            resources.getQuantityString(R.plurals.coin_progress, left, left)
        }
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    private fun showCelebration(letter: Letter) {
        val overlay = celebrate ?: return
        boardCorner?.visibility = View.INVISIBLE
        overlay.findViewById<TextView>(R.id.tvCelebrateLetter).apply {
            textLocale = alphabet.locales.first()
            text = letter.glyph
        }
        // In 123 the button moves on to the next number, not a letter
        val numbers = alphabet.groups.getOrNull(groupIndex)?.label == R.string.group_numbers
        overlay.findViewById<TextView>(R.id.btnCelebrateNext)?.setText(if (numbers) R.string.next_number else R.string.next_letter)
        val examples = overlay.findViewById<LinearLayout>(R.id.llExamples)
        examples.removeAllViews()
        for (example in letter.examples) {
            val card = LayoutInflater.from(requireContext()).inflate(R.layout.item_example, examples, false)
            card.findViewById<TextView>(R.id.tvExampleEmoji).apply {
                text = example.emoji
                // Things to count (two rows of up to five) get smaller pictures, so all of them show
                if ('\n' in example.emoji) setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            }
            card.findViewById<TextView>(R.id.tvExampleWord).apply {
                textLocale = alphabet.locales.first()
                text = alphabet.said(letter.glyph, example.word)
            }
            // Touching a word says it again.
            card.setOnClickListener { speakWords(letter, example) }
            examples.addView(card)
        }
        layOutExamples(examples)

        val card = overlay.findViewById<View>(R.id.celebrateCard)
        val star = overlay.findViewById<View>(R.id.tvCelebrateStar)
        overlay.visibility = View.VISIBLE
        overlay.alpha = 0f
        overlay.animate().alpha(1f).setDuration(160).start()
        card.scaleX = 0.6f
        card.scaleY = 0.6f
        card.animate().scaleX(1f).scaleY(1f).setDuration(380)
            .setInterpolator(OvershootInterpolator()).start()
        star.rotation = -40f
        star.animate().rotation(0f).setDuration(520).setInterpolator(OvershootInterpolator()).start()
    }

    private fun teacher(): LetterVoice =
        letterVoice ?: LetterVoice(requireContext()).also { letterVoice = it }

    /** The words side by side where they fit; long ones and large text go one above the other. */
    private fun layOutExamples(examples: LinearLayout) {
        val density = resources.displayMetrics.density
        val free = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        val cards = (0 until examples.childCount).map { examples.getChildAt(it) }
        // Held sideways the cards already share the row, each shrinking to fit
        if (cards.any { (it.layoutParams as LinearLayout.LayoutParams).weight > 0f }) return
        val needed = cards.sumOf { card ->
            card.measure(free, free)
            val margins = card.layoutParams as ViewGroup.MarginLayoutParams
            card.measuredWidth + margins.marginStart + margins.marginEnd
        }
        // The board less the card's own padding
        val room = (playView?.width ?: 0) - (CELEBRATE_PADDING * density).toInt()
        val stacked = needed > room
        examples.orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        if (stacked) cards.drop(1).forEach { card ->
            (card.layoutParams as ViewGroup.MarginLayoutParams).topMargin = (6 * density).toInt()
        }
    }

    private fun hideCelebrate() {
        tts?.stop()
        letterVoice?.stop()
        celebrate?.animate()?.cancel()
        celebrate?.visibility = View.GONE
        boardCorner?.visibility = View.VISIBLE
    }

    private fun applyVoice() {
        if (!isTtsReady) return
        hasVoice = alphabet.locales.any {
            (tts?.setLanguage(it) ?: TextToSpeech.LANG_NOT_SUPPORTED) >= TextToSpeech.LANG_AVAILABLE
        }
        if (hasVoice) pickBestVoice()
    }

    /** Of the voices for the language, the best one that works without a network connection. */
    private fun pickBestVoice() {
        val engine = tts ?: return
        val current = engine.voice ?: return
        val voices = try { engine.voices } catch (e: Exception) { null } ?: return
        val best = voices
            .filter { it.locale.language == current.locale.language }
            .filter { !it.isNetworkConnectionRequired }
            .filter { it.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true }
            .maxByOrNull { it.quality }
        if (best != null && best.name != current.name) engine.voice = best
    }

    private fun sayLetter() {
        // The teacher's recording when there is one, so Hindi and Telugu need no phone voice
        if (teacher().play(alphabet.name, listOf(letters[letterIndex].spoken))) {
            warnIfQuiet { sayLetter() }
            return
        }
        if (!isTtsReady) {
            Toast.makeText(requireContext(), R.string.speech_not_ready, Toast.LENGTH_SHORT).show()
            return
        }
        // Check again: the user may have installed the voice since the language was picked.
        if (!hasVoice) applyVoice()
        if (!hasVoice) {
            val message = getString(R.string.voice_missing, alphabet.name)
            Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
            return
        }
        warnIfQuiet { sayLetter() }
        tts?.speak(letters[letterIndex].spoken, TextToSpeech.QUEUE_FLUSH, null, "LETTER_SPEAK")
    }

    /**
     * Says the letter, then each word with it, one by one: "A", "A for Apple", "A for Aeroplane".
     * With [only] it says just that word. Stays quiet when the phone has no voice for the language.
     */
    private fun speakWords(letter: Letter, only: Example? = null) {
        if (teacher().play(alphabet.name, alphabet.sayings(letter, only))) {
            warnIfQuiet { speakWords(letter, only) }
            return
        }
        val engine = tts ?: return
        if (!isTtsReady) return
        if (!hasVoice) applyVoice()
        if (!hasVoice) {
            // Said once, so a parent knows why the words stay silent.
            if (warnedNoVoice.add(alphabet.name)) {
                Toast.makeText(requireContext(), getString(R.string.voice_missing, alphabet.name), Toast.LENGTH_LONG).show()
            }
            return
        }

        warnIfQuiet { speakWords(letter, only) }

        // The letter first, then each word with it, a short pause between them.
        alphabet.sayings(letter, only).forEachIndexed { index, text ->
            if (index > 0) engine.playSilentUtterance(WORD_GAP_MS, TextToSpeech.QUEUE_ADD, "WORDS_GAP")
            engine.speak(text, if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "WORDS_SPEAK")
        }
    }

    /**
     * Tells the child when the phone is too quiet to hear the letter and its words, with a button
     * that turns it up and says them again. It is shown once; it comes back after the volume has
     * been fine again.
     */
    private fun warnIfQuiet(sayAgain: () -> Unit) {
        val audio = context?.getSystemService(AudioManager::class.java) ?: return
        val level = VolumeLevel(
            audio.getStreamVolume(AudioManager.STREAM_MUSIC),
            audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        )
        if (!level.isLow) {
            volumeWarned = false
            return
        }
        if (volumeWarned) return
        volumeWarned = true
        val root = view ?: return
        val message = if (level.isMuted) R.string.volume_muted else R.string.volume_low
        volumeBar = Snackbar.make(root, message, VOLUME_BAR_MS)
            .setAction(R.string.turn_up) {
                turnUp(audio, level)
                sayAgain()
            }
            .also { it.show() }
    }

    /** Turns the media volume up to about half. Some phones refuse; then the volume panel is shown to do it by hand. */
    private fun turnUp(audio: AudioManager, level: VolumeLevel) {
        try {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, level.target, AudioManager.FLAG_SHOW_UI)
        } catch (e: SecurityException) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
        }
    }

    override fun onDestroyView() {
        context?.let { Coins.get(it).removeListener(onCoins) }
        tvCount = null
        super.onDestroyView()
        volumeBar?.dismiss()
        volumeBar = null
        mapSheet?.dismiss()
        mapSheet = null
        tts?.shutdown()
        tts = null
        letterVoice?.stop()
        letterVoice = null
        isTtsReady = false
        hasVoice = false
        toggleGroup = null
        tracingView = null
        playView = null
        toysRow = null
        toyButtons = emptyList()
        celebrate = null
        boardCorner = null
        mapButton = null
        clearButton = null
        tvHint = null
        rvLetters = null
        languageCard = null
        languageScroll = null
        languageTabs = null
        letterGrid = null
    }

    private companion object {
        /** Narrower than this (dp), the Previous and Replay buttons drop their icons. */
        const val NARROW_DP = 380

        /** The letter in each language's badge; any other shows the first of its own name. */
        val badgeLetters = mapOf(
            "Hindi" to "अ", "Tamil" to "த", "Telugu" to "తె", "Kannada" to "ಕ",
            "Bengali" to "বা", "Marathi" to "म", "Gujarati" to "ગુ", "Urdu" to "ا"
        )
        const val LETTERS_AHEAD = 3
        const val KEY_GROUP = "group_index"
        const val KEY_LETTER = "letter_index"
        const val WORD_GAP_MS = 350L
        /** How long the low-volume message stays, in milliseconds. */
        const val VOLUME_BAR_MS = 10_000
        /** A little slower than usual, so a child can follow. */
        const val SPEECH_RATE = 0.85f
        /** The room the celebration card and its scrim take from the board, in dp. */
        const val CELEBRATE_PADDING = 44
        /** The sides of the group switch, in the order of the groups (ABC, abc, 123). */
        val GROUP_BUTTONS = listOf(R.id.btnGroupFirst, R.id.btnGroupSecond, R.id.btnGroupThird)
    }
}
