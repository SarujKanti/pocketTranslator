package com.skd.dictionary.view

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.util.LruCache
import android.view.View
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import com.skd.dictionary.R
import com.skd.dictionary.fragment.HomePlace
import java.util.concurrent.Executors

/**
 * The picture on a Home card: a little scene for the subject, made of the app's own drawings and a
 * few toys, on the subject's colours. Stories and rhymes show the cover of one of the class's own.
 * Letters, numbers and pictures follow the class.
 */
class HomeCardArt @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private var place = HomePlace.ENGLISH
    private var classIndex = 0
    private var from = 0
    private var to = 0
    private var cover: Bitmap? = null
    private var dim = 0

    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private val box = RectF()
    private val crop = Rect()

    fun show(place: HomePlace, classIndex: Int, from: Int, to: Int, cover: Bitmap?, dim: Int) {
        this.place = place
        this.classIndex = classIndex
        this.from = from
        this.to = to
        this.cover = cover
        this.dim = dim
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        val w = width / dp
        val h = height / dp
        canvas.save()
        // Everything below is measured in dp
        canvas.scale(dp, dp)
        val picture = cover
        if (picture != null) cover(canvas, picture, w, h) else {
            backdrop(canvas, w, h)
            // The scenes are laid out for a card 180dp wide; narrower and wider cards scale them
            val scale = (w / 180f).coerceIn(0.8f, 1.2f)
            canvas.save()
            canvas.scale(scale, scale, w / 2, h / 2)
            scene(canvas, w / 2)
            canvas.restore()
        }
        canvas.restore()
    }

    /** The colours, sun rays behind the middle and a soft light under the scene. */
    private fun backdrop(canvas: Canvas, w: Float, h: Float) {
        paint.shader = LinearGradient(0f, 0f, 0f, h, from, to, Shader.TileMode.CLAMP)
        paint.style = Paint.Style.FILL
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
        val x = w / 2
        val y = h * 0.55f
        fill(white(0x17))
        box.set(x - w, y - w, x + w, y + w)
        for (ray in 0 until 12) canvas.drawArc(box, ray * 30f, 14f, true, paint)
        fill(white(0x2E))
        canvas.drawCircle(x, y, 46f, paint)
        fill(white(0x1C))
        canvas.drawCircle(x, y, 60f, paint)
    }

    private fun scene(canvas: Canvas, x: Float) {
        fun byClass(nursery: List<String>, lkg: List<String>, ukg: List<String>) = listOf(nursery, lkg, ukg)[classIndex]
        when (place) {
            HomePlace.ENGLISH -> {
                val letters = byClass(listOf("A", "B", "C"), listOf("a", "b", "c"), listOf("Aa", "Bb", "Cc"))
                block(canvas, x - 25, 80f, 40f, -5f, PINK, letters[1])
                block(canvas, x + 25, 80f, 40f, 6f, SKY, letters[2])
                block(canvas, x - 1, 39f, 42f, -3f, YELLOW, letters[0])
            }
            HomePlace.WORDS -> {
                val (drawing, word) = WORDS[classIndex]
                drawing(canvas, drawing, x, 43f, 74f)
                val start = x - (word.length * 23 - 3) / 2f
                word.forEachIndexed { i, letter ->
                    tile(canvas, start + i * 23 + 10, 91f, 20f, 23f, if (i % 2 == 0) -4f else 4f, letter.toString(), to)
                }
            }
            HomePlace.CHARTS -> {
                val things = CHARTS[classIndex]
                drawing(canvas, things.second, x, 52f, 88f)
                drawing(canvas, things.first, x - 56, 76f, 50f)
                drawing(canvas, things.third, x + 54, 78f, 60f)
            }
            HomePlace.NUMBERS -> {
                drawing(canvas, R.drawable.ic_card_maths, x, 58f, 82f)
                val marks = byClass(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "+", "8"))
                coin(canvas, x - 62, 34f, 17f, YELLOW, marks[0])
                coin(canvas, x + 62, 42f, 15f, PINK, marks[1])
                coin(canvas, x - 54, 85f, 13f, SKY, marks[2])
            }
            HomePlace.PLAY -> {
                val letters = byClass(listOf("A", "B", "C"), listOf("c", "a", "t"), listOf("s", "u", "n"))
                balloon(canvas, x - 45, 52f, 21f, PINK, letters[0])
                balloon(canvas, x + 45, 56f, 21f, LEAF, letters[2])
                balloon(canvas, x, 40f, 25f, SKY, letters[1])
            }
            HomePlace.QUIZ -> {
                drawing(canvas, BIRDS[classIndex], x, 55f, 90f)
                coin(canvas, x - 58, 34f, 18f, WHITE, "?", to)
                coin(canvas, x + 58, 29f, 14f, YELLOW, "?")
                coin(canvas, x + 56, 80f, 11f, PINK, "?")
            }
            HomePlace.COLOURING -> palette(canvas, x)
            HomePlace.LANGUAGES -> {
                tile(canvas, x - 50, 66f, 44f, 50f, -10f, "అ", to)
                tile(canvas, x + 50, 70f, 44f, 50f, 10f, "அ", to)
                tile(canvas, x, 49f, 52f, 60f, 3f, "क", to)
            }
            // These show a cover, or their colours alone while there is none
            HomePlace.STORIES, HomePlace.RHYMES -> Unit
        }
    }

    /** A story's or rhyme's own picture, filling the space, with a small badge saying which. */
    private fun cover(canvas: Canvas, picture: Bitmap, w: Float, h: Float) {
        val scale = maxOf(w / picture.width, h / picture.height)
        val across = (w / scale).toInt()
        val down = (h / scale).toInt()
        crop.set((picture.width - across) / 2, (picture.height - down) / 2, (picture.width + across) / 2, (picture.height + down) / 2)
        box.set(0f, 0f, w, h)
        fill(-1)
        paint.colorFilter = dimming()
        canvas.drawBitmap(picture, crop, box, paint)
        paint.colorFilter = null
        coin(canvas, w - 22, 22f, 14f, WHITE, if (place == HomePlace.RHYMES) "♪" else "★", to)
    }

    private fun dimming() = if (dim == 0) null else PorterDuffColorFilter(dim, PorterDuff.Mode.SRC_ATOP)

    private fun white(alpha: Int) = (alpha shl 24) or 0xFFFFFF

    private fun fill(color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
    }

    /** One of the app's drawings, [size] across. It appears once it has been painted. */
    private fun drawing(canvas: Canvas, @DrawableRes drawing: Int, x: Float, y: Float, size: Float) {
        val picture = painted(drawing) ?: return
        // A soft shadow for it to stand on
        fill(0x2E000000)
        box.set(x - size * 0.32f, y + size * 0.36f, x + size * 0.32f, y + size * 0.48f)
        canvas.drawOval(box, paint)
        box.set(x - size / 2, y - size / 2, x + size / 2, y + size / 2)
        fill(-1)
        paint.colorFilter = dimming()
        canvas.drawBitmap(picture, null, box, paint)
        paint.colorFilter = null
    }

    /** A toy block seen a little from above and from the right. */
    private fun block(canvas: Canvas, x: Float, y: Float, size: Float, turn: Float, color: Int, letter: String) {
        val half = size / 2
        val depth = size * 0.2f
        canvas.save()
        canvas.rotate(turn, x, y)
        face(canvas, shade(color, 1.25f), x - half, y - half, x - half + depth, y - half - depth, x + half + depth, y - half - depth, x + half, y - half)
        face(canvas, shade(color, 0.7f), x + half, y - half, x + half + depth, y - half - depth, x + half + depth, y + half - depth, x + half, y + half)
        fill(color)
        box.set(x - half, y - half, x + half, y + half)
        canvas.drawRoundRect(box, 5f, 5f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = white(0xB0)
        box.inset(4f, 4f)
        canvas.drawRoundRect(box, 3f, 3f, paint)
        word(canvas, letter, x, y, size * if (letter.length > 1) 0.46f else 0.62f, -1)
        canvas.restore()
    }

    private fun face(canvas: Canvas, color: Int, vararg points: Float) {
        path.reset()
        path.moveTo(points[0], points[1])
        for (i in 2 until points.size step 2) path.lineTo(points[i], points[i + 1])
        path.close()
        fill(color)
        canvas.drawPath(path, paint)
    }

    /** A letter tile with a thick foot. */
    private fun tile(canvas: Canvas, x: Float, y: Float, width: Float, height: Float, turn: Float, letter: String, ink: Int) {
        canvas.save()
        canvas.rotate(turn, x, y)
        box.set(x - width / 2, y - height / 2 + 3, x + width / 2, y + height / 2 + 3)
        fill(0x40000000)
        canvas.drawRoundRect(box, width * 0.22f, width * 0.22f, paint)
        box.offset(0f, -3f)
        fill(-1)
        canvas.drawRoundRect(box, width * 0.22f, width * 0.22f, paint)
        word(canvas, letter, x, y, width * 0.64f, ink)
        canvas.restore()
    }

    /** A round token with a number or mark on it. */
    private fun coin(canvas: Canvas, x: Float, y: Float, r: Float, color: Int, mark: String, ink: Int = -1) {
        fill(0x33000000)
        canvas.drawCircle(x, y + 2.5f, r, paint)
        fill(color)
        canvas.drawCircle(x, y, r, paint)
        word(canvas, mark, x, y, r * 1.35f, ink)
    }

    private fun word(canvas: Canvas, text: String, x: Float, y: Float, size: Float, color: Int) {
        fill(color)
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = size
        canvas.drawText(text, x, y - (paint.ascent() + paint.descent()) / 2, paint)
        paint.typeface = null
    }

    private fun balloon(canvas: Canvas, x: Float, y: Float, r: Float, color: Int, letter: String) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = white(0xD0)
        path.reset()
        path.moveTo(x, y + r * 1.2f)
        path.quadTo(x + 8, y + r * 1.8f, x - 2, y + r * 2.6f)
        canvas.drawPath(path, paint)
        face(canvas, shade(color, 0.8f), x, y + r * 1.1f, x - 5, y + r * 1.2f + 6, x + 5, y + r * 1.2f + 6)
        fill(color)
        box.set(x - r, y - r * 1.2f, x + r, y + r * 1.2f)
        canvas.drawOval(box, paint)
        // The shine
        fill(white(0x99))
        canvas.drawCircle(x - r * 0.45f, y - r * 0.6f, r * 0.2f, paint)
        word(canvas, letter, x, y, r * 1.1f, -1)
    }

    /** A painter's palette with two crayons beside it. */
    private fun palette(canvas: Canvas, x: Float) {
        fill(0x33000000)
        box.set(x - 72, 29f, x + 30, 104f)
        canvas.drawOval(box, paint)
        fill(0xFFFFE2B0.toInt())
        box.offset(0f, -4f)
        canvas.drawOval(box, paint)
        fill(to)
        canvas.drawCircle(x + 6, 78f, 9f, paint)
        blob(canvas, x - 50, 52f, 10f, 0xFFF0445A.toInt())
        blob(canvas, x - 24, 40f, 10f, YELLOW)
        blob(canvas, x + 4, 48f, 9f, LEAF)
        blob(canvas, x - 48, 80f, 10f, SKY)
        blob(canvas, x - 20, 87f, 9f, 0xFF8E5BE8.toInt())
        crayon(canvas, x + 45, 62f, 18f, PINK)
        crayon(canvas, x + 63, 66f, 30f, LEAF)
    }

    private fun blob(canvas: Canvas, x: Float, y: Float, r: Float, color: Int) {
        fill(color)
        canvas.drawCircle(x, y, r, paint)
        fill(white(0x80))
        canvas.drawCircle(x - r * 0.3f, y - r * 0.35f, r * 0.25f, paint)
    }

    private fun crayon(canvas: Canvas, x: Float, y: Float, turn: Float, color: Int) {
        canvas.save()
        canvas.rotate(turn, x, y)
        face(canvas, color, x - 7, y - 26, x, y - 42, x + 7, y - 26)
        fill(color)
        box.set(x - 8, y - 28, x + 8, y + 32)
        canvas.drawRoundRect(box, 4f, 4f, paint)
        fill(white(0xCC))
        canvas.drawRect(x - 8, y - 14, x + 8, y - 8, paint)
        canvas.drawRect(x - 8, y + 16, x + 8, y + 22, paint)
        canvas.restore()
    }

    private fun shade(color: Int, by: Float): Int {
        fun part(shift: Int) = (((color shr shift) and 0xFF) * by).toInt().coerceAtMost(0xFF) shl shift
        return (0xFF shl 24) or part(16) or part(8) or part(0)
    }

    /**
     * The app's drawings are detailed, so they are painted into pictures away from the screen's
     * own thread and kept; the cards that asked are drawn again when theirs is ready.
     */
    private fun painted(@DrawableRes drawing: Int): Bitmap? {
        pictures.get(drawing)?.let { return it }
        paint(context.applicationContext, drawing) += this
        return null
    }

    companion object {
        /** Paints the drawings of every class ahead of time. */
        fun prepare(context: Context) {
            val all = WORDS.map { it.first } + CHARTS.flatMap { it.toList() } + BIRDS + R.drawable.ic_card_maths
            all.filter { pictures.get(it) == null }.forEach { paint(context.applicationContext, it) }
        }

        /** Starts painting [drawing], unless it already is; gives the cards to draw again when done. */
        private fun paint(context: Context, @DrawableRes drawing: Int): MutableSet<HomeCardArt> {
            waiting[drawing]?.let { return it }
            val cards = mutableSetOf<HomeCardArt>()
            waiting[drawing] = cards
            val side = (SHARPEST * context.resources.displayMetrics.density).toInt()
            painter.execute {
                val vector = ContextCompat.getDrawable(context, drawing) ?: return@execute
                val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
                vector.setBounds(0, 0, side, side)
                vector.draw(Canvas(bitmap))
                screen.post {
                    pictures.put(drawing, bitmap)
                    waiting.remove(drawing)?.forEach { it.invalidate() }
                }
            }
            return cards
        }

        private val WORDS = listOf(
            R.drawable.word_apple to "APPLE", R.drawable.word_cat to "CAT", R.drawable.word_drum to "DRUM"
        )
        private val CHARTS = listOf(
            Triple(R.drawable.chart_fruits_apple, R.drawable.chart_animals_lion, R.drawable.chart_vehicles_car),
            Triple(R.drawable.chart_fruits_mango, R.drawable.chart_animals_tiger, R.drawable.chart_vehicles_bus),
            Triple(R.drawable.chart_fruits_banana, R.drawable.chart_animals_elephant, R.drawable.chart_vehicles_train)
        )
        private val BIRDS = listOf(R.drawable.chart_birds_owl, R.drawable.chart_birds_parrot, R.drawable.chart_birds_peacock)

        private const val PINK = 0xFFFF5C93.toInt()
        private const val SKY = 0xFF34B4F0.toInt()
        private const val YELLOW = 0xFFFFC21F.toInt()
        private const val LEAF = 0xFF4CC95B.toInt()
        private const val WHITE = -1

        /** The largest a drawing is shown on a card, in dp. */
        private const val SHARPEST = 100

        private val pictures = LruCache<Int, Bitmap>(24)
        /** The cards waiting for a drawing being painted; only used on the screen's thread. */
        private val waiting = HashMap<Int, MutableSet<HomeCardArt>>()
        private val painter = Executors.newSingleThreadExecutor()
        private val screen = Handler(Looper.getMainLooper())
    }
}
