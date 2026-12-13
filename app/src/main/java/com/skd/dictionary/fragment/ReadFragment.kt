package com.skd.dictionary.fragment

import android.graphics.Rect
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.view.View
import android.view.ViewGroup
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.skd.dictionary.R
import com.skd.dictionary.adapter.LanguageSpinnerAdapter
import com.skd.dictionary.adapter.ReadTitleAdapter
import com.skd.dictionary.utils.AgeGroup
import com.skd.dictionary.utils.Alphabets
import com.skd.dictionary.utils.ReadingCatalogue

/**
 * "Read" tab. The reader picks a language and an age group, then stories, poems, play or quiz.
 * Stories and poems open over the list. Only English has titles so far.
 */
class ReadFragment : Fragment(R.layout.fragment_read) {

    private var ageIndex = 0
    private var section = SECTION_POEM
    /** The story or poem being read, or null while the list shows. */
    private var openTitle: String? = null
    private var onScreen = false

    private val sectionButtons = listOf(
        R.id.btnSectionPoem, R.id.btnSectionStory, R.id.btnSectionPlay, R.id.btnSectionQuiz
    )

    private val group: AgeGroup
        get() = ReadingCatalogue.groups[ageIndex]

    private var list: RecyclerView? = null
    private var soon: View? = null
    private var reader: View? = null
    private lateinit var titleAdapter: ReadTitleAdapter

    private val back = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = close()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.let {
            ageIndex = it.getInt(KEY_AGE).coerceIn(ReadingCatalogue.groups.indices)
            section = it.getInt(KEY_SECTION)
            openTitle = it.getString(KEY_TITLE)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_AGE, ageIndex)
        outState.putInt(KEY_SECTION, section)
        outState.putString(KEY_TITLE, openTitle)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        soon = view.findViewById(R.id.tvReadSoon)
        reader = view.findViewById(R.id.readReader)
        titleAdapter = ReadTitleAdapter { open(it) }
        list = view.findViewById<RecyclerView>(R.id.rvReadTitles).apply {
            layoutManager = GridLayoutManager(context, resources.getInteger(R.integer.read_columns))
            adapter = titleAdapter
        }
        setUpLanguages(view.findViewById(R.id.spinnerRead))
        setUpAges(view)
        view.findViewById<RadioGroup>(R.id.sectionGroup).apply {
            check(sectionButtons[section])
            setOnCheckedChangeListener { _, checkedId ->
                section = sectionButtons.indexOf(checkedId)
                showSection()
            }
        }
        view.findViewById<View>(R.id.btnReadBack).setOnClickListener { close() }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, back)

        showSection()
        openTitle?.let { open(it) }
    }

    /** Every language the Learn tab has is listed; the ones with nothing to read are dimmed. */
    private fun setUpLanguages(spinner: Spinner) {
        val items = Alphabets.all.map {
            LanguageSpinnerAdapter.LanguageItem(it.name, "", it.nativeName, enabled = it.name == READY_LANGUAGE)
        }
        spinner.adapter = LanguageSpinnerAdapter(requireContext(), items)
        spinner.setSelection(items.indexOfFirst { it.enabled }, false)
    }

    private fun setUpAges(view: View) {
        val ages = view.findViewById<RadioGroup>(R.id.ageGroups)
        val inRow = ages.orientation == RadioGroup.HORIZONTAL
        val gap = (6 * resources.displayMetrics.density).toInt()
        ReadingCatalogue.groups.forEachIndexed { index, age ->
            val chip = layoutInflater.inflate(R.layout.item_age_group, ages, false) as RadioButton
            chip.id = View.generateViewId()
            chip.isSaveEnabled = false
            // The name, with the ages in smaller type under it
            val label = "${age.name}\n${getString(R.string.read_ages, age.ages)}"
            chip.text = SpannableString(label).apply {
                setSpan(RelativeSizeSpan(0.75f), age.name.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            chip.layoutParams = (chip.layoutParams as ViewGroup.MarginLayoutParams).apply {
                if (inRow) marginEnd = gap else {
                    width = ViewGroup.LayoutParams.MATCH_PARENT
                    bottomMargin = gap
                }
            }
            ages.addView(chip)
            if (index == ageIndex) {
                ages.check(chip.id)
                // Bring the chosen group into view, after a rotation too.
                chip.post { chip.requestRectangleOnScreen(Rect(0, 0, chip.width, chip.height), true) }
            }
            chip.setOnClickListener {
                ageIndex = index
                showSection()
            }
        }
    }

    /** Lists the titles of the chosen age group and section; Play and Quiz are not ready. */
    private fun showSection() {
        val titles = when (section) {
            SECTION_POEM -> group.poems
            SECTION_STORY -> group.stories
            else -> emptyList()
        }
        val ready = readyFiles()
        titleAdapter.submit(titles.map { ReadTitleAdapter.Item(it, fileName(it) in ready) })
        list?.scrollToPosition(0)
        list?.isVisible = titles.isNotEmpty()
        soon?.isVisible = titles.isEmpty()
    }

    private fun folder() = "read/en/" + if (section == SECTION_POEM) "poem" else "story"

    private fun fileName(title: String) = ReadingCatalogue.slug(title) + ".txt"

    /** The files of this section that have been added to the assets. */
    private fun readyFiles(): Set<String> =
        requireContext().assets.list(folder()).orEmpty().toSet()

    private fun open(title: String) {
        val view = view ?: return
        if (fileName(title) !in readyFiles()) return
        openTitle = title
        view.findViewById<TextView>(R.id.tvReadTitle).text = title
        view.findViewById<TextView>(R.id.tvReadText).text = requireContext().assets
            .open("${folder()}/${fileName(title)}")
            .bufferedReader()
            .use { it.readText().trim() }
        view.findViewById<ScrollView>(R.id.readScroll).scrollTo(0, 0)
        reader?.isVisible = true
        updateBack()
    }

    private fun close() {
        openTitle = null
        reader?.isVisible = false
        updateBack()
    }

    /** Called by the screen as tabs change, so Back only closes a story that can be seen. */
    fun setOnScreen(visible: Boolean) {
        onScreen = visible
        updateBack()
    }

    private fun updateBack() {
        back.isEnabled = onScreen && openTitle != null
    }

    override fun onDestroyView() {
        super.onDestroyView()
        list = null
        soon = null
        reader = null
    }

    private companion object {
        const val SECTION_POEM = 0
        const val SECTION_STORY = 1
        const val READY_LANGUAGE = "English"
        const val KEY_AGE = "read_age"
        const val KEY_SECTION = "read_section"
        const val KEY_TITLE = "read_title"
    }
}
