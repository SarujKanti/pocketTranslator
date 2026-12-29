package com.skd.dictionary.fragment

import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import com.skd.dictionary.R
import com.skd.dictionary.adapter.LetterAdapter
import com.skd.dictionary.utils.Alphabets
import com.skd.dictionary.utils.Example
import com.skd.dictionary.utils.Spelling
import com.skd.dictionary.utils.VolumeLevel
import com.skd.dictionary.utils.turnUp

/**
 * Words from A to Z. Each letter has five words with a picture; a word is said with its letter,
 * spelled out and said again: "B for Ball. B, A, double L. Ball."
 */
class WordsFragment : Fragment(R.layout.fragment_words) {

    private val english = Alphabets.all[0]
    private val letters = english.groups[0].letters

    private var letterIndex = 0
    private var wordIndex = 0

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    /** What to say once the phone's voice has started up. */
    private var waiting: List<Int>? = null
    /** Speech still queued from an earlier tap carries an older number, and is ignored. */
    private var round = 0
    private var volumeWarned = false
    private var volumeBar: Snackbar? = null

    private lateinit var letterRow: RecyclerView
    private lateinit var letterAdapter: LetterAdapter
    private val words: List<Example> get() = letters[letterIndex].examples.take(WORDS_PER_LETTER)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        savedInstanceState?.let {
            letterIndex = it.getInt(KEY_LETTER)
            wordIndex = it.getInt(KEY_WORD)
        }
        letterAdapter = LetterAdapter { showLetter(it); say(listOf(wordIndex)) }
        letterRow = view.findViewById(R.id.rvWordLetters)
        letterRow.adapter = letterAdapter
        view.findViewById<View>(R.id.btnWordSay).setOnClickListener { say(listOf(wordIndex)) }
        view.findViewById<View>(R.id.btnWordHearAll).setOnClickListener { say(words.indices.toList()) }
        view.findViewById<View>(R.id.btnWordPrev).setOnClickListener { step(-1) }
        view.findViewById<View>(R.id.btnWordNext).setOnClickListener { step(1) }
        showLetter(letterIndex, wordIndex)
    }

    /** Says the word on show; called as the screen is opened from Home. */
    fun sayCurrent() {
        say(listOf(wordIndex))
    }

    /** Goes quiet when another screen covers this one. */
    fun setOnScreen(on: Boolean) {
        if (!on) stop()
    }

    private fun step(by: Int) {
        showLetter(Math.floorMod(letterIndex + by, letters.size))
        say(listOf(wordIndex))
    }

    private fun showLetter(index: Int, word: Int = 0) {
        letterIndex = index
        letterAdapter.submit(letters, index, english.locales.first())
        letterRow.scrollToPosition(index)
        val row = requireView().findViewById<LinearLayout>(R.id.llWordChoices)
        row.removeAllViews()
        words.forEachIndexed { place, example ->
            val tile = layoutInflater.inflate(R.layout.item_word_choice, row, false)
            tile.findViewById<TextView>(R.id.tvChoicePicture).text = example.emoji
            tile.findViewById<TextView>(R.id.tvChoiceWord).text = example.word
            tile.contentDescription = example.word
            tile.setOnClickListener { showWord(place); say(listOf(place)) }
            (tile.layoutParams as LinearLayout.LayoutParams).marginStart = if (place == 0) 0 else dp(6)
            row.addView(tile)
        }
        showWord(word)
    }

    private fun showWord(index: Int) {
        wordIndex = index
        val view = view ?: return
        val example = words[index]
        view.findViewById<TextView>(R.id.tvWordLine).text = english.said(letters[letterIndex].glyph, example.word)
        view.findViewById<TextView>(R.id.tvWordPicture).text = example.emoji
        val choices = view.findViewById<LinearLayout>(R.id.llWordChoices)
        for (i in 0 until choices.childCount) choices.getChildAt(i).isSelected = i == index
        showSpelling(example.word)
    }

    /** One chip for each letter of the word, and a gap where it has a space or a hyphen. */
    private fun showSpelling(word: String) {
        val row = requireView().findViewById<LinearLayout>(R.id.llSpelling)
        row.removeAllViews()
        // Short words keep chips of one size; long ones shrink them to fit
        row.weightSum = maxOf(word.length, CHIPS_ACROSS).toFloat()
        word.forEach { letter ->
            val chip = TextView(requireContext()).apply {
                gravity = Gravity.CENTER
                textSize = 18f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                if (letter.isLetter()) {
                    text = letter.uppercaseChar().toString()
                    setBackgroundResource(R.drawable.bg_letter_chip)
                    setTextColor(ContextCompat.getColorStateList(context, R.color.letter_chip_text))
                }
            }
            row.addView(chip, LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                marginStart = dp(1)
                marginEnd = dp(1)
            })
        }
    }

    private fun light(places: IntRange?) {
        val row = view?.findViewById<LinearLayout>(R.id.llSpelling) ?: return
        for (i in 0 until row.childCount) row.getChildAt(i).isSelected = places != null && i in places
    }

    // ── Speaking ──

    private fun say(indices: List<Int>) {
        val engine = tts ?: return startVoice(indices)
        if (!ttsReady) {
            waiting = indices
            return
        }
        if (engine.setLanguage(english.locales.first()) < TextToSpeech.LANG_AVAILABLE) {
            Toast.makeText(requireContext(), getString(R.string.voice_missing, english.name), Toast.LENGTH_LONG).show()
            return
        }
        warnIfQuiet { say(indices) }
        light(null)
        round++
        var mode = TextToSpeech.QUEUE_FLUSH
        fun speak(text: String, word: Int, step: Int, pause: Long) {
            engine.speak(text, mode, null, "$round:$word:$step")
            mode = TextToSpeech.QUEUE_ADD
            engine.playSilentUtterance(pause, TextToSpeech.QUEUE_ADD, null)
        }
        indices.forEach { index ->
            val word = words[index]
            speak(english.said(letters[letterIndex].glyph, word.spoken), index, WHOLE, PAUSE_MS)
            Spelling.steps(word.word).forEachIndexed { step, spell -> speak(spell.said, index, step, LETTER_PAUSE_MS) }
            speak(word.spoken, index, WHOLE, WORD_PAUSE_MS)
        }
    }

    private fun startVoice(indices: List<Int>) {
        waiting = indices
        tts = TextToSpeech(requireContext()) { status ->
            if (status != TextToSpeech.SUCCESS) {
                context?.let { Toast.makeText(it, R.string.speech_not_ready, Toast.LENGTH_SHORT).show() }
                return@TextToSpeech
            }
            ttsReady = true
            tts?.setSpeechRate(SPEECH_RATE)
            tts?.setOnUtteranceProgressListener(listener)
            waiting?.let { if (isAdded && !isHidden) say(it) }
            waiting = null
        }
    }

    /** Moves the picture and the lit letters along with the voice. */
    private val listener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String) = follow(utteranceId) { word, step ->
            if (word != wordIndex) showWord(word)
            light(if (step == WHOLE) null else Spelling.steps(words[word].word)[step].places)
        }

        override fun onDone(utteranceId: String) = follow(utteranceId) { _, _ -> light(null) }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String) = Unit

        private fun follow(id: String, then: (word: Int, step: Int) -> Unit) {
            val (of, word, step) = id.split(":").map { it.toInt() }
            view?.post { if (of == round) then(word, step) }
        }
    }

    private fun stop() {
        round++
        waiting = null
        tts?.stop()
        volumeBar?.dismiss()
        light(null)
    }

    /** Says once that the sound is off or very low, with a button to turn it up. */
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
        val message = if (level.isMuted) R.string.volume_muted else R.string.volume_low
        volumeBar = Snackbar.make(view ?: return, message, VOLUME_BAR_MS)
            .setAction(R.string.turn_up) {
                audio.turnUp(level)
                sayAgain()
            }
            .also { it.show() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_LETTER, letterIndex)
        outState.putInt(KEY_WORD, wordIndex)
    }

    override fun onPause() {
        stop()
        super.onPause()
    }

    override fun onDestroyView() {
        tts?.shutdown()
        tts = null
        ttsReady = false
        super.onDestroyView()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val WORDS_PER_LETTER = 5
        const val CHIPS_ACROSS = 8
        /** The step number of a whole word or line, when no single letter is lit. */
        const val WHOLE = -1
        const val SPEECH_RATE = 0.85f
        const val LETTER_PAUSE_MS = 150L
        const val PAUSE_MS = 350L
        const val WORD_PAUSE_MS = 700L
        const val VOLUME_BAR_MS = 10_000
        const val KEY_LETTER = "word_letter"
        const val KEY_WORD = "word_word"
    }
}
