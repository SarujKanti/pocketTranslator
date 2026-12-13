package com.skd.dictionary.view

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
    private val artView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        visibility = View.GONE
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
    private val counter = TextView(context).apply {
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
        loadArt(kind, name)
        showArt(0)
        show(StageCast.namedCastFor(title).ifEmpty { StageCast.namedCastFor(words) })
        counter.visibility = View.GONE
        invalidate()
    }

    private fun loadArt(kind: String, name: String) {
        artView.setImageDrawable(null)
        art = if (name.isEmpty()) emptyList() else (0 until MOST_PICTURES).mapNotNull { i ->
            try {
                context.assets.open("read/en/pictures/$kind/${name}_$i.webp").use { BitmapFactory.decodeStream(it) }
            } catch (e: Exception) {
                null
            }
        }
        artShown = -1
        artView.visibility = if (art.isEmpty()) View.GONE else View.VISIBLE
    }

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

    /** A tap on the picture: everyone jumps. */
    private fun cheer() {
        actors.forEachIndexed { i, actor -> actor.postDelayed({ hop(actor) }, i * 90L) }
    }

    /** Shows the characters of the part being read, part [index] of [count]. */
    fun showPart(words: String, index: Int, count: Int) {
        val wantNight = scene == StageCast.Scene.NIGHT || StageCast.isNight(words)
        if (wantNight != night) {
            night = wantNight
            invalidate()
        }
        // The story's beginning, middle and end pictures follow the reading
        if (art.size > 1 && count > 0) showArt((index * art.size / count).coerceIn(0, art.size - 1))
        val next = StageCast.namedCastFor(words)
        if (next.isNotEmpty() && next.map { it.first } != cast) show(next) else actors.firstOrNull()?.let { hop(it) }
        counter.text = "${index + 1} / $count"
        counter.visibility = View.VISIBLE
    }

    /** While playing, the characters bob along, and with [withNotes] notes float up. */
    fun setPlaying(playing: Boolean, withNotes: Boolean) {
        this.playing = playing
        notes = withNotes
        bobs.forEach { if (playing) it.resume() else it.pause() }
        removeCallbacks(noteMaker)
        if (playing && withNotes) post(noteMaker)
    }

    private fun show(named: List<Pair<String, String>>) {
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
            val actor = TextView(context).apply {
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
        val note = TextView(context).apply {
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
        const val MOST_PICTURES = 3
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(noteMaker)
        bobs.forEach { it.cancel() }
        super.onDetachedFromWindow()
    }
}
