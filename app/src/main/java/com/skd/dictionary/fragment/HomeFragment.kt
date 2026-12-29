package com.skd.dictionary.fragment

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.annotation.StringRes
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.skd.dictionary.R
import com.skd.dictionary.utils.AgeGroup
import com.skd.dictionary.utils.Drawings
import com.skd.dictionary.utils.AppSettings
import com.skd.dictionary.utils.Coins
import com.skd.dictionary.utils.Curriculum
import com.skd.dictionary.utils.NumberGames
import com.skd.dictionary.utils.Profile
import com.skd.dictionary.utils.ReadGames
import com.skd.dictionary.utils.ReadLanguage
import com.skd.dictionary.utils.ReadingCatalogue
import com.skd.dictionary.utils.Stars
import com.skd.dictionary.view.HomeCardArt
import java.util.Calendar

/** The places a card on the Home screen leads to. */
enum class HomePlace(@StringRes val title: Int) {
    ENGLISH(R.string.home_english), WORDS(R.string.home_words), RHYMES(R.string.home_rhymes), STORIES(R.string.home_stories),
    NUMBERS(R.string.home_maths), PLAY(R.string.home_play), QUIZ(R.string.home_quiz), COLOURING(R.string.home_colouring),
    LANGUAGES(R.string.home_languages), SCHOOL(R.string.home_school)
}

/** What a Home card asks the activity to do. */
interface HomeHost {
    /** Opens [place]; [item] is a story or rhyme title, or a number game, to go straight into. */
    fun openFromHome(place: HomePlace, item: String? = null)

    /** The class picked on the Home screen, for the other tabs to follow. */
    fun showClass(index: Int)
}

/**
 * The first screen: a friendly hello, the child's class, a few things picked for today, and one
 * big card for each subject. It only leads to the other screens; the lessons live there.
 */
class HomeFragment : Fragment(R.layout.fragment_home) {

    private data class Subject(val place: HomePlace, val from: Int, val to: Int)

    /** What a subject's card holds for one class: the words under its name and the picture in its circle. */
    private data class Inside(val about: String, val icon: String, val picture: Bitmap? = null, val drawing: Int = 0)

    private val subjects = listOf(
        Subject(HomePlace.ENGLISH, R.color.home_english_from, R.color.home_english_to),
        Subject(HomePlace.WORDS, R.color.home_words_from, R.color.home_words_to),
        Subject(HomePlace.RHYMES, R.color.home_rhymes_from, R.color.home_rhymes_to),
        Subject(HomePlace.STORIES, R.color.home_stories_from, R.color.home_stories_to),
        Subject(HomePlace.NUMBERS, R.color.home_maths_from, R.color.home_maths_to),
        Subject(HomePlace.PLAY, R.color.home_play_from, R.color.home_play_to),
        Subject(HomePlace.QUIZ, R.color.home_quiz_from, R.color.home_quiz_to),
        Subject(HomePlace.COLOURING, R.color.home_colouring_from, R.color.home_colouring_to),
        Subject(HomePlace.LANGUAGES, R.color.home_languages_from, R.color.home_languages_to),
    )

    private val levels = listOf("nursery", "lkg", "ukg")

    private val host get() = activity as? HomeHost

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setUpClasses(view.findViewById(R.id.homeClasses))
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    /** Brings the name, class, stars and today's picks up to date; called as Home is shown. */
    fun refresh() {
        val view = view ?: return
        val context = requireContext()
        val settings = AppSettings(context)
        val name = Profile.name(context)?.substringBefore(' ')
        view.findViewById<TextView>(R.id.tvHomeHello).text =
            if (name.isNullOrBlank()) getString(R.string.home_hello) else getString(R.string.home_hello_name, name)

        val classes = view.findViewById<LinearLayout>(R.id.homeClasses)
        for (i in 0 until classes.childCount) (classes.getChildAt(i) as RadioButton).isChecked = i == settings.classIndex

        val stars = Stars.total(context)
        view.findViewById<TextView>(R.id.tvHomeStars).text = resources.getQuantityString(R.plurals.home_stars, stars, stars)
        view.findViewById<ProgressBar>(R.id.homeStarBar).progress = stars % Stars.PER_BADGE
        val left = Stars.PER_BADGE - stars % Stars.PER_BADGE
        view.findViewById<TextView>(R.id.tvHomeBadge).text = resources.getQuantityString(
            R.plurals.home_badge, left, left, stars / Stars.PER_BADGE
        )
        val level = levels[settings.classIndex]
        // Stories and rhymes stay in English, whatever language was last traced
        val code = ReadLanguage.ENGLISH
        val group = ReadingCatalogue.groupsFor(context, code)
            .let { all -> all.firstOrNull { ReadGames.level(it) == level } ?: all.first() }
        val className = ReadingCatalogue.groups.first { ReadGames.level(it) == level }.name
        view.findViewById<TextView>(R.id.tvHomeLearn).text = getString(R.string.home_learn, className)
        showPicks(view.findViewById(R.id.homePicks), level, group, code)
        showSchool(view.findViewById(R.id.homeSchool), settings, className)
        showSubjects(view.findViewById(R.id.homeSubjects), settings.classIndex, className, group, code)
    }

    private fun setUpClasses(row: LinearLayout) {
        val gap = dp(6)
        levels.forEachIndexed { index, level ->
            val age = ReadingCatalogue.groups.first { ReadGames.level(it) == level }
            val chip = layoutInflater.inflate(R.layout.item_age_group, row, false) as RadioButton
            chip.id = View.generateViewId()
            chip.isSaveEnabled = false
            val label = "${age.name}\n${getString(R.string.read_ages, age.ages)}"
            chip.text = SpannableString(label).apply {
                setSpan(RelativeSizeSpan(0.75f), age.name.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            chip.setOnClickListener {
                AppSettings(requireContext()).classIndex = index
                host?.showClass(index)
                refresh()
            }
            row.addView(chip, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (index > 0) marginStart = gap
            })
        }
    }

    /** One card for each subject, filled with what the child's class has in it. */
    private fun showSubjects(box: LinearLayout, classIndex: Int, className: String, group: AgeGroup, code: String) {
        val columns = resources.getInteger(R.integer.home_columns)
        box.removeAllViews()
        subjects.chunked(columns).forEach { line ->
            val row = LinearLayout(requireContext())
            box.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            for (column in 0 until columns) {
                val subject = line.getOrNull(column)
                val card = if (subject == null) View(requireContext()) else
                    subjectCard(subject, inside(subject.place, classIndex, className, group, code), row)
                row.addView(card, LinearLayout.LayoutParams(0, if (subject == null) 1 else dp(156), 1f).apply {
                    setMargins(dp(6), dp(6), dp(6), dp(6))
                })
            }
        }
    }

    private fun inside(place: HomePlace, classIndex: Int, className: String, group: AgeGroup, code: String): Inside {
        val context = requireContext()
        val level = levels[classIndex]
        fun byClass(nursery: String, lkg: String, ukg: String) = listOf(nursery, lkg, ukg)[classIndex]
        fun text(nursery: Int, lkg: Int, ukg: Int) = getString(listOf(nursery, lkg, ukg)[classIndex])
        return when (place) {
            HomePlace.ENGLISH -> Inside(
                text(R.string.home_english_nursery, R.string.home_english_lkg, R.string.home_english_ukg),
                byClass("A", "a", "Aa")
            )
            HomePlace.WORDS -> Inside(getString(R.string.home_words_about), "", drawing = R.drawable.ic_card_words)
            HomePlace.NUMBERS -> Inside(
                getString(
                    R.string.home_count_activities,
                    text(R.string.home_maths_nursery, R.string.home_maths_lkg, R.string.home_maths_ukg),
                    NumberGames.TILES.getValue(level).size
                ),
                "",
                drawing = R.drawable.ic_card_maths
            )
            HomePlace.STORIES -> written(context, code, "story", group.stories).let { titles ->
                Inside(
                    resources.getQuantityString(R.plurals.home_stories_count, titles.size, titles.size), "📚",
                    titles.firstOrNull()?.let { cover(code, "story/${ReadingCatalogue.slug(it)}_p1.webp") }
                )
            }
            HomePlace.RHYMES -> written(context, code, "poem", group.poems).let { titles ->
                Inside(
                    resources.getQuantityString(R.plurals.home_rhymes_count, titles.size, titles.size), "🎵",
                    titles.firstOrNull()?.let {
                        val slug = ReadingCatalogue.slug(it)
                        cover(code, "poem/${slug}_0.webp", "poem/${slug}_0.jpg")
                    }
                )
            }
            HomePlace.PLAY -> Inside(
                text(R.string.home_play_nursery, R.string.home_play_lkg, R.string.home_play_ukg),
                byClass("🎈", "🔤", "📝")
            )
            HomePlace.QUIZ -> Inside(getString(R.string.home_quiz_class, className), "🧩")
            HomePlace.COLOURING -> {
                val count = ColourPictures.forLevel(Drawings.all(context).values, level).size
                Inside(resources.getQuantityString(R.plurals.home_pictures_count, count, count), "🎨")
            }
            HomePlace.LANGUAGES -> Inside(getString(R.string.home_languages_about), "अ")
            // School English has a banner of its own rather than a card here
            HomePlace.SCHOOL -> Inside("", "🎒")
        }
    }

    private fun subjectCard(subject: Subject, inside: Inside, row: ViewGroup): View {
        val card = LayoutInflater.from(requireContext()).inflate(R.layout.item_home_card, row, false)
        card.background = gradient(subject.from, subject.to, 26)
        card.clipToOutline = true
        card.findViewById<HomeCardArt>(R.id.cardArt).place = subject.place
        card.findViewById<TextView>(R.id.tvCardIcon).apply {
            text = if (inside.picture == null && inside.drawing == 0) inside.icon else ""
            // Letters in the circle take the card's colour by day, and are white on its night glass
            setTextColor(if (isNight()) Color.WHITE else ContextCompat.getColor(context, subject.to))
        }
        card.findViewById<ImageView>(R.id.ivCardPicture).apply {
            isVisible = inside.picture != null || inside.drawing != 0
            if (inside.drawing != 0) setImageResource(inside.drawing)
            inside.picture?.let { picture ->
                setImageDrawable(RoundedBitmapDrawableFactory.create(resources, picture).apply { isCircular = true })
                dim(this)
            }
        }
        card.findViewById<TextView>(R.id.tvCardTitle).setText(subject.place.title)
        card.findViewById<TextView>(R.id.tvCardAbout).text = inside.about
        card.contentDescription = "${getString(subject.place.title)}: ${inside.about}"
        tappable(card) { host?.openFromHome(subject.place) }
        return card
    }

    private fun cover(code: String, vararg names: String) = pictures(code, *names).firstNotNullOfOrNull { load(it) }

    /** The class's School English: a wide card with how many of its lessons are done. */
    private fun showSchool(card: View, settings: AppSettings, className: String) {
        val course = Curriculum.course(settings.classIndex)
        val done = settings.doneLessons(course.level)
        val finished = course.lessons.count { it.id in done }
        card.background = gradient(R.color.home_school_from, R.color.home_school_to, 26)
        card.clipToOutline = true
        card.findViewById<HomeCardArt>(R.id.schoolArt).place = HomePlace.SCHOOL
        val title = getString(R.string.home_school_title, className)
        val about = getString(R.string.lessons_done, finished, course.lessons.size)
        card.findViewById<TextView>(R.id.tvSchoolTitle).text = title
        card.findViewById<TextView>(R.id.tvSchoolAbout).text = about
        card.findViewById<ProgressBar>(R.id.schoolBar).apply {
            max = course.lessons.size
            progress = finished
        }
        card.contentDescription = "$title: $about"
        tappable(card) { host?.openFromHome(HomePlace.SCHOOL) }
    }

    // ── Today's picks ──

    private fun showPicks(row: LinearLayout, level: String, group: AgeGroup, code: String) {
        val context = requireContext()
        val settings = AppSettings(context)
        val day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        row.removeAllViews()
        // Rhymes and stories show where the child stopped; before the first one, a pick for the day
        fun stopped(kind: String, titles: List<String>) =
            settings.lastRead(kind, level)?.takeIf { it in titles } ?: titles.getOrNull(day % maxOf(1, titles.size))
        stopped("poem", unlocked(context, code, "poem", group.poems))?.let { title ->
            val slug = ReadingCatalogue.slug(title)
            pick(row, R.string.home_pick_rhyme, title, "🎵", pictures(code, "poem/${slug}_0.webp", "poem/${slug}_0.jpg"), HomePlace.RHYMES, title)
        }
        stopped("story", unlocked(context, code, "story", group.stories))?.let { title ->
            val slug = ReadingCatalogue.slug(title)
            pick(row, R.string.home_pick_story, title, "📚", pictures(code, "story/${slug}_p1.webp"), HomePlace.STORIES, title)
        }
        val games = NumberGames.TILES.getValue(level).filter { it !in LEARNING }
        val game = games[day % games.size]
        val (gameName, _) = NumberGames.NAMES_OF.getValue(game)
        pick(row, R.string.home_pick_numbers, gameName, R.drawable.pick_maths, HomePlace.NUMBERS, game)
        pick(row, R.string.home_pick_art, getString(R.string.home_colour_picture), R.drawable.pick_colour, HomePlace.COLOURING, null)
    }

    /** The titles of [titles] that have their words to read. */
    private fun written(context: Context, code: String, folder: String, titles: List<String>): List<String> {
        val ready = context.assets.list("read/$code/$folder").orEmpty().toSet()
        return titles.filter { "${ReadingCatalogue.slug(it)}.txt" in ready }
    }

    /** Those of them that need no coins to open. */
    private fun unlocked(context: Context, code: String, folder: String, titles: List<String>): List<String> =
        written(context, code, folder, titles).filter { title ->
            !(Coins.LOCKS_ON && code == ReadLanguage.ENGLISH &&
                Coins.get(context).isLocked(titles.indexOf(title), ReadingCatalogue.slug(title)))
        }

    private fun pick(row: LinearLayout, kind: Int, title: String, icon: String, pictures: List<String>, place: HomePlace, item: String?) {
        val picture = pictures.firstNotNullOfOrNull { load(it) }
        val card = pickCard(kind, title, place, item)
        val image = card.findViewById<ImageView>(R.id.ivPickPicture)
        image.setImageBitmap(picture)
        dim(image)
        image.isVisible = picture != null
        card.findViewById<TextView>(R.id.tvPickIcon).apply {
            text = icon
            isVisible = picture == null
        }
        // A pick with no picture of its own takes its subject's colours
        if (picture == null) subjects.first { it.place == place }.let { card.background = gradient(it.from, it.to, 22) }
        row.addView(card)
    }

    /** A pick with a drawing of its own, for the subjects that have no story pictures. */
    private fun pick(row: LinearLayout, kind: Int, title: String, drawing: Int, place: HomePlace, item: String?) {
        val card = pickCard(kind, title, place, item)
        card.findViewById<ImageView>(R.id.ivPickPicture).apply {
            setImageResource(drawing)
            dim(this)
        }
        card.findViewById<View>(R.id.tvPickIcon).isVisible = false
        row.addView(card)
    }

    private fun pickCard(kind: Int, title: String, place: HomePlace, item: String?): View {
        val card = layoutInflater.inflate(R.layout.item_home_pick, view?.findViewById(R.id.homePicks), false)
        card.clipToOutline = true
        card.findViewById<TextView>(R.id.tvPickKind).setText(kind)
        card.findViewById<TextView>(R.id.tvPickTitle).text = title
        card.contentDescription = "${getString(kind)}: $title"
        tappable(card) { host?.openFromHome(place, item) }
        return card
    }

    /** Where a story's or rhyme's picture may be: the language's own first, then the English one. */
    private fun pictures(code: String, vararg names: String) =
        names.map { "read/$code/pictures/$it" } + names.map { "read/en/pictures/$it" }

    /** A picture at about the size of a card, or none. */
    private fun load(path: String) = try {
        val options = BitmapFactory.Options().apply { inSampleSize = 2 }
        requireContext().assets.open(path).use { BitmapFactory.decodeStream(it, null, options) }
    } catch (e: Exception) {
        null
    }

    // ── Helpers ──

    private fun gradient(from: Int, to: Int, radius: Int) = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(ContextCompat.getColor(requireContext(), from), ContextCompat.getColor(requireContext(), to))
    ).apply {
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), ContextCompat.getColor(requireContext(), R.color.home_rim))
    }

    private fun isNight() =
        resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    /** Pictures are a little darker at night, so they don't glare. */
    private fun dim(picture: ImageView) =
        picture.setColorFilter(ContextCompat.getColor(requireContext(), R.color.home_picture_dim), PorterDuff.Mode.SRC_ATOP)

    /** The card sinks under the finger and springs back. */
    private fun tappable(card: View, onTap: () -> Unit) {
        card.foreground = ContextCompat.getDrawable(requireContext(), R.drawable.fg_home_card)
        card.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    view.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
            }
            false
        }
        card.setOnClickListener { onTap() }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private companion object {
        val LEARNING = setOf(NumberGames.CHART, NumberGames.TRACE, NumberGames.TABLE_CHART)
    }
}
