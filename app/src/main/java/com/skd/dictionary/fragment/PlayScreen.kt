package com.skd.dictionary.fragment

import android.animation.ObjectAnimator
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.skd.dictionary.R
import com.skd.dictionary.utils.ClipPlayer
import com.skd.dictionary.utils.ReadGames
import com.skd.dictionary.utils.WordRound
import com.skd.dictionary.view.BalloonPopView

/**
 * The word games of the Read tab, ten rounds, each age group with its own games (see [WordRound]):
 * - find (Nursery): the word is said; the child taps its picture, which has the word under it;
 * - picture pop (Nursery): the word is said; the child pops the balloon with its picture and word,
 *   and the balloons are big and slow;
 * - letter (LKG): pop the letter the word starts with;
 * - pop (UKG): the word is said; the child pops the balloon with that word, among balloons with
 *   words that look or sound alike;
 * - rhyme (UKG): pop the word that rhymes with the one shown and said;
 * - build: under the picture, the child puts the word's letters in order, each said as it lands;
 * - read: the word is written on a card, not said; the child reads it and taps its picture.
 * Every word is said aloud once it is found, so the child hears what they read.
 */
class PlayScreen(
    private val root: View,
    private val clips: ClipPlayer,
    private val cheers: Map<String, List<String>>,
    private val onClose: () -> Unit,
) : BalloonPopView.Listener {

    private val context = root.context
    private val density = context.resources.displayMetrics.density
    private val sky: BalloonPopView = root.findViewById(R.id.balloonSky)
    private val prompt: TextView = root.findViewById(R.id.tvPlayPrompt)
    private val score: TextView = root.findViewById(R.id.tvPlayScore)
    private val done: View = root.findViewById(R.id.playDone)
    private val doneText: TextView = root.findViewById(R.id.tvPlayDone)
    private val build: View = root.findViewById(R.id.playBuild)
    private val buildPicture: TextView = root.findViewById(R.id.tvBuildPicture)
    private val slots: LinearLayout = root.findViewById(R.id.buildSlots)
    private val tiles: LinearLayout = root.findViewById(R.id.buildTiles)
    private val read: View = root.findViewById(R.id.playRead)
    private val readWord: TextView = root.findViewById(R.id.tvReadWord)
    private val pictures: LinearLayout = root.findViewById(R.id.readPictures)

    private var rounds: List<WordRound> = emptyList()
    private var index = 0
    private var misses = 0
    private var placed = 0
    private var locked = false

    init {
        sky.listener = this
        root.findViewById<View>(R.id.btnPlayBack).setOnClickListener { onClose() }
        root.findViewById<View>(R.id.btnPlayHear).setOnClickListener { if (index < rounds.size && !done.isVisible) hear() }
        root.findViewById<View>(R.id.btnPlayAgain).setOnClickListener { start(rounds) }
        root.findViewById<View>(R.id.btnPlayDoneBack).setOnClickListener { onClose() }
        // The picture of the word to build says the word again
        buildPicture.setOnClickListener { if (index < rounds.size && !locked) clips.say(current.word) }
        readWord.setOnClickListener { if (index < rounds.size && current.game == ReadGames.FIND && !locked) hear() }
    }

    val isOpen get() = root.isVisible

    fun start(list: List<WordRound>) {
        rounds = list
        index = 0
        root.isVisible = true
        done.isVisible = false
        sky.clear()
        showScore()
        sky.post { round() }
    }

    fun close() {
        sky.clear()
        clips.stopSpeaking()
        root.isVisible = false
    }

    fun pause() = sky.endRound()

    private val current get() = rounds[index]

    private fun round() {
        if (!root.isVisible) return
        val r = current
        misses = 0
        locked = false
        sky.clear()
        build.isVisible = r.game == ReadGames.BUILD
        read.isVisible = r.game == ReadGames.READ || r.game == ReadGames.FIND
        sky.gentle = r.game == ReadGames.PICTURE_POP
        // The prompt shows the picture (never the word, so the child has to read it)
        prompt.text = when (r.game) {
            ReadGames.POP -> "🎈 " + r.picture.ifEmpty { "👂" }
            ReadGames.PICTURE_POP -> "🎈 👂"
            ReadGames.LETTER -> "🔤 " + r.picture + "  " + context.getString(R.string.play_letter_hint)
            ReadGames.RHYME -> "🎵 " + context.getString(R.string.play_rhyme_hint) + " " + r.picture
            ReadGames.FIND -> "👂 " + context.getString(R.string.play_find_hint)
            ReadGames.BUILD -> "🧱 " + context.getString(R.string.play_build_hint)
            else -> "👀 " + context.getString(R.string.play_read_hint)
        }
        prompt.scaleX = 0.6f
        prompt.scaleY = 0.6f
        prompt.animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(OvershootInterpolator(2.5f)).start()
        when (r.game) {
            in ReadGames.BALLOONS -> sky.startRound(r.target, r.others)
            ReadGames.BUILD -> setUpBuild(r)
            else -> setUpRead(r)
        }
        clips.say(r.prompt)
    }

    /** Says the round again; in a balloon round, sends up balloons again too. */
    private fun hear() {
        val r = current
        if (r.game in ReadGames.BALLOONS && !locked) sky.startRound(r.target, r.others)
        clips.say(r.prompt)
    }

    // ---- pop ------------------------------------------------------------------------------------

    override fun onPopped(label: String) {
        clips.sound(ClipPlayer.POP)
        sky.endRound()
        locked = true
        val r = current
        when (r.game) {
            // "c ... cat", and "cat ... hat": the child hears how they go together
            ReadGames.LETTER -> clips.say(r.target) { clips.say(r.word) { won() } }
            ReadGames.RHYME -> clips.say(r.picture) { clips.say(r.word) { won() } }
            else -> clips.say(r.word) { won() }
        }
    }

    override fun onMissed(label: String) {
        if (locked) return
        clips.sound(ClipPlayer.BOOP)
        misses++
        // After two misses the right balloon gets a gold ring
        if (misses >= 2) sky.help = true
        // Say the word that was tapped, so the child hears the difference
        clips.say(current.said(label))
    }

    // ---- build ----------------------------------------------------------------------------------

    private fun setUpBuild(r: WordRound) {
        placed = 0
        buildPicture.text = r.picture
        buildPicture.scaleX = 0.3f
        buildPicture.scaleY = 0.3f
        buildPicture.animate().scaleX(1f).scaleY(1f).setDuration(450).setInterpolator(OvershootInterpolator(2.5f)).start()
        slots.removeAllViews()
        tiles.removeAllViews()
        val size = (if (r.letters.size > 4) 54 else 62) * density
        r.letters.forEach { _ ->
            slots.addView(TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(size.toInt(), size.toInt()).apply { setMargins(gap(), 0, gap(), 0) }
                background = ContextCompat.getDrawable(context, R.drawable.bg_letter_slot)
                gravity = Gravity.CENTER
                textSize = 32f
                setTextColor(ContextCompat.getColor(context, R.color.play_grape))
                paint.isFakeBoldText = true
            })
        }
        var mixed = r.letters.shuffled()
        if (r.letters.size > 1) while (mixed == r.letters) mixed = r.letters.shuffled()
        mixed.forEachIndexed { i, letter ->
            tiles.addView(TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(size.toInt(), (size + 5 * density).toInt()).apply { setMargins(gap(), 0, gap(), 0) }
                background = ContextCompat.getDrawable(context, R.drawable.bg_letter_tile)
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, (5 * density).toInt())
                text = letter
                textSize = 30f
                setTextColor(0xFFFFFFFF.toInt())
                paint.isFakeBoldText = true
                contentDescription = letter
                alpha = 0f
                translationY = 60 * density
                animate().alpha(1f).translationY(0f).setStartDelay(300L + 90L * i).setDuration(380)
                    .setInterpolator(OvershootInterpolator(1.6f)).start()
                setOnClickListener { place(this) }
            })
        }
    }

    private fun gap() = (4 * density).toInt()

    /** A letter tapped: it flies into the next slot if it comes next in the word, or wobbles. */
    private fun place(tile: TextView) {
        if (locked) return
        val letters = current.letters
        val letter = tile.text.toString()
        if (placed < letters.size && letters[placed].equals(letter, ignoreCase = true)) {
            val slot = slots.getChildAt(placed) as TextView
            placed++
            val from = IntArray(2).also { tile.getLocationOnScreen(it) }
            val to = IntArray(2).also { slot.getLocationOnScreen(it) }
            tile.isEnabled = false
            tile.animate().translationXBy((to[0] - from[0]).toFloat()).translationYBy((to[1] - from[1]).toFloat())
                .setDuration(320).withEndAction {
                    tile.visibility = View.INVISIBLE
                    slot.text = letter
                    slot.background = ContextCompat.getDrawable(context, R.drawable.bg_letter_tile)
                    slot.setTextColor(0xFFFFFFFF.toInt())
                    slot.scaleX = 1.25f; slot.scaleY = 1.25f
                    slot.animate().scaleX(1f).scaleY(1f).setDuration(250).start()
                    if (placed == letters.size) {
                        locked = true
                        clips.sound(ClipPlayer.CHIME)
                        // The whole word hops, and is said
                        for (i in 0 until slots.childCount) {
                            slots.getChildAt(i).animate().translationY(-18 * density).setStartDelay(70L * i).setDuration(180)
                                .withEndAction { slots.getChildAt(i)?.animate()?.translationY(0f)?.setDuration(180)?.start() }.start()
                        }
                        root.postDelayed({ clips.say(current.word) { won() } }, 450)
                    } else {
                        clips.say(letter)
                    }
                }.start()
        } else {
            clips.sound(ClipPlayer.BOOP)
            misses++
            ObjectAnimator.ofFloat(tile, View.TRANSLATION_X, 0f, -14f, 12f, -8f, 4f, 0f).setDuration(380).start()
            // After a few misses, the next letter glows to help
            if (misses % 3 == 0) {
                val want = letters.getOrNull(placed)
                (0 until tiles.childCount).map { tiles.getChildAt(it) as TextView }
                    .firstOrNull { it.isEnabled && it.text.toString().equals(want, ignoreCase = true) }
                    ?.animate()?.scaleX(1.25f)?.scaleY(1.25f)?.setDuration(250)
                    ?.withEndAction { /* stays big until used */ }?.start()
            }
        }
    }

    // ---- read -----------------------------------------------------------------------------------

    private fun setUpRead(r: WordRound) {
        val find = r.game == ReadGames.FIND
        // In find, the word is heard, not read: the card shows an ear to hear it again
        readWord.text = if (find) "👂" else r.word
        readWord.rotation = -4f
        readWord.scaleX = 0.5f
        readWord.scaleY = 0.5f
        readWord.animate().rotation(0f).scaleX(1f).scaleY(1f).setDuration(450)
            .setInterpolator(OvershootInterpolator(2f)).start()
        pictures.removeAllViews()
        val right = if (find) "${r.picture} ~ ${r.word}" else r.picture
        (listOf(right) + r.others).shuffled().forEachIndexed { i, card ->
            val picture = card.substringBefore("~").trim()
            val word = if (find) r.said(card) else ""
            pictures.addView(TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, ((if (find) 140 else 118) * density).toInt(), 1f).apply {
                    setMargins(gap() * 2, 0, gap() * 2, 0)
                }
                background = ContextCompat.getDrawable(context, R.drawable.bg_quiz_answer)
                gravity = Gravity.CENTER
                // In find each picture has its word under it, small
                text = if (word.isEmpty()) picture else android.text.SpannableString("$picture\n$word").apply {
                    setSpan(android.text.style.RelativeSizeSpan(0.42f), picture.length + 1, length, 0)
                }
                textSize = if (picture.codePointCount(0, picture.length) > 2) 30f else 50f
                setTextColor(0xFF1A2433.toInt())
                alpha = 0f
                translationY = 50 * density
                animate().alpha(1f).translationY(0f).setStartDelay(250L + 100L * i).setDuration(350).start()
                setOnClickListener { pick(this, card == right, word) }
            })
        }
    }

    private fun pick(card: View, right: Boolean, word: String = "") {
        if (locked) return
        if (right) {
            locked = true
            clips.sound(ClipPlayer.CHIME)
            card.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.quiz_right))
            card.animate().scaleX(1.15f).scaleY(1.15f).setDuration(220).setInterpolator(OvershootInterpolator(3f)).start()
            for (i in 0 until pictures.childCount) pictures.getChildAt(i).takeIf { it !== card }?.animate()?.alpha(0.3f)?.start()
            // Now the word is said, so the child hears what they read
            clips.say(current.word) { won() }
        } else {
            clips.sound(ClipPlayer.BOOP)
            misses++
            card.isEnabled = false
            ObjectAnimator.ofFloat(card, View.TRANSLATION_X, 0f, -16f, 14f, -8f, 4f, 0f).setDuration(400).start()
            card.animate().alpha(0.4f).setDuration(300).start()
            // In find, the picture tapped says its own word, so the child hears the difference
            if (word.isNotEmpty()) clips.say(word)
            else clips.say(cheers["again"].orEmpty().randomOrNull() ?: "Try again!")
        }
    }

    // ---- between rounds -------------------------------------------------------------------------

    private fun showScore() {
        score.text = context.getString(R.string.play_score, index, rounds.size)
    }

    private fun won() {
        if (!root.isVisible) return
        index++
        showScore()
        score.animate().scaleX(1.3f).scaleY(1.3f).setDuration(150).withEndAction {
            score.animate().scaleX(1f).scaleY(1f).setDuration(200).start()
        }.start()
        clips.say(cheers["right"].orEmpty().randomOrNull() ?: "Well done!") {
            root.postDelayed({ if (index < rounds.size) round() else finish() }, 600)
        }
    }

    private fun finish() {
        if (!root.isVisible) return
        build.isVisible = false
        read.isVisible = false
        sky.clear()
        done.isVisible = true
        doneText.text = context.getString(R.string.play_done, rounds.size)
        val party = root.findViewById<View>(R.id.tvPlayParty)
        party.scaleX = 0f; party.scaleY = 0f
        party.animate().scaleX(1f).scaleY(1f).setDuration(600).setInterpolator(OvershootInterpolator(2f)).start()
        clips.say(cheers["play_done"].orEmpty().firstOrNull() ?: "Hooray!")
    }
}
