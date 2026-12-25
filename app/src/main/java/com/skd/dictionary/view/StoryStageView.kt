package com.skd.dictionary.view

import androidx.appcompat.widget.AppCompatTextView
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import com.skd.dictionary.utils.StageCast
import kotlin.random.Random

/**
 * A little stage above the story or poem being read: its picture (one for a poem, a beginning,
 * middle and end for a story, from assets/read/en/pictures), or a drawn sky with hills, water or
 * trees when it has none; and the characters of the sentence being read, who pop in, bob along
 * while the story plays, and wiggle and say their name when tapped. Tapping the picture makes
 * them all jump. In a poem with music, notes float up from the stage.
 */
class StoryStageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val actors = mutableListOf<TextView>()
    private val bobs = mutableListOf<ValueAnimator>()
    private var cast: List<String> = emptyList()
    private var names: Map<String, String> = emptyMap()
    private var art: List<Bitmap> = emptyList()
    private var artShown = -1
    /** True in a story book: the picture follows the page, not the sentence being read. */
    private var paged = false
    private val targets = mutableListOf<TextView>()

    /** Puts each target back inside the painting, once the painting has its final place. */
    private val placers = mutableListOf<() -> Unit>()

    /** Words laid over the top of the picture: the targets are kept clear of them. */
    var cover: View? = null
    /** What falls gently over a poem's picture (rain, snow, stars, leaves), or null. */
    private var weather: String? = null
    private val weatherMaker = object : Runnable {
        override fun run() {
            val drop = weather ?: return
            if (!isAttachedToWindow) return
            fall(drop)
            postDelayed(this, if (drop == "💧") 260L else 620L)
        }
    }
    private val clap = AppCompatTextView(context).apply {
        text = "👏"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
        gravity = Gravity.CENTER
        val pad = (8 * density).toInt()
        setPadding(pad, pad, pad, pad)
        background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(0xE6FFFFFF.toInt())
        }
        visibility = View.GONE
        elevation = 4 * density
    }
    private val artView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        visibility = View.GONE
        // Round corners, as the picture sits inside the card with room around it
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, artRadius)
            }
        }
        setOnClickListener { cheer() }
    }

    /** Says a word aloud: the name of a character the child tapped. */
    var onSay: ((String) -> Unit)? = null
    private var scene = StageCast.Scene.MEADOW
    private var night = false
    private var playing = false
    private var notes = false
    private val corner = 22 * density
    private val clip = Path()
    private val counter = AppCompatTextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        setTextColor(0xFF00339A.toInt())
        setPadding((10 * density).toInt(), (4 * density).toInt(), (10 * density).toInt(), (4 * density).toInt())
        background = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = 99 * density
            setColor(0xD9FFFFFF.toInt())
        }
        visibility = View.GONE
    }
    private val noteMaker = object : Runnable {
        override fun run() {
            if (!playing || !notes || !isAttachedToWindow) return
            floatNote()
            postDelayed(this, 700)
        }
    }

    init {
        setWillNotDraw(false)
        clipChildren = true
        addView(artView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        setOnClickListener { cheer() }
        addView(counter, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.START
            setMargins((12 * density).toInt(), (10 * density).toInt(), 0, 0)
        })
        addView(clap, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.END
            setMargins(0, (8 * density).toInt(), (8 * density).toInt(), 0)
        })
        contentDescription = null
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    /**
     * Sets the place from the whole text, shows the first picture of [kind] ("story" or "poem")
     * [name] when it has pictures, and shows who the title is about.
     */
    fun setStory(title: String, words: String, kind: String = "", name: String = "") {
        scene = StageCast.sceneFor("$title $words")
        night = scene == StageCast.Scene.NIGHT
        cast = emptyList()
        actors.forEach { removeView(it) }
        actors.clear()
        paged = false
        clearTargets()
        setWeather(null)
        clap.visibility = View.GONE
        loadArt(kind, name)
        showArt(0)
        show(StageCast.namedCastFor(title).ifEmpty { StageCast.namedCastFor(words) })
        counter.visibility = View.GONE
        invalidate()
    }

    private fun loadArt(kind: String, name: String) {
        artView.setImageDrawable(null)
        art = if (name.isEmpty()) emptyList() else (0 until MOST_PICTURES).mapNotNull { i ->
            // A hand-made JPEG picture takes the place of the drawn WebP one.
            // A language without pictures of its own for a retold story shows the English ones.
            listOf(com.skd.dictionary.utils.ReadLanguage.root, "read/en").distinct().firstNotNullOfOrNull { root ->
                picture("$root/pictures/$kind/${name}_$i.jpg") ?: picture("$root/pictures/$kind/${name}_$i.webp")
            }
        }
        artShown = -1
        artView.visibility = if (art.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun picture(path: String): Bitmap? = try {
        context.assets.open(path).use { BitmapFactory.decodeStream(it) }
    } catch (e: Exception) {
        null
    }

    /**
     * Sets the painting across the full width of the room between [clearTop] and [clearBottom]
     * (kept for the page's words), never under the words and never with bars at its sides. It
     * keeps close to its own shape, up to [tallest] times as tall, cropping a little top and bottom
     * when the room is short; with [fill] it takes the whole room.
     */
    fun fitPicture(clearTop: Int, clearBottom: Int = 0, fill: Boolean = false, tallest: Float = 1.35f, cap: Int = 0): Int {
        if (width <= 0 || height <= 0) return 0
        val room = (height - clearTop - clearBottom).coerceAtLeast(1)
        val shape = (width * PICTURE_SHAPE).toInt()
        var h = if (fill) room else minOf(room, (shape * tallest).toInt())
        // The same size on every page of a story: no bigger than the story's [cap]
        if (!fill && cap > 0) h = minOf(h, cap)
        // Centred in the room the words leave, so the page looks the same from page to page
        val top = if (fill) clearTop else clearTop + (room - h) / 2
        val params = artView.layoutParams as LayoutParams
        if (params.topMargin == top && params.height == h && artView.scaleType == ImageView.ScaleType.CENTER_CROP) return h
        params.topMargin = top
        params.height = h
        params.gravity = Gravity.TOP
        artView.layoutParams = params
        artView.scaleType = ImageView.ScaleType.CENTER_CROP
        artView.clipToOutline = true
        // Targets already out are moved inside the painting's new place
        if (placers.isNotEmpty()) post { placers.toList().forEach { it() } }
        return h
    }

    /** The picture shown now, for a close look in a comic's small panel. */
    /** No floating stars or sparkles over the painting (the picture book card keeps it clean). */
    var quiet = false

    val shownPicture: Bitmap? get() = art.getOrNull(artShown.coerceAtLeast(0))

    /** Rounds the painting's corners to [radius] with no border, or a border of [ink] [width] wide. */
    fun pictureFrame(radius: Float, ink: Int = 0, width: Float = 0f) {
        artRadius = radius
        artView.invalidateOutline()
        artView.foreground = if (width <= 0f) null else android.graphics.drawable.GradientDrawable().apply {
            setStroke(width.toInt(), ink)
            cornerRadius = radius
        }
    }

    private var artRadius = 18 * context.resources.displayMetrics.density

    /** Gives the painting a thick ink border, like a comic panel. */
    fun comicBorder(ink: Int, width: Float) {
        artView.foreground = android.graphics.drawable.GradientDrawable().apply {
            setStroke(width.toInt(), ink)
            cornerRadius = 18 * context.resources.displayMetrics.density
        }
    }

    /** The colour the picture now shown is mostly made of, or null when it has none. */
    fun pictureColour(): Int? {
        val picture = art.getOrNull(artShown.coerceAtLeast(0)) ?: return null
        return Bitmap.createScaledBitmap(picture, 1, 1, true).getPixel(0, 0) or (0xFF shl 24)
    }

    /** The first picture of what is shown, or null when it has none. */
    val firstPicture: Bitmap? get() = art.firstOrNull()

    /** Shows picture [index], fading it in when it changes. */
    private fun showArt(index: Int) {
        val picture = art.getOrNull(index) ?: return
        if (index == artShown) return
        val first = artShown == -1
        artShown = index
        artView.setImageBitmap(picture)
        if (!first) {
            artView.alpha = 0.3f
            artView.animate().alpha(1f).setDuration(450).start()
        }
    }

    /** A tap on the picture: everyone jumps, and the picture twinkles. */
    fun cheer() {
        actors.forEachIndexed { i, actor -> actor.postDelayed({ hop(actor) }, i * 90L) }
        sparkle(5)
    }

    /**
     * Makes the stage a story book of [pages] pages: page i shows "<name>_p<i+1>.webp", or, while
     * a page has no picture of its own, the story's beginning, middle or end picture.
     */
    fun usePages(name: String, pages: Int) {
        val whole = art
        art = (0 until pages).mapNotNull { i ->
            try {
                val own = com.skd.dictionary.utils.ReadLanguage.path("pictures/story/${name}_p${i + 1}.webp")
                val path = if (com.skd.dictionary.utils.ReadLanguage.exists(context, own)) own else "read/en/pictures/story/${name}_p${i + 1}.webp"
                context.assets.open(path).use { BitmapFactory.decodeStream(it) }
            } catch (e: Exception) {
                whole.getOrNull(i * whole.size / pages.coerceAtLeast(1))
            }
        }
        paged = true
        counter.visibility = View.GONE
        artShown = -1
        artView.visibility = if (art.isEmpty()) View.GONE else View.VISIBLE
        showArt(0)
    }

    /** Turns to page [index], sliding the new picture in from the side it comes from. */
    fun showPage(index: Int, forward: Boolean) {
        clearTargets()
        val picture = art.getOrNull(index.coerceAtMost(art.size - 1)) ?: return
        artShown = index
        artView.setImageBitmap(picture)
        artView.translationX = (if (forward) 1 else -1) * width * 0.35f
        artView.alpha = 0f
        artView.animate().translationX(0f).alpha(1f).setDuration(420)
            .setInterpolator(DecelerateInterpolator()).start()
        sparkle(6)
    }

    /** Little stars and sparkles that float up over the picture and fade. */
    fun sparkle(howMany: Int = 10) {
        if (width == 0 || quiet) return
        repeat(howMany) { i ->
            val star = AppCompatTextView(context).apply {
                text = SPARKLES[Random.nextInt(SPARKLES.size)]
                setTextSize(TypedValue.COMPLEX_UNIT_SP, Random.nextInt(14, 26).toFloat())
                alpha = 0f
                scaleX = 0.3f
                scaleY = 0.3f
                isClickable = false
            }
            addView(star, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
            star.x = width * (0.05f + Random.nextFloat() * 0.85f)
            star.y = height * (0.15f + Random.nextFloat() * 0.7f)
            star.animate().alpha(1f).scaleX(1f).scaleY(1f).translationYBy(-30 * density)
                .rotation(Random.nextInt(-40, 40).toFloat())
                .setStartDelay(i * 70L).setDuration(600).setInterpolator(DecelerateInterpolator())
                .withEndAction {
                    star.animate().alpha(0f).translationYBy(-12 * density).setDuration(380)
                        .withEndAction { removeView(star) }.start()
                }.start()
        }
    }

    /**
     * Puts [pictures] over the picture, spread out, each one a tap: [onTap] gets its place in
     * [pictures] and its view.
     */
    fun showTargets(pictures: List<String>, onTap: (Int, View) -> Unit) {
        clearTargets()
        if (pictures.isEmpty()) return
        val columns = if (pictures.size > 4) 4 else pictures.size
        val rows = (pictures.size + columns - 1) / columns
        val cells = (0 until columns * rows).shuffled().take(pictures.size)
        pictures.forEachIndexed { i, picture ->
            val target = AppCompatTextView(context).apply {
                text = picture
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 40f)
                includeFontPadding = false
                gravity = Gravity.CENTER
                val pad = (6 * density).toInt()
                setPadding(pad, pad, pad, pad)
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(0x8CFFFFFF.toInt())
                }
                scaleX = 0f
                scaleY = 0f
                setOnClickListener { onTap(i, this) }
            }
            addView(target, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
            targets += target
            target.doOnLayout {
                val words = cover?.takeIf { it.isVisible }
                val place = {
                    // Inside the painting itself, wherever the words are
                    // Where the painting is set to be (its layout may not have caught up yet)
                    val placed = artView.layoutParams as LayoutParams
                    val art = artView.isVisible && placed.height > 0
                    // The words sit above the painting (a comic) or under it (a picture book)
                    val shown = words?.takeIf { it.isVisible && it.height > 0 }
                    val wordsTop = shown != null && (shown.top + shown.bottom) / 2 - top < height / 2
                    var areaTop = if (art) placed.topMargin else 0
                    var areaBottom = if (art) (placed.topMargin + placed.height).coerceAtMost(height) else height
                    // Keep the targets off the painting's own edge, so none sits half on the page
                    val edge = (4 * density).toInt()
                    areaTop += edge
                    areaBottom -= edge
                    if (shown != null && wordsTop) areaTop = maxOf(areaTop, (shown.bottom - top).coerceIn(0, height * 2 / 3))
                    if (shown != null && !wordsTop) areaBottom = minOf(areaBottom, (shown.top - top).coerceIn(height / 3, height))
                    if (areaBottom - areaTop < target.height) areaBottom = (areaTop + target.height).coerceAtMost(height)
                    val cell = cells[i]
                    val cellW = width / columns.toFloat()
                    val cellH = (areaBottom - areaTop) / rows.toFloat()
                    val spare = 0.25f
                    target.x = ((cell % columns) * cellW + (cellW - target.width) * (0.5f + (Random.nextFloat() - 0.5f) * spare))
                        .coerceIn(0f, (width - target.width).toFloat().coerceAtLeast(0f))
                    target.y = (areaTop + (cell / columns) * cellH + (cellH - target.height) * (0.5f + (Random.nextFloat() - 0.5f) * spare))
                        .coerceIn(areaTop.toFloat(), (areaBottom - target.height).toFloat().coerceAtLeast(areaTop.toFloat()))
                }
                placers += place
                if (words == null) place() else words.doOnLayout { place() }
            }
            target.animate().scaleX(1f).scaleY(1f).setStartDelay(100L + i * 80L).setDuration(360)
                .setInterpolator(OvershootInterpolator(2.4f)).start()
        }
    }

    /** A tapped target: it jumps, and with [gone] it shrinks away. */
    fun popTarget(target: View, gone: Boolean) {
        if (gone) {
            target.isClickable = false
            target.animate().scaleX(1.4f).scaleY(1.4f).alpha(0f).setDuration(320).start()
        } else {
            wiggle(target)
        }
    }

    /** Shows a clap button on the picture for a poem; [onClap] runs on each tap. */
    fun showClap(show: Boolean, onClap: () -> Unit = {}) {
        clap.visibility = if (show) View.VISIBLE else View.GONE
        clap.setOnClickListener {
            onClap()
            clap.animate().scaleX(0.8f).scaleY(0.8f).setDuration(80).withEndAction {
                clap.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
            }.start()
            cheer()
        }
        clap.bringToFront()
    }

    /** Lets [drop] (an emoji) fall softly over the picture, or nothing with null. */
    fun setWeather(drop: String?) {
        weather = drop
        removeCallbacks(weatherMaker)
        if (drop != null) post(weatherMaker)
    }

    private fun fall(drop: String) {
        if (width == 0) return
        val rain = drop == "💧"
        val piece = AppCompatTextView(context).apply {
            text = drop
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (rain) 11f else Random.nextInt(13, 20).toFloat())
            alpha = 0f
            isClickable = false
        }
        addView(piece, 1, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        piece.x = width * Random.nextFloat()
        piece.y = -24 * density
        val drift = if (rain) -height * 0.12f else Random.nextInt(-40, 40) * density
        piece.animate().alpha(if (rain) 0.7f else 0.85f).translationY(height + 24 * density).translationXBy(drift)
            .rotation(if (rain) 0f else Random.nextInt(-180, 180).toFloat())
            .setDuration(if (rain) 1100L else 4200L + Random.nextLong(1500))
            .setInterpolator(android.view.animation.LinearInterpolator())
            .withEndAction { removeView(piece) }.start()
    }

    fun clearTargets() {
        targets.forEach { removeView(it) }
        targets.clear()
        placers.clear()
    }

    /** Shows the characters of the part being read, part [index] of [count]. */
    fun showPart(words: String, index: Int, count: Int) {
        val wantNight = scene == StageCast.Scene.NIGHT || StageCast.isNight(words)
        if (wantNight != night) {
            night = wantNight
            invalidate()
        }
        // The story's beginning, middle and end pictures follow the reading
        if (!paged && art.size > 1 && count > 0) showArt((index * art.size / count).coerceIn(0, art.size - 1))
        val next = StageCast.namedCastFor(words)
        if (next.isNotEmpty() && next.map { it.first } != cast) show(next) else actors.firstOrNull()?.let { hop(it) }
        counter.text = "${index + 1} / $count"
        counter.visibility = if (paged) View.GONE else View.VISIBLE
    }

    /** While playing, the characters bob along, and with [withNotes] notes float up. */
    fun setPlaying(playing: Boolean, withNotes: Boolean) {
        this.playing = playing
        notes = withNotes
        bobs.forEach { if (playing) it.resume() else it.pause() }
        removeCallbacks(noteMaker)
        if (playing && withNotes) post(noteMaker)
    }

    private fun show(who: List<Pair<String, String>>) {
        // Nothing is pasted over a painting: the picture itself shows who is there
        val named = if (art.isNotEmpty()) emptyList() else who
        val pictures = named.map { it.first }
        names = named.toMap()
        cast = pictures
        val leaving = actors.toList()
        actors.clear()
        bobs.forEach { it.cancel() }
        bobs.clear()
        leaving.forEach { old ->
            old.animate().scaleX(0f).scaleY(0f).alpha(0f).setDuration(180)
                .setInterpolator(AccelerateInterpolator()).withEndAction { removeView(old) }.start()
        }
        // Smaller over a picture, so the picture still shows
        val size = when {
            art.isNotEmpty() -> if (pictures.size >= 3) 38f else 44f
            pictures.size >= 3 -> 50f
            else -> 60f
        }
        pictures.forEachIndexed { i, picture ->
            val actor = AppCompatTextView(context).apply {
                text = picture
                setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
                includeFontPadding = false
                scaleX = 0f
                scaleY = 0f
                setOnClickListener {
                    wiggle(this)
                    names[picture]?.let { name -> onSay?.invoke(name) }
                }
            }
            val step = width.takeIf { it > 0 }?.let { it / (pictures.size + 1) } ?: 0
            addView(actor, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM or Gravity.START
                bottomMargin = (22 * density).toInt()
            })
            actor.post {
                val slot = (width / (pictures.size + 1)).takeIf { it > 0 } ?: step
                actor.x = slot * (i + 1) - actor.width / 2f
            }
            actor.animate().scaleX(1f).scaleY(1f).setStartDelay(120L + i * 90L).setDuration(380)
                .setInterpolator(OvershootInterpolator(2.2f)).start()
            actors += actor
            bobs += ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1300L + i * 170L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                addUpdateListener { actor.translationY = -6 * density * (it.animatedValue as Float) }
                start()
                if (!playing) pause()
            }
        }
    }

    private fun hop(actor: View) {
        actor.animate().scaleX(1.12f).scaleY(1.12f).setDuration(140).withEndAction {
            actor.animate().scaleX(1f).scaleY(1f).setDuration(180).start()
        }.start()
    }

    private fun wiggle(actor: View) {
        ObjectAnimator.ofFloat(actor, View.ROTATION, 0f, -14f, 12f, -8f, 5f, 0f).setDuration(520).start()
        hop(actor)
    }

    private fun floatNote() {
        val note = AppCompatTextView(context).apply {
            text = if (Random.nextBoolean()) "♪" else "♫"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setTextColor(if (night) 0xFFFFE49A.toInt() else 0xFF0048D0.toInt())
        }
        addView(note, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            bottomMargin = (40 * density).toInt()
        })
        note.x = width * (0.1f + Random.nextFloat() * 0.8f)
        note.alpha = 0f
        note.animate().alpha(1f).translationYBy(-70 * density).rotation(Random.nextInt(-20, 20).toFloat())
            .setDuration(1600).setInterpolator(DecelerateInterpolator()).withEndAction {
                note.animate().alpha(0f).setDuration(300).withEndAction { removeView(note) }.start()
            }.start()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        clip.reset()
        clip.addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), corner, corner, Path.Direction.CW)
        actors.forEachIndexed { i, actor -> actor.x = w / (actors.size + 1f) * (i + 1) - actor.width / 2f }
    }

    override fun dispatchDraw(canvas: Canvas) {
        canvas.save()
        canvas.clipPath(clip)
        super.dispatchDraw(canvas)
        canvas.restore()
    }

    override fun onDraw(canvas: Canvas) {
        if (art.isNotEmpty()) return
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.save()
        canvas.clipPath(clip)
        // sky
        val (top, bottom) = if (night) 0xFF1E2A5A.toInt() to 0xFF3B4A8A.toInt() else 0xFFBFE4FF.toInt() to 0xFFEAF6FF.toInt()
        paint.shader = LinearGradient(0f, 0f, 0f, h, top, bottom, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
        // sun or moon, and stars at night
        if (night) {
            paint.color = 0xFFFFF3C4.toInt()
            canvas.drawCircle(w * 0.84f, h * 0.22f, 16 * density, paint)
            paint.color = 0xFF2C3A72.toInt()
            canvas.drawCircle(w * 0.84f + 7 * density, h * 0.22f - 4 * density, 14 * density, paint)
            paint.color = 0xFFFFFFFF.toInt()
            val rng = Random(7)
            repeat(14) { canvas.drawCircle(rng.nextFloat() * w, rng.nextFloat() * h * 0.5f, 1.6f * density, paint) }
        } else {
            paint.color = 0xFFFFC203.toInt()
            canvas.drawCircle(w * 0.84f, h * 0.22f, 18 * density, paint)
            paint.color = 0xFFFFFFFF.toInt()
            cloud(canvas, w * 0.2f, h * 0.2f)
            cloud(canvas, w * 0.55f, h * 0.12f)
        }
        // the ground
        val grass = if (night) 0xFF2F6B4A.toInt() else 0xFF9BD67A.toInt()
        val grassDark = if (night) 0xFF245539.toInt() else 0xFF7CC35A.toInt()
        hill(canvas, h * 0.72f, grassDark, 0.3f)
        hill(canvas, h * 0.8f, grass, 0.7f)
        when (scene) {
            StageCast.Scene.WATER -> {
                paint.color = if (night) 0xFF2B5C9E.toInt() else 0xFF4FB0E5.toInt()
                canvas.drawRect(0f, h * 0.86f, w, h, paint)
            }
            StageCast.Scene.FOREST -> {
                tree(canvas, w * 0.08f, h * 0.8f, grassDark)
                tree(canvas, w * 0.93f, h * 0.78f, grassDark)
                tree(canvas, w * 0.68f, h * 0.74f, grassDark)
            }
            else -> {
                paint.color = if (night) 0xFF6A5ACD.toInt() else 0xFFFF8FB1.toInt()
                val rng = Random(3)
                repeat(7) { canvas.drawCircle(rng.nextFloat() * w, h * (0.86f + rng.nextFloat() * 0.1f), 3 * density, paint) }
            }
        }
        canvas.restore()
    }

    private fun hill(canvas: Canvas, at: Float, color: Int, shift: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        path.reset()
        path.moveTo(0f, at)
        path.cubicTo(w * (0.2f + shift * 0.2f), at - 22 * density, w * (0.5f + shift * 0.1f), at + 14 * density, w, at - 10 * density)
        path.lineTo(w, h)
        path.lineTo(0f, h)
        path.close()
        paint.color = color
        canvas.drawPath(path, paint)
    }

    private fun cloud(canvas: Canvas, x: Float, y: Float) {
        val r = 9 * density
        canvas.drawCircle(x, y, r, paint)
        canvas.drawCircle(x + r, y - r * 0.5f, r * 1.2f, paint)
        canvas.drawCircle(x + r * 2.2f, y, r, paint)
        canvas.drawRect(x, y - r * 0.2f, x + r * 2.2f, y + r, paint)
    }

    private fun tree(canvas: Canvas, x: Float, y: Float, color: Int) {
        paint.color = 0xFF9B6B3D.toInt()
        canvas.drawRect(x - 3 * density, y - 18 * density, x + 3 * density, y, paint)
        paint.color = color
        canvas.drawCircle(x, y - 26 * density, 15 * density, paint)
    }

    private companion object {
        val SPARKLES = listOf("✨", "⭐", "🌟", "💫")
        const val MOST_PICTURES = 3
        /** Height over width of the story paintings (768 by 448). */
        const val PICTURE_SHAPE = 448f / 768f
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (weather != null) post(weatherMaker)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(noteMaker)
        removeCallbacks(weatherMaker)
        bobs.forEach { it.cancel() }
        super.onDetachedFromWindow()
    }
}
