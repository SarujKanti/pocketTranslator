package com.skd.dictionary.fragment

import androidx.appcompat.widget.AppCompatTextView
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
import com.skd.dictionary.utils.Drawings
import com.skd.dictionary.utils.TvSupport
import com.skd.dictionary.utils.ReadGames
import com.skd.dictionary.utils.WordRound
import com.skd.dictionary.view.BalloonPopView
import com.skd.dictionary.view.ConfettiView

/**
 * The word games of the Read tab. It opens on a game picker: a bright tile for each of the six or
 * seven games of the age group, with the stars won in it so far. A game is six rounds (two boards
 * of memory match). The games (see [WordRound]):
 * - fishing: fish swim across a pond, each with a word (with its picture for Nursery); catch the
 *   one that is said;
 * - memory match: flip two cards; a picture and its word go together (for Nursery, two the same);
 * - missing letter: the word with a gap under its picture; tap the letter that fills it;
 * - sentence train (UKG): tap the words in order to hitch the cars, and the sentence is read;
 * - peekaboo (Nursery): pictures hide behind trees; find where the word that is said is hiding;
 * - letter balloons (LKG): pop the balloon with the letter the word starts with;
 * - feed the bunny (Nursery): feed the bunny the picture and word that is said;
 * - find (Nursery): the word is said; the child taps its picture, which has the word under it;
 * - picture pop (Nursery): the word is said; the child pops the balloon with its picture and word,
 *   and the balloons are big and slow;
 * - letter (LKG): feed the hungry monkey the letter the word starts with;
 * - pop (UKG): the word is said; the child feeds the hungry frog the treat with that word, among
 *   treats with words that look or sound alike;
 * - rhyme (UKG): feed the bear the word that rhymes with the one shown and said;
 * - build: under the picture, the child puts the word's letters in order, each said as it lands;
 * - read: the word is written on a card, not said; the child reads it and taps its picture.
 * Every word is said aloud once it is found, so the child hears what they read. A reading buddy
 * hops for every right answer, stars fill up along the top, stars and paper fly, and the end shows
 * one to three stars by how many tries it took.
 */
class PlayScreen(
    private val root: View,
    private val clips: ClipPlayer,
    private var cheers: Map<String, List<String>>,
    private val onClose: () -> Unit,
) : BalloonPopView.Listener {

    /** Called when every word of the chosen game has been played: questions never repeat. */
    var onAllDone: (() -> Unit)? = null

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
    private val feed: View = root.findViewById(R.id.playFeed)
    private val friend: TextView = root.findViewById(R.id.tvFeedFriend)
    private val ask: TextView = root.findViewById(R.id.tvFeedAsk)
    private val treats: LinearLayout = root.findViewById(R.id.feedTreats)
    private val buddy: TextView = root.findViewById(R.id.tvPlayBuddy)
    private val confetti: ConfettiView = root.findViewById(R.id.playConfetti)
    private val starsBox: LinearLayout = root.findViewById(R.id.playStars)
    private val menu: View = root.findViewById(R.id.playMenu)
    private val menuTiles: LinearLayout = root.findViewById(R.id.menuTiles)
    private val board: LinearLayout = root.findViewById(R.id.playMemory)
    private val prefs = context.getSharedPreferences("wordbloom_play", android.content.Context.MODE_PRIVATE)
    /** The colour games, laid over the sky under the top bar. */
    private val colours = ColourStudio(
        root as android.widget.FrameLayout, clips, standalone = false, topRoom = (110 * density).toInt(),
        bottomRoom = context.resources.getDimensionPixelSize(R.dimen.play_buddy_room),
        below = prompt,
    )
    private val tileBacks = listOf(R.drawable.bg_quiz_tile_1, R.drawable.bg_quiz_tile_2, R.drawable.bg_quiz_tile_3, R.drawable.bg_quiz_tile_4)

    private var level = ""
    private var all: List<WordRound> = emptyList()
    private var game = ""
    private var menuBusy = false
    private var tileViews: List<TextView> = emptyList()

    /** Memory match: each card's word, whether it is open, and whether it has found its pair. */
    private class Card(val key: String, val face: CharSequence, val speaks: Boolean, var open: Boolean = false, var matched: Boolean = false)
    private var firstOpen: Pair<TextView, Card>? = null
    private var busy = false
    private var pairsLeft = 0

    private var rounds: List<WordRound> = emptyList()
    private var index = 0
    private var misses = 0
    private var allMisses = 0
    private var placed = 0
    private var locked = false
    /** Goes up whenever a game starts or stops, so a step left over from before is dropped. */
    private var turn = 0
    private var gapPulse: ObjectAnimator? = null
    private val swings = mutableListOf<ObjectAnimator>()

    init {
        sky.listener = this
        root.findViewById<View>(R.id.btnPlayBack).setOnClickListener { if (!backToMenu()) onClose() }
        root.findViewById<View>(R.id.btnMenuBack).setOnClickListener { onClose() }
        root.findViewById<View>(R.id.btnPlayHear).setOnClickListener { if (index < rounds.size && !done.isVisible && !menu.isVisible && !locked) hear() }
        root.findViewById<View>(R.id.btnPlayAgain).setOnClickListener { startGame(game) }
        root.findViewById<View>(R.id.btnPlayDoneBack).setOnClickListener { showMenu() }
        // The picture of the word to build says the word again
        buildPicture.setOnClickListener { if (index < rounds.size && !locked) clips.say(current.word) }
        readWord.setOnClickListener { if (index < rounds.size && current.game in listOf(ReadGames.FIND, ReadGames.PEEK) && !locked) hear() }
    }

    val isOpen get() = root.isVisible

    /** Opens the game picker of an age group, with all its rounds of every game. */
    /** The cheers of the language now being read. */
    fun setCheers(said: Map<String, List<String>>) {
        cheers = said
    }

    fun open(level: String, rounds: List<WordRound>) {
        this.level = level
        all = rounds
        root.isVisible = true
        showMenu()
    }

    /** From a game, back to the game picker. False when the picker is already showing. */
    fun backToMenu(): Boolean {
        if (!root.isVisible || menu.isVisible) return false
        showMenu()
        return true
    }

    private fun showMenu() {
        turn++
        colours.close()
        stopSwings()
        sky.clear()
        confetti.clear()
        clips.stopSpeaking()
        listOf(build, read, feed, board, done).forEach { it.isVisible = false }
        buddy.animate().cancel()
        buddy.isVisible = false
        menu.isVisible = true
        menuBusy = false
        menuTiles.removeAllViews()
        val games = all.map { it.game }.distinct()
        games.chunked(2).forEachIndexed { row, pair ->
            val line = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            menuTiles.addView(line, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (150 * density).toInt()).apply {
                topMargin = (12 * density).toInt()
            })
            pair.forEachIndexed { i, g ->
                val n = row * 2 + i
                val (name, icon) = ReadGames.NAMES[g] ?: (g to "🎮")
                val stars = prefs.getInt(starsKey(g), 0)
                val tile = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    background = ContextCompat.getDrawable(context, tileBacks[n % tileBacks.size])
                    setPadding(gap(), gap() * 2, gap(), gap() * 4)
                    isClickable = true
                    isFocusable = true
                    contentDescription = name
                }
                val iconView = AppCompatTextView(context).apply { text = icon; textSize = 52f; gravity = Gravity.CENTER }
                tile.addView(iconView)
                tile.addView(AppCompatTextView(context).apply {
                    text = name
                    textSize = 18f
                    gravity = Gravity.CENTER
                    setTextColor(0xFF1A2433.toInt())
                    paint.isFakeBoldText = true
                })
                tile.addView(AppCompatTextView(context).apply {
                    text = "★".repeat(stars) + "☆".repeat(3 - stars)
                    textSize = 18f
                    gravity = Gravity.CENTER
                    setTextColor(if (stars > 0) 0xFFFFA000.toInt() else 0xFF9AA5B4.toInt())
                })
                line.addView(tile, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    setMargins(gap() * 2, 0, gap() * 2, 0)
                })
                // The tiles bounce in one after another, and each icon keeps gently swinging
                tile.scaleX = 0.3f; tile.scaleY = 0.3f; tile.alpha = 0f
                tile.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(90L * n).setDuration(420)
                    .setInterpolator(OvershootInterpolator(2.2f)).start()
                swings += ObjectAnimator.ofFloat(iconView, View.ROTATION, -7f, 7f).apply {
                    duration = 1100L + 130L * n
                    repeatMode = android.animation.ValueAnimator.REVERSE
                    repeatCount = android.animation.ValueAnimator.INFINITE
                    start()
                }
                tile.setOnClickListener {
                    if (menuBusy) return@setOnClickListener
                    menuBusy = true
                    clips.sound(ClipPlayer.POP)
                    tile.animate().scaleX(1.12f).scaleY(1.12f).setDuration(160).withEndAction {
                        tile.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
                    }.start()
                    val t = turn
                    clips.say(name) { root.postDelayed({ if (t == turn && menu.isVisible) startGame(g) }, 250) }
                }
            }
        }
    }

    /** The menu's swinging icons stop when the menu goes, so they don't keep running unseen. */
    private fun stopSwings() {
        swings.forEach { it.cancel() }
        swings.clear()
    }

    /** Runs [then] after [ms], unless a game has started or stopped since. */
    private fun later(ms: Long, then: () -> Unit) {
        val t = turn
        root.postDelayed({ if (t == turn && root.isVisible && !menu.isVisible) then() }, ms)
    }

    private fun starsKey(g: String) = "stars_${level}_$g"

    private fun startGame(g: String) {
        game = g
        com.skd.dictionary.utils.KidRecord.begin(context, com.skd.dictionary.utils.KidRecord.PLAY)
        // Words this child has not played before come first; the game's words start over once used up
        val pool = all.filter { it.game == g }
        val fresh = com.skd.dictionary.utils.QuestionDiary.fresh(
            context, "play_${com.skd.dictionary.utils.ReadLanguage.code}_${level}_$g", pool, ReadGames.roundsOf(g),
        ) { it.game + "|" + it.word }
        if (fresh.isEmpty()) {
            onAllDone?.invoke()
            return
        }
        start(ReadGames.mix(fresh, ReadGames.roundsOf(g)))
    }

    private fun start(list: List<WordRound>) {
        turn++
        colours.close()
        stopSwings()
        rounds = list
        index = 0
        allMisses = 0
        root.isVisible = true
        menu.isVisible = false
        done.isVisible = false
        buddy.isVisible = true
        sky.clear()
        confetti.clear()
        bob()
        showScore()
        later(0) { round() }
    }

    fun close() {
        turn++
        colours.close()
        stopSwings()
        gapPulse?.cancel()
        menu.isVisible = false
        sky.clear()
        confetti.clear()
        buddy.animate().cancel()
        clips.stopSpeaking()
        root.isVisible = false
    }

    fun pause() = sky.endRound()

    private val current get() = rounds[index]

    private fun round() {
        if (!root.isVisible || menu.isVisible || index >= rounds.size) return
        gapPulse?.cancel()
        val r = current
        misses = 0
        locked = false
        sky.clear()
        build.isVisible = r.game in listOf(ReadGames.BUILD, ReadGames.MISSING, ReadGames.TRAIN)
        read.isVisible = r.game in listOf(ReadGames.READ, ReadGames.FIND, ReadGames.PEEK)
        feed.isVisible = r.game in ReadGames.FEED
        board.isVisible = r.game == ReadGames.MEMORY
        sky.gentle = r.game == ReadGames.PICTURE_POP || level == "nursery"
        sky.fishing = r.game == ReadGames.FISH
        // The prompt shows the picture (never the word, so the child has to read it)
        prompt.text = when (r.game) {
            ReadGames.POP -> "🍪 " + (ReadGames.hint(ReadGames.POP) ?: context.getString(R.string.play_feed_hint))
            ReadGames.PICTURE_POP -> "🎈 👂"
            ReadGames.LETTER -> "🍌 " + (ReadGames.hint(ReadGames.LETTER) ?: context.getString(R.string.play_feed_letter_hint))
            ReadGames.RHYME -> "🎵 " + (ReadGames.hint(ReadGames.RHYME) ?: context.getString(R.string.play_feed_rhyme_hint))
            ReadGames.FIND -> "👂 " + (ReadGames.hint(ReadGames.FIND) ?: context.getString(R.string.play_find_hint))
            ReadGames.BUILD -> "🧱 " + (ReadGames.hint(ReadGames.BUILD) ?: context.getString(R.string.play_build_hint))
            ReadGames.FISH -> "🎣 " + (ReadGames.hint(ReadGames.FISH) ?: context.getString(R.string.play_fish_hint))
            ReadGames.MEMORY -> "🃏 " + (ReadGames.hint(ReadGames.MEMORY) ?: context.getString(R.string.play_memory_hint))
            ReadGames.MISSING -> "❓ " + (ReadGames.hint(ReadGames.MISSING) ?: context.getString(R.string.play_missing_hint))
            ReadGames.TRAIN -> "🚂 " + (ReadGames.hint(ReadGames.TRAIN) ?: context.getString(R.string.play_train_hint))
            ReadGames.PEEK -> "🙈 " + (ReadGames.hint(ReadGames.PEEK) ?: context.getString(R.string.play_peek_hint))
            ReadGames.LETTER_POP -> "🎈 " + (ReadGames.hint(ReadGames.LETTER_POP) ?: context.getString(R.string.play_letter_pop_hint))
            ReadGames.FEED_PICTURE -> "🥕 " + (ReadGames.hint(ReadGames.FEED_PICTURE) ?: context.getString(R.string.play_bunny_hint))
            ReadGames.COLOUR_POP -> "🎈 " + context.getString(R.string.play_colour_pop_hint)
            ReadGames.COLOUR_PAINT -> "🖍️ " + context.getString(R.string.play_colour_paint_hint)
            ReadGames.COLOUR_FREE -> "🖍️ " + context.getString(R.string.play_colour_free_hint)
            else -> "👀 " + (ReadGames.hint(ReadGames.READ) ?: context.getString(R.string.play_read_hint))
        }
        prompt.scaleX = 0.6f
        prompt.scaleY = 0.6f
        prompt.animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(OvershootInterpolator(2.5f)).start()
        if (r.game in ReadGames.COLOUR_GAMES) return colourRound(r)
        when (r.game) {
            in ReadGames.BALLOONS -> {
                sky.startRound(r.target, r.others)
                // On a TV the remote picks the balloons, so it starts in the sky
                if (TvSupport.isTv(context)) sky.post { sky.requestFocus() }
            }
            in ReadGames.FEED -> setUpFeed(r)
            ReadGames.BUILD, ReadGames.TRAIN -> setUpBuild(r)
            ReadGames.MISSING -> setUpMissing(r)
            ReadGames.MEMORY -> setUpMemory(r)
            else -> setUpRead(r)
        }
        clips.say(r.prompt)
    }

    /** Says the round again; in a balloon round, sends up balloons again too. */
    private fun hear() {
        val r = current
        if (r.game in ReadGames.COLOUR_GAMES) return colours.sayAgain()
        if (r.game in ReadGames.BALLOONS && !locked) sky.startRound(r.target, r.others)
        clips.say(r.prompt)
    }

    // ---- colours -------------------------------------------------------------------------------

    /** A round of a colour game: the colour game plays it, and its wrong tries count here too. */
    private fun colourRound(r: WordRound) {
        val t = turn
        val done: (Int) -> Unit = { misses ->
            if (t == turn) {
                allMisses += misses
                colours.close()
                locked = true
                won()
            }
        }
        if (r.game == ReadGames.COLOUR_POP) {
            colours.pop(r.word, r.others, done)
            return
        }
        val drawing = Drawings.get(context, r.word)?.withMain(r.picture.ifEmpty { null })?.copy(thing = r.thing)
        if (drawing == null) {
            done(0)
            return
        }
        val mode = when {
            r.game == ReadGames.COLOUR_FREE -> ColourStudio.Mode.FREE
            level == "ukg" -> ColourStudio.Mode.MATCH_ALL
            else -> ColourStudio.Mode.MATCH
        }
        colours.paint(drawing, mode, done)
    }

    // ---- pop ------------------------------------------------------------------------------------

    override fun onPopped(label: String) {
        clips.sound(ClipPlayer.POP)
        party(sky)
        sky.endRound()
        locked = true
        val r = current
        when (r.game) {
            // "c ... cat", and "cat ... hat": the child hears how they go together
            ReadGames.LETTER, ReadGames.LETTER_POP -> clips.say(r.target) { clips.say(r.word) { won() } }
            ReadGames.RHYME -> clips.say(r.picture) { clips.say(r.word) { won() } }
            else -> clips.say(r.word) { won() }
        }
    }

    override fun onMissed(label: String) {
        if (locked) return
        clips.sound(ClipPlayer.BOOP)
        misses++
        allMisses++
        oops()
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
        slots.translationX = 0f
        val train = r.game == ReadGames.TRAIN
        val pieces = r.pieces
        val size = (if (pieces.size > 4) 54 else 62) * density
        // In the train the words are the cars: as wide as their word
        val width = if (train) LinearLayout.LayoutParams.WRAP_CONTENT else size.toInt()
        pieces.forEach { _ ->
            slots.addView(AppCompatTextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(width, size.toInt()).apply { setMargins(gap(), 0, gap(), 0) }
                background = ContextCompat.getDrawable(context, R.drawable.bg_letter_slot)
                gravity = Gravity.CENTER
                textSize = if (train) 22f else 32f
                if (train) { minWidth = (56 * density).toInt(); setPadding(gap() * 3, 0, gap() * 3, 0) }
                setTextColor(ContextCompat.getColor(context, R.color.play_grape))
                paint.isFakeBoldText = true
            })
        }
        var mixed = pieces.shuffled()
        if (pieces.size > 1) while (mixed == pieces) mixed = pieces.shuffled()
        // The train's words come in rows of three, so long sentences still fit
        tiles.orientation = if (train) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        val rows = if (train) mixed.chunked(3).map { LinearLayout(context).apply { gravity = Gravity.CENTER }.also { row ->
            tiles.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL; topMargin = gap() * 3
            })
        } } else emptyList()
        val made = mutableListOf<TextView>()
        mixed.forEachIndexed { i, letter ->
            val parent = if (train) rows[i / 3] else tiles
            parent.addView(AppCompatTextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(width, (size + 5 * density).toInt()).apply { setMargins(gap(), 0, gap(), 0) }
                background = ContextCompat.getDrawable(context, R.drawable.bg_letter_tile)
                gravity = Gravity.CENTER
                setPadding(if (train) gap() * 4 else 0, 0, if (train) gap() * 4 else 0, (5 * density).toInt())
                text = letter
                textSize = if (train) 24f else 30f
                setTextColor(0xFFFFFFFF.toInt())
                paint.isFakeBoldText = true
                contentDescription = letter
                alpha = 0f
                translationY = 60 * density
                animate().alpha(1f).translationY(0f).setStartDelay(300L + 90L * i).setDuration(380)
                    .setInterpolator(OvershootInterpolator(1.6f)).start()
                setOnClickListener { place(this) }
            }.also { made += it })
        }
        tileViews = made
    }

    /** How much the game around [v] was shrunk to fit the screen; moves on screen are divided by it. */
    private fun fitOf(v: View): Float {
        var p: android.view.ViewParent? = v.parent
        while (p != null) {
            if (p is com.skd.dictionary.view.FitBox) return p.fit.coerceAtLeast(0.1f)
            p = (p as? View)?.parent ?: return 1f
        }
        return 1f
    }

    private fun gap() = (4 * density).toInt()

    /** A letter tapped: it flies into the next slot if it comes next in the word, or wobbles. */
    private fun place(tile: TextView) {
        if (locked) return
        val letters = current.pieces
        val letter = tile.text.toString()
        if (placed < letters.size && letters[placed].equals(letter, ignoreCase = true)) {
            val slot = slots.getChildAt(placed) as TextView
            placed++
            val from = IntArray(2).also { tile.getLocationOnScreen(it) }
            val to = IntArray(2).also { slot.getLocationOnScreen(it) }
            tile.isEnabled = false
            tile.animate().translationXBy((to[0] - from[0]) / fitOf(tile)).translationYBy((to[1] - from[1]) / fitOf(tile))
                .setDuration(320).withEndAction {
                    tile.visibility = View.INVISIBLE
                    slot.text = letter
                    slot.setPadding(tile.paddingLeft, 0, tile.paddingRight, 0)
                    slot.background = ContextCompat.getDrawable(context, R.drawable.bg_letter_tile)
                    slot.setTextColor(0xFFFFFFFF.toInt())
                    slot.scaleX = 1.25f; slot.scaleY = 1.25f
                    slot.animate().scaleX(1f).scaleY(1f).setDuration(250).start()
                    if (placed == letters.size) {
                        locked = true
                        clips.sound(ClipPlayer.CHIME)
                        party(slots)
                        // The whole word hops, and is said
                        for (i in 0 until slots.childCount) {
                            slots.getChildAt(i).animate().translationY(-18 * density).setStartDelay(70L * i).setDuration(180)
                                .withEndAction { slots.getChildAt(i)?.animate()?.translationY(0f)?.setDuration(180)?.start() }.start()
                        }
                        // The train puffs off a little way and back
                        if (current.game == ReadGames.TRAIN) {
                            slots.animate().translationX(40 * density).setDuration(500).withEndAction {
                                slots.animate().translationX(0f).setDuration(500).start()
                            }.start()
                        }
                        later(450) { clips.say(current.word) { won() } }
                    } else {
                        clips.say(letter)
                    }
                }.start()
        } else {
            clips.sound(ClipPlayer.BOOP)
            misses++
            allMisses++
            oops()
            ObjectAnimator.ofFloat(tile, View.TRANSLATION_X, 0f, -14f, 12f, -8f, 4f, 0f).setDuration(380).start()
            // After a few misses, the next letter glows to help
            if (misses % 3 == 0) {
                val want = letters.getOrNull(placed)
                tileViews
                    .firstOrNull { it.isEnabled && it.text.toString().equals(want, ignoreCase = true) }
                    ?.animate()?.scaleX(1.25f)?.scaleY(1.25f)?.setDuration(250)
                    ?.withEndAction { /* stays big until used */ }?.start()
            }
        }
    }

    // ---- missing letter -------------------------------------------------------------------------

    private fun setUpMissing(r: WordRound) {
        buildPicture.text = r.picture
        buildPicture.scaleX = 0.3f
        buildPicture.scaleY = 0.3f
        buildPicture.animate().scaleX(1f).scaleY(1f).setDuration(450).setInterpolator(OvershootInterpolator(2.5f)).start()
        slots.removeAllViews()
        tiles.removeAllViews()
        slots.translationX = 0f
        tiles.orientation = LinearLayout.HORIZONTAL
        val size = (if (r.word.length > 4) 54 else 62) * density
        r.word.forEachIndexed { i, c ->
            val blank = i == r.gap
            slots.addView(AppCompatTextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(size.toInt(), size.toInt()).apply { setMargins(gap(), 0, gap(), 0) }
                background = ContextCompat.getDrawable(context, if (blank) R.drawable.bg_letter_slot else R.drawable.bg_letter_tile)
                gravity = Gravity.CENTER
                textSize = 32f
                text = if (blank) "?" else c.toString()
                setTextColor(if (blank) ContextCompat.getColor(context, R.color.play_grape) else 0xFFFFFFFF.toInt())
                paint.isFakeBoldText = true
                if (blank) {
                    // The gap pulses gently, so the child sees where the letter goes
                    gapPulse = ObjectAnimator.ofFloat(this, View.ALPHA, 1f, 0.45f).apply {
                        duration = 700
                        repeatMode = android.animation.ValueAnimator.REVERSE
                        repeatCount = 6
                        start()
                    }
                }
            })
        }
        val made = mutableListOf<TextView>()
        (listOf(r.target) + r.others).distinct().shuffled().forEachIndexed { i, letter ->
            tiles.addView(AppCompatTextView(context).apply {
                layoutParams = LinearLayout.LayoutParams((size + 8 * density).toInt(), (size + 13 * density).toInt()).apply {
                    setMargins(gap() * 2, 0, gap() * 2, 0)
                }
                background = ContextCompat.getDrawable(context, R.drawable.bg_letter_tile)
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, (5 * density).toInt())
                text = letter
                textSize = 34f
                setTextColor(0xFFFFFFFF.toInt())
                paint.isFakeBoldText = true
                contentDescription = letter
                alpha = 0f
                translationY = 60 * density
                animate().alpha(1f).translationY(0f).setStartDelay(300L + 110L * i).setDuration(380)
                    .setInterpolator(OvershootInterpolator(1.6f)).start()
                setOnClickListener { fillGap(this) }
            }.also { made += it })
        }
        tileViews = made
    }

    /** A letter tapped: the right one flies into the gap and the word is read; another wobbles. */
    private fun fillGap(tile: TextView) {
        if (locked) return
        val r = current
        val letter = tile.text.toString()
        if (letter == r.target) {
            locked = true
            val slot = slots.getChildAt(r.gap) as TextView
            val from = IntArray(2).also { tile.getLocationOnScreen(it) }
            val to = IntArray(2).also { slot.getLocationOnScreen(it) }
            tile.animate().translationXBy((to[0] - from[0]) / fitOf(tile)).translationYBy((to[1] - from[1]) / fitOf(tile))
                .setDuration(340).withEndAction {
                    tile.visibility = View.INVISIBLE
                    gapPulse?.cancel()
                    slot.animate().cancel()
                    slot.alpha = 1f
                    slot.text = r.word[r.gap].toString()
                    slot.background = ContextCompat.getDrawable(context, R.drawable.bg_letter_tile)
                    slot.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.quiz_right))
                    slot.setTextColor(0xFFFFFFFF.toInt())
                    clips.sound(ClipPlayer.CHIME)
                    party(slots)
                    for (i in 0 until slots.childCount) {
                        slots.getChildAt(i).animate().translationY(-18 * density).setStartDelay(70L * i).setDuration(180)
                            .withEndAction { slots.getChildAt(i)?.animate()?.translationY(0f)?.setDuration(180)?.start() }.start()
                    }
                    clips.say(r.target) { clips.say(r.word) { won() } }
                }.start()
        } else {
            clips.sound(ClipPlayer.BOOP)
            misses++
            allMisses++
            oops()
            tile.isEnabled = false
            tile.animate().alpha(0.4f).setDuration(300).start()
            ObjectAnimator.ofFloat(tile, View.TRANSLATION_X, 0f, -14f, 12f, -8f, 4f, 0f).setDuration(380).start()
            clips.say(letter)
            if (misses >= 2) tileViews.firstOrNull { it.text.toString() == r.target }
                ?.animate()?.scaleX(1.2f)?.scaleY(1.2f)?.setDuration(250)?.start()
        }
    }

    // ---- memory match ---------------------------------------------------------------------------

    private fun setUpMemory(r: WordRound) {
        board.removeAllViews()
        firstOpen = null
        busy = false
        val young = level == "nursery"
        val pairs = r.pairs
        pairsLeft = pairs.size
        // For Nursery two cards the same (picture and word); later a picture and its written word
        val cards = pairs.flatMap { (picture, word) ->
            val both = android.text.SpannableString("$picture\n$word").apply {
                setSpan(android.text.style.RelativeSizeSpan(0.5f), picture.length + 1, length, 0)
            }
            if (young) listOf(Card(word, both, true), Card(word, both, true))
            else listOf(Card(word, picture, true), Card(word, word, false))
        }.shuffled()
        val columns = if (cards.size <= 6) 3 else 4
        val height = ((if (young) 118 else 100) * density).toInt()
        cards.chunked(columns).forEachIndexed { row, list ->
            val line = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
            board.addView(line, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, height).apply {
                topMargin = if (row == 0) 0 else gap() * 3
            })
            list.forEachIndexed { i, card ->
                val view = AppCompatTextView(context).apply {
                    gravity = Gravity.CENTER
                    paint.isFakeBoldText = true
                    faceDown(this)
                    alpha = 0f
                    rotation = -20f
                    animate().alpha(1f).rotation(0f).setStartDelay(200L + 80L * (row * columns + i)).setDuration(380)
                        .setInterpolator(OvershootInterpolator(2f)).start()
                }
                view.setOnClickListener { flip(view, card) }
                line.addView(view, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    setMargins(gap() + 2, 0, gap() + 2, 0)
                })
            }
        }
    }

    private fun faceDown(view: TextView) {
        view.background = ContextCompat.getDrawable(context, R.drawable.bg_letter_tile)
        view.backgroundTintList = null
        view.text = "⭐"
        view.textSize = 30f
        view.setTextColor(0xFFFFFFFF.toInt())
    }

    private fun faceUp(view: TextView, card: Card) {
        view.background = ContextCompat.getDrawable(context, R.drawable.bg_game_choice)
        view.text = card.face
        view.textSize = when {
            level == "nursery" -> 34f
            card.speaks -> 44f
            card.key.length > 4 -> 20f
            else -> 26f
        }
        view.setTextColor(0xFF1A2433.toInt())
    }

    /** A card tapped: it turns over; two that go together stay up, two that don't turn back. */
    private fun flip(view: TextView, card: Card) {
        if (locked || busy || card.open || card.matched) return
        card.open = true
        clips.sound(ClipPlayer.POP)
        view.animate().scaleX(0f).setDuration(130).withEndAction {
            faceUp(view, card)
            view.animate().scaleX(1f).setDuration(130).start()
        }.start()
        // A picture says its word; a written word stays quiet, so the child reads it
        if (card.speaks) clips.say(card.key)
        val first = firstOpen
        if (first == null) {
            firstOpen = view to card
            return
        }
        firstOpen = null
        val (otherView, other) = first
        if (other.key == card.key) {
            card.matched = true
            other.matched = true
            pairsLeft--
            later(350) {
                listOf(view, otherView).forEach {
                    it.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.quiz_right))
                    it.animate().scaleX(1.12f).scaleY(1.12f).setDuration(180).withEndAction {
                        it.animate().scaleX(1f).scaleY(1f).setDuration(180).start()
                    }.start()
                }
                clips.sound(ClipPlayer.CHIME)
                party(view)
                if (pairsLeft == 0) {
                    locked = true
                    clips.say(card.key) { later(300) { won() } }
                } else {
                    clips.say(card.key)
                }
            }
        } else {
            busy = true
            later(1100) {
                clips.sound(ClipPlayer.BOOP)
                oops()
                listOf(view to card, otherView to other).forEach { (v, c) ->
                    c.open = false
                    v.animate().scaleX(0f).setDuration(130).withEndAction {
                        faceDown(v)
                        v.animate().scaleX(1f).setDuration(130).start()
                    }.start()
                }
                busy = false
            }
        }
    }

    // ---- read -----------------------------------------------------------------------------------

    private fun setUpRead(r: WordRound) {
        val peek = r.game == ReadGames.PEEK
        val find = r.game == ReadGames.FIND || peek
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
            pictures.addView(AppCompatTextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, ((if (find) 140 else 118) * density).toInt(), 1f).apply {
                    setMargins(gap() * 2, 0, gap() * 2, 0)
                }
                background = ContextCompat.getDrawable(context, R.drawable.bg_game_choice)
                gravity = Gravity.CENTER
                // In find each picture has its word under it, small
                text = if (word.isEmpty()) picture else android.text.SpannableString("$picture\n$word").apply {
                    setSpan(android.text.style.RelativeSizeSpan(0.42f), picture.length + 1, length, 0)
                }
                textSize = if (picture.codePointCount(0, picture.length) > 2) 30f else 50f
                setTextColor(0xFF1A2433.toInt())
                // In peekaboo each picture hides behind a tree until it is tapped
                if (peek) {
                    val shown = text
                    tag = shown
                    text = listOf("🌳", "🌲", "🌴")[i % 3]
                    textSize = 64f
                }
                alpha = 0f
                translationY = 50 * density
                animate().alpha(1f).translationY(0f).setStartDelay(250L + 100L * i).setDuration(350).start()
                setOnClickListener { if (peek) peekAt(this, card == right, word) else pick(this, card == right, word) }
            })
        }
    }

    /** Peekaboo: the tree swings aside to show the picture behind it, and the picture says its word. */
    private fun peekAt(card: TextView, right: Boolean, word: String) {
        if (locked || card.tag == null) return
        val shown = card.tag as CharSequence
        card.tag = null
        card.animate().rotationY(90f).setDuration(150).withEndAction {
            card.text = shown
            card.textSize = 44f
            card.rotationY = -90f
            card.animate().rotationY(0f).setDuration(150).withEndAction { pick(card, right, word) }.start()
        }.start()
    }

    private fun pick(card: View, right: Boolean, word: String = "") {
        if (locked) return
        if (right) {
            locked = true
            clips.sound(ClipPlayer.CHIME)
            card.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.quiz_right))
            card.animate().scaleX(1.15f).scaleY(1.15f).setDuration(220).setInterpolator(OvershootInterpolator(3f)).start()
            for (i in 0 until pictures.childCount) pictures.getChildAt(i).takeIf { it !== card }?.animate()?.alpha(0.3f)?.start()
            party(card)
            // Now the word is said, so the child hears what they read
            clips.say(current.word) { won() }
        } else {
            clips.sound(ClipPlayer.BOOP)
            misses++
            allMisses++
            oops()
            card.isEnabled = false
            ObjectAnimator.ofFloat(card, View.TRANSLATION_X, 0f, -16f, 14f, -8f, 4f, 0f).setDuration(400).start()
            card.animate().alpha(0.4f).setDuration(300).start()
            // In find, the picture tapped says its own word, so the child hears the difference
            if (word.isNotEmpty()) clips.say(word)
            else clips.say(cheers["again"].orEmpty().randomOrNull() ?: "Try again!")
        }
    }

    // ---- feed -----------------------------------------------------------------------------------

    private fun setUpFeed(r: WordRound) {
        friend.text = when (r.game) {
            ReadGames.LETTER -> "🐵"
            ReadGames.RHYME -> "🐻"
            ReadGames.FEED_PICTURE -> "🐰"
            else -> "🐸"
        }
        friend.rotation = 0f
        friend.scaleX = 0.3f
        friend.scaleY = 0.3f
        friend.animate().scaleX(1f).scaleY(1f).setDuration(450).setInterpolator(OvershootInterpolator(2.5f)).start()
        // What the friend wants: the picture of the word, or the word to rhyme with
        ask.text = when (r.game) {
            ReadGames.RHYME -> r.picture
            ReadGames.FEED_PICTURE -> "👂"
            else -> r.picture.ifEmpty { "👂" }
        }
        ask.textSize = if (r.game == ReadGames.RHYME) 34f else 44f
        ask.setOnClickListener { if (!locked) clips.say(r.prompt) }
        treats.removeAllViews()
        // The treat flies out of its row into the friend's mouth, so nothing may cut it off
        treats.clipChildren = false
        (feed as android.view.ViewGroup).clipChildren = false
        val pictures = r.game == ReadGames.FEED_PICTURE
        val choices = (listOf(r.target) + if (pictures) r.others else r.others.map { r.said(it) }).distinct().take(4).shuffled()
        val letters = r.game == ReadGames.LETTER
        val height = ((if (letters) 92 else 84) * density).toInt()
        choices.chunked(2).forEachIndexed { row, pair ->
            val line = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                clipChildren = false
            }
            treats.addView(line, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, height).apply {
                topMargin = if (row == 0) 0 else (14 * density).toInt()
            })
            pair.forEachIndexed { i, choice ->
                line.addView(AppCompatTextView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                        setMargins(gap() * 2, 0, gap() * 2, 0)
                    }
                    background = ContextCompat.getDrawable(context, if (letters) R.drawable.bg_letter_tile else R.drawable.bg_game_choice)
                    gravity = Gravity.CENTER
                    text = if ("~" in choice) {
                        val pic = choice.substringBefore("~").trim()
                        android.text.SpannableString("$pic\n${r.said(choice)}").apply {
                            setSpan(android.text.style.RelativeSizeSpan(0.5f), pic.length + 1, length, 0)
                        }
                    } else choice
                    textSize = when {
                        pictures -> 34f
                        letters -> 44f
                        choice.length > 7 -> 24f
                        else -> 32f
                    }
                    setTextColor(if (letters) 0xFFFFFFFF.toInt() else 0xFF1A2433.toInt())
                    paint.isFakeBoldText = true
                    contentDescription = r.said(choice)
                    alpha = 0f
                    scaleX = 0.4f
                    scaleY = 0.4f
                    animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(250L + 110L * (row * 2 + i)).setDuration(360)
                        .setInterpolator(OvershootInterpolator(2f)).start()
                    setOnClickListener { feedWith(this, choice == r.target, choice) }
                })
            }
        }
    }

    /** A treat tapped: the right one flies into the friend's mouth and is gobbled up. */
    private fun feedWith(treat: TextView, right: Boolean, label: String) {
        if (locked) return
        if (right) {
            locked = true
            clips.sound(ClipPlayer.POP)
            val from = IntArray(2).also { treat.getLocationOnScreen(it) }
            val to = IntArray(2).also { friend.getLocationOnScreen(it) }
            val dx = to[0] + friend.width / 2f - (from[0] + treat.width / 2f)
            val dy = to[1] + friend.height * 0.6f - (from[1] + treat.height / 2f)
            treat.bringToFront()
            treat.animate().translationXBy(dx / fitOf(treat)).translationYBy(dy / fitOf(treat)).scaleX(0.2f).scaleY(0.2f).alpha(0.2f)
                .setDuration(420).withEndAction {
                    treat.visibility = View.INVISIBLE
                    // Gobble: squash and stretch, then a happy wiggle
                    friend.animate().scaleX(1.25f).scaleY(0.8f).setDuration(120).withEndAction {
                        friend.animate().scaleX(0.9f).scaleY(1.2f).setDuration(120).withEndAction {
                            friend.animate().scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(OvershootInterpolator(3f)).start()
                        }.start()
                    }.start()
                    ObjectAnimator.ofFloat(friend, View.ROTATION, 0f, -12f, 12f, -6f, 0f).setDuration(500).start()
                    clips.sound(ClipPlayer.CHIME)
                    party(friend)
                    val r = current
                    val then = { clips.say(cheers["yum"].orEmpty().randomOrNull() ?: "Yum yum!") { won() } }
                    when (r.game) {
                        ReadGames.LETTER -> clips.say(r.target) { clips.say(r.word) { then() } }
                        // The rhyme game is about sounds, not food: say the two rhyming words, then a cheer.
                        ReadGames.RHYME -> clips.say(r.picture) { clips.say(r.word) { won() } }
                        else -> clips.say(r.word) { then() }
                    }
                }.start()
        } else {
            clips.sound(ClipPlayer.BOOP)
            misses++
            allMisses++
            oops()
            ObjectAnimator.ofFloat(treat, View.TRANSLATION_X, 0f, -16f, 14f, -8f, 4f, 0f).setDuration(400).start()
            treat.animate().alpha(0.45f).setDuration(300).start()
            treat.isEnabled = false
            // The friend shakes its head, and the word tapped is said, so the child hears the difference
            ObjectAnimator.ofFloat(friend, View.ROTATION, 0f, -10f, 10f, -10f, 10f, 0f).setDuration(500).start()
            clips.say(current.said(label))
            // After two misses the right treat glows
            if (misses >= 2) {
                for (i in 0 until treats.childCount) {
                    val line = treats.getChildAt(i) as LinearLayout
                    for (j in 0 until line.childCount) {
                        val t = line.getChildAt(j) as TextView
                        if (t.contentDescription == current.said(current.target)) {
                            t.animate().scaleX(1.12f).scaleY(1.12f).setDuration(250).start()
                        }
                    }
                }
            }
        }
    }

    // ---- the buddy and the party --------------------------------------------------------------

    /** The buddy bobs gently while the child plays. */
    private fun bob() {
        if (!root.isVisible) return
        buddy.animate().translationY(-8 * density).setDuration(900).withEndAction {
            buddy.animate().translationY(0f).setDuration(900).withEndAction { bob() }.start()
        }.start()
    }

    /** A right answer: the buddy jumps and spins, and stars fly out of [from]. */
    private fun party(from: View) {
        buddy.animate().cancel()
        buddy.animate().translationY(-60 * density).rotationBy(360f).setDuration(380).withEndAction {
            buddy.animate().translationY(0f).setDuration(300).setInterpolator(OvershootInterpolator(2f)).withEndAction { bob() }.start()
        }.start()
        val at = IntArray(2).also { from.getLocationOnScreen(it) }
        val base = IntArray(2).also { confetti.getLocationOnScreen(it) }
        confetti.burst(at[0] - base[0] + from.width / 2f, at[1] - base[1] + from.height / 2f)
    }

    /** A miss: the buddy tilts its head, kindly. */
    private fun oops() {
        ObjectAnimator.ofFloat(buddy, View.ROTATION, 0f, -18f, 0f).setDuration(500).start()
    }

    // ---- between rounds -------------------------------------------------------------------------

    /** A star for every round: gold for each one read, pale for the ones to come. */
    private fun showScore() {
        val text = android.text.SpannableStringBuilder()
        for (i in 0 until rounds.size) {
            val start = text.length
            text.append(if (i < index) "★" else "☆")
            text.setSpan(
                android.text.style.ForegroundColorSpan(if (i < index) 0xFFFFB300.toInt() else 0xFFC9D2DE.toInt()),
                start, text.length, 0,
            )
        }
        score.text = text
        score.contentDescription = context.getString(R.string.play_score, index, rounds.size)
    }

    private fun won() {
        if (!root.isVisible || menu.isVisible || index >= rounds.size) return
        index++
        showScore()
        score.animate().scaleX(1.3f).scaleY(1.3f).setDuration(150).withEndAction {
            score.animate().scaleX(1f).scaleY(1f).setDuration(200).start()
        }.start()
        clips.say(cheers["right"].orEmpty().randomOrNull() ?: "Well done!") {
            later(600) { if (index < rounds.size) round() else finish() }
        }
    }

    private fun finish() {
        if (!root.isVisible) return
        build.isVisible = false
        read.isVisible = false
        feed.isVisible = false
        board.isVisible = false
        sky.clear()
        done.isVisible = true
        buddy.isVisible = false
        confetti.rain()
        // Three stars for few misses, two for some, one for finishing
        val earned = when {
            allMisses <= rounds.size / 3 -> 3
            allMisses <= rounds.size -> 2
            else -> 1
        }
        if (earned > prefs.getInt(starsKey(game), 0)) prefs.edit().putInt(starsKey(game), earned).apply()
        starsBox.removeAllViews()
        for (i in 0 until 3) {
            starsBox.addView(AppCompatTextView(context).apply {
                text = "⭐"
                textSize = 48f
                alpha = if (i < earned) 1f else 0.2f
                scaleX = 0f
                scaleY = 0f
                animate().scaleX(1f).scaleY(1f).setStartDelay(500L + 350L * i).setDuration(400)
                    .setInterpolator(OvershootInterpolator(3f))
                    .withStartAction { if (i < earned) clips.sound(ClipPlayer.SPARKLE) }.start()
            })
        }
        doneText.text = when (game) {
            ReadGames.COLOUR_POP -> context.getString(R.string.play_done_balloons, rounds.size)
            ReadGames.COLOUR_PAINT, ReadGames.COLOUR_FREE -> context.getString(R.string.play_done_pictures, rounds.size)
            else -> context.getString(R.string.play_done, rounds.size)
        }
        // The score: rounds right at the first try. Every score is kept, and the best one shown
        val got = (rounds.size - allMisses).coerceIn(0, rounds.size)
        val key = "play_${com.skd.dictionary.utils.ReadLanguage.code}_${level}_$game"
        val label = "Word games · ${level.uppercase()} · ${ReadGames.NAMES[game]?.first ?: game}"
        val newBest = com.skd.dictionary.utils.KidRecord.score(context, key, label, got, rounds.size)
        com.skd.dictionary.utils.KidRecord.best(context, key)?.let { best ->
            doneText.append("\n" + context.getString(
                if (newBest && best.plays > 1) R.string.score_new_best else R.string.score_best, best.best, best.outOf))
        }
        val party = root.findViewById<View>(R.id.tvPlayParty)
        party.scaleX = 0f; party.scaleY = 0f
        party.animate().scaleX(1f).scaleY(1f).setDuration(600).setInterpolator(OvershootInterpolator(2f)).start()
        clips.say(cheers["play_done"].orEmpty().firstOrNull() ?: "Hooray!")
    }
}
