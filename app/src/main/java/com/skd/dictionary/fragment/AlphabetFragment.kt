package com.skd.dictionary.fragment

import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.AdapterView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.skd.dictionary.R
import com.skd.dictionary.adapter.LanguageSpinnerAdapter
import com.skd.dictionary.adapter.LetterAdapter
import com.skd.dictionary.utils.Alphabet
import com.skd.dictionary.utils.Alphabets
import com.skd.dictionary.utils.AppSettings
import com.skd.dictionary.utils.Letter
import com.skd.dictionary.view.LetterGridView
import com.skd.dictionary.view.TracingView

/**
 * "Learn ABC" tab. The user picks a language and a letter, hears it, then either
 * traces over its shadow or writes it on a blank board.
 */
class AlphabetFragment : Fragment(R.layout.fragment_alphabet) {

    private var languageIndex = 0
    private var groupIndex = 0
    private var letterIndex = 0
    private var isTracing = true

    private var tracingView: TracingView? = null
    private var tvHint: TextView? = null
    // Phones have a scrolling row of letters and a group switch; tablets a grid of everything.
    private var rvLetters: RecyclerView? = null
    private var letterGrid: LetterGridView? = null
    private var toggleGroup: RadioGroup? = null
    private lateinit var letterAdapter: LetterAdapter

    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var hasVoice = false

    private val alphabet: Alphabet
        get() = Alphabets.all[languageIndex]

    private val letters: List<Letter>
        get() = alphabet.groups[groupIndex].letters

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.let {
            languageIndex = it.getInt(KEY_LANGUAGE)
            groupIndex = it.getInt(KEY_GROUP)
            letterIndex = it.getInt(KEY_LETTER)
            isTracing = it.getBoolean(KEY_TRACING)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_LANGUAGE, languageIndex)
        outState.putInt(KEY_GROUP, groupIndex)
        outState.putInt(KEY_LETTER, letterIndex)
        outState.putBoolean(KEY_TRACING, isTracing)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        tracingView = view.findViewById(R.id.tracingView)
        tracingView?.thickness = AppSettings(requireContext()).pencilThickness
        tvHint = view.findViewById(R.id.tvTracingHint)

        letterAdapter = LetterAdapter { selectLetter(it) }
        rvLetters = view.findViewById<RecyclerView?>(R.id.rvLetters)?.apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            adapter = letterAdapter
            itemAnimator = null
            // The row's width is only known once it is laid out, and changes with the screen.
            addOnLayoutChangeListener { row, left, _, right, _, oldLeft, _, oldRight, _ ->
                if (right - left != oldRight - oldLeft) row.post {
                    letterAdapter.fitInto(right - left, resources.displayMetrics.density)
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

        view.findViewById<RadioGroup>(R.id.toggleMode).apply {
            check(if (isTracing) R.id.btnModeTrace else R.id.btnModeWrite)
            setOnCheckedChangeListener { _, checkedId ->
                isTracing = checkedId == R.id.btnModeTrace
                showMode()
            }
        }

        toggleGroup = view.findViewById<RadioGroup?>(R.id.toggleGroup)?.apply {
            setOnCheckedChangeListener { _, checkedId ->
                val index = if (checkedId == R.id.btnGroupFirst) 0 else 1
                if (index != groupIndex) selectGroup(index)
            }
        }

        setupLanguagePicker(view.findViewById(R.id.spinnerAlphabet))

        view.findViewById<View>(R.id.btnPrevLetter).setOnClickListener { step(-1) }
        view.findViewById<View>(R.id.btnNextLetter).setOnClickListener { step(1) }
        view.findViewById<View>(R.id.btnClearBoard).setOnClickListener { tracingView?.clear() }
        view.findViewById<View>(R.id.btnSayLetter).setOnClickListener { sayLetter() }

        tts = TextToSpeech(requireContext()) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isTtsReady = true
                applyVoice()
            }
        }

        showAlphabet()
        selectLetter(letterIndex)
    }

    /** Applies a pencil thickness picked on the settings sheet. */
    fun setPencilThickness(level: Int) {
        tracingView?.thickness = level
    }

    private fun setupLanguagePicker(spinner: Spinner) {
        val items = Alphabets.all.map {
            LanguageSpinnerAdapter.LanguageItem(it.name, "", it.nativeName)
        }
        spinner.adapter = LanguageSpinnerAdapter(requireContext(), items)
        spinner.setSelection(languageIndex, false)
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) {
                if (position != languageIndex) selectLanguage(position)
            }

            override fun onNothingSelected(parent: AdapterView<*>) = Unit
        }
    }

    /** Switches language and starts again from its first letter. */
    private fun selectLanguage(index: Int) {
        languageIndex = index
        groupIndex = 0
        showAlphabet()
        applyVoice()
        selectLetter(0)
        rvLetters?.scrollToPosition(0)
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
            toggle.findViewById<RadioButton>(R.id.btnGroupFirst).setText(groups[0].label)
            toggle.findViewById<RadioButton>(R.id.btnGroupSecond).setText(groups[1].label)
            toggle.check(if (groupIndex == 0) R.id.btnGroupFirst else R.id.btnGroupSecond)
            // "Consonants" needs more room than "abc".
            toggle.layoutParams = (toggle.layoutParams as LinearLayout.LayoutParams).apply {
                weight = if (alphabet.groupsMatch) 1f else 1.35f
            }
        }
    }

    private fun selectGroup(index: Int) {
        groupIndex = index
        // ABC to abc stays on the same letter; vowels to consonants starts at the beginning.
        selectLetter(if (alphabet.groupsMatch) letterIndex else 0)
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
        selectLetter(position)
    }

    /** Selects a letter of the current group, wrapping around at either end. */
    private fun selectLetter(index: Int) {
        val current = letters
        letterIndex = Math.floorMod(index, current.size)
        tracingView?.alphabet = alphabet
        tracingView?.letter = current[letterIndex].glyph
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
        tracingView?.showShadow = isTracing
        val letter = letters[letterIndex]
        // English letters are their own reading; other scripts also show how to say them.
        val showReading = letter.reading != letter.glyph
        tvHint?.text = when {
            isTracing && showReading ->
                getString(R.string.hint_trace_reading, letter.glyph, letter.reading)
            isTracing -> getString(R.string.hint_trace)
            showReading -> getString(R.string.hint_write_reading, letter.glyph, letter.reading)
            else -> getString(R.string.hint_write, letter.glyph)
        }
    }

    private fun applyVoice() {
        if (!isTtsReady) return
        hasVoice = alphabet.locales.any {
            (tts?.setLanguage(it) ?: TextToSpeech.LANG_NOT_SUPPORTED) >= TextToSpeech.LANG_AVAILABLE
        }
    }

    private fun sayLetter() {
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
        tts?.speak(letters[letterIndex].spoken, TextToSpeech.QUEUE_FLUSH, null, "LETTER_SPEAK")
    }

    override fun onDestroyView() {
        super.onDestroyView()
        tts?.shutdown()
        tts = null
        isTtsReady = false
        hasVoice = false
        toggleGroup = null
        tracingView = null
        tvHint = null
        rvLetters = null
        letterGrid = null
    }

    private companion object {
        const val LETTERS_AHEAD = 3
        const val KEY_LANGUAGE = "language_index"
        const val KEY_GROUP = "group_index"
        const val KEY_LETTER = "letter_index"
        const val KEY_TRACING = "is_tracing"
    }
}
