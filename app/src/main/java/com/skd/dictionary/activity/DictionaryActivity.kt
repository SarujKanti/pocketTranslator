package com.skd.dictionary.activity

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.AdapterView
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.GravityCompat
import androidx.core.view.isVisible
import androidx.drawerlayout.widget.DrawerLayout
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.skd.dictionary.R
import com.skd.dictionary.utils.GrownUp
import com.skd.dictionary.utils.Account
import com.skd.dictionary.utils.Coins
import com.skd.dictionary.fragment.AlphabetFragment
import com.skd.dictionary.fragment.HomeFragment
import com.skd.dictionary.fragment.HomeHost
import com.skd.dictionary.fragment.HomePlace
import com.skd.dictionary.fragment.NumbersFragment
import com.skd.dictionary.fragment.WordsFragment
import com.skd.dictionary.fragment.ChartsFragment
import com.skd.dictionary.fragment.ChartsHost
import com.skd.dictionary.fragment.ReadFragment
import com.skd.dictionary.fragment.ReadHost
import com.skd.dictionary.fragment.SettingsFragment
import com.skd.dictionary.utils.AppSettings
import com.skd.dictionary.view.TranslateIcon
import com.skd.dictionary.utils.ReadingCatalogue
import com.skd.dictionary.utils.Profile
import com.skd.dictionary.adapter.LanguageSpinnerAdapter
import com.skd.dictionary.adapter.SavedTranslationAdapter
import com.skd.dictionary.adapter.WordDetailAdapter
import com.skd.dictionary.dataModel.WordDetailItem
import com.skd.dictionary.utils.LanguageConstants
import com.skd.dictionary.utils.SavedTranslation
import com.skd.dictionary.utils.SavedTranslations
import com.skd.dictionary.utils.TextRules
import com.skd.dictionary.utils.TranslationLanguage
import com.skd.dictionary.utils.TranslationLanguages
import com.skd.dictionary.utils.TranslatorHelper
import com.skd.dictionary.viewModel.DictionaryViewModel
import kotlin.math.max

class DictionaryActivity : AppCompatActivity(), HomeHost, ChartsHost, ReadHost {

    // Very big letters in the phone's settings are held to a size the screens fit
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.skd.dictionary.utils.KidScale.wrap(newBase))
    }

    private lateinit var translatorHelper: TranslatorHelper
    private lateinit var savedTranslations: SavedTranslations
    private lateinit var dictionaryViewModel: DictionaryViewModel
    private lateinit var tts: TextToSpeech
    private var isTtsReady = false

    private lateinit var etInput: EditText
    private lateinit var tvCounter: TextView
    private lateinit var btnPasteCopy: ImageButton
    private lateinit var btnClearInput: ImageButton
    private lateinit var btnSpeakInput: ImageButton
    private lateinit var spinnerSource: Spinner
    private lateinit var spinnerTarget: Spinner
    private lateinit var btnTranslate: View
    private lateinit var ivTranslateArrow: View
    private lateinit var progressTranslation: ProgressBar
    private lateinit var tvChipSource: TextView
    private lateinit var tvChipTarget: TextView
    private lateinit var tvResult: TextView
    private lateinit var tvPronunciation: TextView
    private lateinit var progressWordDetails: ProgressBar
    private lateinit var rvWordDetails: RecyclerView
    private lateinit var wordDetailAdapter: WordDetailAdapter

    private var source = TranslationLanguages.english
    private var target = TranslationLanguages.named("Hindi")

    /** The translation on screen, if any. */
    private var current: SavedTranslation? = null

    // Only the newest request may update the screen.
    private var requestId = 0
    private var isTranslating = false
    private var requestedText = ""
    private val handler = Handler(Looper.getMainLooper())
    private val slowDownloadNotice = Runnable { toast(R.string.still_translating) }

    private val voiceInput =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) setInput(spoken)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // New questions from the online question bank, at most once a day (does nothing offline)
        com.skd.dictionary.utils.QuestionFile.refresh(this)
        enableEdgeToEdge()
        // Added at once, not when the screen starts, so the tabs' own Back steps and the drawer's come first
        onBackPressedDispatcher.addCallback(backHome)
        setContentView(R.layout.activity_dictionary)
        com.skd.dictionary.utils.AppUpdates(this)
        // The input box filters by language, so restore the languages before it gets its text.
        savedInstanceState?.let {
            source = TranslationLanguages.named(it.getString(KEY_SOURCE))
            target = TranslationLanguages.named(it.getString(KEY_TARGET))
        }

        translatorHelper = TranslatorHelper()
        savedTranslations = SavedTranslations(this)
        dictionaryViewModel = ViewModelProvider(this)[DictionaryViewModel::class.java]

        setupWindow()
        initViews()
        setupHeader()
        setupLanguages()
        setupInput()
        setupResultActions()
        setUpDrawer()
        showScreen()
        observeDictionaryData()
        initTextToSpeech()
        preloadLanguages()

        savedInstanceState?.getStringArray(KEY_CURRENT)?.let { (from, to, text, translation) ->
            showTranslation(SavedTranslation(from, to, text, translation))
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_SOURCE, source.name)
        outState.putString(KEY_TARGET, target.name)
        outState.putString(KEY_SCREEN, screen.name)
        outState.putString(KEY_CARD, card.name)
        current?.let {
            outState.putStringArray(KEY_CURRENT, arrayOf(it.source, it.target, it.text, it.translation))
        }
    }

    private fun setupWindow() {
        // Dark status and navigation bar icons on the light theme, light ones on the dark.
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = night != Configuration.UI_MODE_NIGHT_YES
            isAppearanceLightNavigationBars = night != Configuration.UI_MODE_NIGHT_YES
        }

        // Switching theme rebuilds the screen in the same window, and Android 15 then lays it
        // out between the system bars again. These older flags keep it edge to edge.
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = window.decorView.systemUiVisibility or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        val header = findViewById<View>(R.id.viewHeader)
        val main = findViewById<View>(R.id.main)
        val drawerContent = findViewById<View>(R.id.settingsDrawer)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.drawer)) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
            // The title bar's white runs up behind the status bar.
            header.setPadding(header.paddingLeft, bars.top, header.paddingRight, 0)
            header.updateLayoutParams {
                height = bars.top + resources.getDimensionPixelSize(R.dimen.header_height)
            }
            main.setPadding(bars.left, 0, bars.right, max(bars.bottom, keyboard.bottom))
            // The drawer has its own title bar, which also runs up behind the status bar
            findViewById<View>(R.id.settingsHeader)?.let { title ->
                title.setPadding(title.paddingLeft, bars.top, title.paddingRight, 0)
                title.updateLayoutParams {
                    height = bars.top + resources.getDimensionPixelSize(R.dimen.header_height)
                }
            }
            drawerContent.setPadding(bars.left, 0, 0, max(bars.bottom, keyboard.bottom))
            WindowInsetsCompat.CONSUMED
        }
    }

    private fun initViews() {
        etInput = findViewById(R.id.etInput)
        tvCounter = findViewById(R.id.tvCounter)
        btnPasteCopy = findViewById(R.id.btnPasteCopy)
        btnClearInput = findViewById(R.id.btnClearInput)
        btnSpeakInput = findViewById(R.id.btnSpeakInput)
        spinnerSource = findViewById(R.id.spinnerSource)
        spinnerTarget = findViewById(R.id.spinnerTarget)
        btnTranslate = findViewById(R.id.btnTranslate)
        ivTranslateArrow = findViewById(R.id.ivTranslateArrow)
        progressTranslation = findViewById(R.id.progressTranslation)
        tvChipSource = findViewById(R.id.tvChipSource)
        tvChipTarget = findViewById(R.id.tvChipTarget)
        tvResult = findViewById(R.id.tvResult)
        tvPronunciation = findViewById(R.id.tvPronunciation)
        progressWordDetails = findViewById(R.id.progressWordDetails)
        rvWordDetails = findViewById(R.id.rvWordDetails)

        wordDetailAdapter = WordDetailAdapter(mutableListOf())
        rvWordDetails.layoutManager = LinearLayoutManager(this)
        rvWordDetails.adapter = wordDetailAdapter
    }

    private fun setupHeader() {
        findViewById<View>(R.id.btnBack).setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        findViewById<View>(R.id.btnSaved).setOnClickListener { showSavedSheet() }
        setUpCoins()

        findViewById<ImageButton>(R.id.btnOpenTranslate).apply {
            setImageDrawable(TranslateIcon(resources.displayMetrics.density))
            setOnClickListener { go(Screen.TRANSLATE) }
        }
    }

    // ── Languages ───────────────────────────────────────────────────────────

    private fun setupLanguages() {
        listOf(spinnerSource to true, spinnerTarget to false).forEach { (spinner, isSource) ->
            val items = TranslationLanguages.all.map {
                LanguageSpinnerAdapter.LanguageItem(it.name, "", it.nativeName)
            }
            spinner.adapter = LanguageSpinnerAdapter(this, items)
            spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) {
                    onLanguagePicked(TranslationLanguages.all[position], isSource)
                }

                override fun onNothingSelected(parent: AdapterView<*>) = Unit
            }
        }
        findViewById<View>(R.id.btnSwap).setOnClickListener { swapLanguages() }
        showLanguages()
    }

    private fun onLanguagePicked(picked: TranslationLanguage, isSource: Boolean) {
        // Also called when showLanguages() moves a spinner, which changes nothing.
        if (picked == if (isSource) source else target) return
        val (newSource, newTarget) = TranslationLanguages.choose(source, target, picked, isSource)
        source = newSource
        target = newTarget
        clearResult()
        showLanguages()
    }

    /** Puts the translation in the box, ready to go back the other way. */
    private fun swapLanguages() {
        val shown = current
        source = target.also { target = source }
        showLanguages()
        if (shown == null) {
            clearResult()
        } else {
            setInput(shown.translation)
            showTranslation(
                SavedTranslation(source.name, target.name, shown.translation, shown.text)
            )
        }
    }

    private fun showLanguages() {
        spinnerSource.setSelection(TranslationLanguages.all.indexOf(source))
        spinnerTarget.setSelection(TranslationLanguages.all.indexOf(target))
        tvChipSource.text = source.name
        tvChipTarget.text = target.name
        etInput.hint = getString(R.string.enter_text_hint, source.name)
    }

    // ── Input ───────────────────────────────────────────────────────────────

    private fun setupInput() {
        val englishFilter = InputFilter { text, start, end, _, _, _ ->
            if (source != TranslationLanguages.english) return@InputFilter null
            val typed = text.subSequence(start, end)
            val kept = TextRules.keepEnglish(typed)
            if (kept.length == typed.length) null else kept
        }
        etInput.filters = arrayOf(englishFilter, InputFilter.LengthFilter(TextRules.MAX_LENGTH))

        // Wrap long text, but still show an action key that translates.
        etInput.imeOptions = EditorInfo.IME_ACTION_GO
        etInput.setRawInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
        etInput.setHorizontallyScrolling(false)
        etInput.maxLines = Int.MAX_VALUE
        etInput.setOnEditorActionListener { _, actionId, event ->
            // A physical keyboard's Enter arrives as a key press, down then up.
            val isEnter = event?.keyCode == KeyEvent.KEYCODE_ENTER && !event.isShiftPressed
            if (actionId != EditorInfo.IME_ACTION_GO && !isEnter) {
                return@setOnEditorActionListener false
            }
            if (event == null || event.action == KeyEvent.ACTION_DOWN) translate()
            true
        }

        etInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (isTranslating && s.toString().trim() != requestedText) cancelTranslation()
                showInputState()
            }
        })
        showInputState()

        btnTranslate.setOnClickListener { translate() }
        findViewById<View>(R.id.btnMic).setOnClickListener { startVoiceInput() }
        btnPasteCopy.setOnClickListener {
            if (etInput.text.isEmpty()) paste() else copy(etInput.text.toString())
        }
        btnClearInput.setOnClickListener {
            etInput.text.clear()
            clearResult()
        }
        btnSpeakInput.setOnClickListener {
            speak(etInput.text.toString().trim(), source, R.string.nothing_to_speak)
        }
    }

    private fun setInput(text: String) {
        etInput.setText(text)
        etInput.setSelection(etInput.text.length)
    }

    private fun showInputState() {
        val length = etInput.text.length
        tvCounter.text = getString(R.string.character_count, length, TextRules.MAX_LENGTH)
        btnClearInput.isVisible = length > 0
        btnSpeakInput.isVisible = length > 0
        // One button: it pastes into an empty box and copies a filled one.
        btnPasteCopy.contentDescription =
            getString(if (length == 0) R.string.paste else R.string.copy_text)
    }

    private fun paste() {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()?.trim()
        if (text.isNullOrEmpty()) {
            toast(R.string.clipboard_empty)
            return
        }
        setInput(text)
        // The English box refuses other scripts, so say why nothing appeared.
        if (etInput.text.isBlank()) toast(R.string.text_not_english)
    }

    private fun copy(text: String) {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), text))
        // Android 13 and later show their own confirmation.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) toast(R.string.copied)
    }

    private fun startVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, source.locale.toLanguageTag())
        try {
            voiceInput.launch(intent)
        } catch (e: ActivityNotFoundException) {
            toast(R.string.voice_input_unavailable)
        }
    }

    // ── Translation ─────────────────────────────────────────────────────────

    private fun translate() {
        hideKeyboard()
        val text = etInput.text.toString().trim()
        if (text.isEmpty()) {
            toast(R.string.please_enter_word)
            return
        }

        val from = source
        val to = target
        val request = ++requestId
        requestedText = text
        showTranslating(true)
        // The dictionary is English only. With another source, wait for the English result.
        if (from == TranslationLanguages.english) lookUp(text) else clearDetails()

        translatorHelper.translate(
            text = text,
            sourceLanguage = from.code,
            targetLanguage = to.code,
            onSuccess = { translation ->
                if (request == requestId) {
                    showTranslating(false)
                    showTranslation(SavedTranslation(from.name, to.name, text, translation))
                    if (to == TranslationLanguages.english) lookUp(translation)
                }
            },
            onError = {
                if (request == requestId) {
                    showTranslating(false)
                    toast(R.string.failed_translating)
                }
            }
        )
    }

    private fun cancelTranslation() {
        requestId++
        showTranslating(false)
    }

    private fun showTranslating(translating: Boolean) {
        isTranslating = translating
        btnTranslate.isEnabled = !translating
        ivTranslateArrow.isVisible = !translating
        progressTranslation.isVisible = translating
        handler.removeCallbacks(slowDownloadNotice)
        if (translating) handler.postDelayed(slowDownloadNotice, SLOW_DOWNLOAD_MILLIS)
    }

    private fun showTranslation(translation: SavedTranslation) {
        current = translation
        tvResult.text = translation.translation
        val latin = if (TranslationLanguages.named(translation.target) == TranslationLanguages.english) {
            ""
        } else {
            romanize(translation.translation)
        }
        tvPronunciation.text = latin
        tvPronunciation.isVisible = latin.isNotBlank() && latin != translation.translation
    }

    private fun clearResult() {
        cancelTranslation()
        current = null
        tvResult.text = ""
        tvPronunciation.text = ""
        tvPronunciation.isVisible = false
        clearDetails()
    }

    private fun romanize(text: String): String {
        // Android 10 and later can transliterate; older versions show the translation alone.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return ""
        return try {
            // Any-Latin converts any Unicode script → Latin; NFD+Mark removal strips diacritics
            android.icu.text.Transliterator
                .getInstance("Any-Latin; NFD; [:Nonspacing Mark:] Remove; NFC")
                .transliterate(text)
        } catch (e: Exception) {
            ""
        }
    }

    private fun setupResultActions() {
        findViewById<View>(R.id.btnSpeak).setOnClickListener {
            speak(
                current?.translation.orEmpty(),
                TranslationLanguages.named(current?.target),
                R.string.nothing_to_pronounce
            )
        }
        findViewById<View>(R.id.btnCopy).setOnClickListener {
            val shown = current
            if (shown == null) toast(R.string.nothing_to_copy) else copy(shown.translation)
        }
        findViewById<View>(R.id.btnShare).setOnClickListener {
            val shown = current
            if (shown == null) {
                toast(R.string.nothing_to_copy)
            } else {
                val send = Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, shown.translation)
                GrownUp.ask(this) {
                    startActivity(Intent.createChooser(send, getString(R.string.share_translation)))
                }
            }
        }
    }

    // ── Dictionary details ──────────────────────────────────────────────────

    private fun lookUp(english: String) {
        val word = TextRules.dictionaryWord(english)
        clearDetails()
        if (word != null) {
            progressWordDetails.isVisible = true
            dictionaryViewModel.getWordDetails(word.lowercase())
        }
    }

    private fun clearDetails() {
        dictionaryViewModel.clear()
        progressWordDetails.isVisible = false
        rvWordDetails.isVisible = false
    }

    private fun observeDictionaryData() {
        dictionaryViewModel.wordDetails.observe(this) { responseList ->
            val items = mutableListOf<WordDetailItem>()

            responseList.forEach { response ->
                response.meanings?.forEach { meaning ->
                    meaning.definitions?.forEach { def ->

                        def.definition?.let {
                            items.add(
                                WordDetailItem(
                                    title = meaning.partOfSpeech?.uppercase() ?: "Definition",
                                    description = it
                                )
                            )
                        }

                        def.example?.let {
                            items.add(
                                WordDetailItem("Example", it)
                            )
                        }

                        def.synonyms?.takeIf { it.isNotEmpty() }?.let {
                            items.add(WordDetailItem("Synonyms", it.joinToString(", ")))
                        }

                        def.antonyms?.takeIf { it.isNotEmpty() }?.let {
                            items.add(WordDetailItem("Antonyms", it.joinToString(", ")))
                        }
                    }
                }
            }

            wordDetailAdapter.updateList(items)
            if (items.isNotEmpty()) progressWordDetails.isVisible = false
            rvWordDetails.isVisible = items.isNotEmpty()
        }

        dictionaryViewModel.error.observe(this) { errorMsg ->
            if (errorMsg == null) return@observe
            progressWordDetails.isVisible = false
            rvWordDetails.isVisible = false
            Toast.makeText(this, errorMsg, Toast.LENGTH_SHORT).show()
            dictionaryViewModel.errorShown()
        }
    }

    // ── Header actions ──────────────────────────────────────────────────────

    private fun showSavedSheet() {
        hideKeyboard()
        val sheet = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_saved, null)
        val save = view.findViewById<TextView>(R.id.btnSaveCurrent)
        val empty = view.findViewById<View>(R.id.tvNoSaved)
        val list = view.findViewById<RecyclerView>(R.id.rvSaved)

        lateinit var adapter: SavedTranslationAdapter
        fun refresh() {
            val items = savedTranslations.all()
            adapter.submit(items)
            empty.isVisible = items.isEmpty()
            val shown = current
            save.isEnabled = shown != null && shown !in items
            save.setText(
                when {
                    shown == null -> R.string.nothing_to_save
                    shown in items -> R.string.already_saved
                    else -> R.string.save_current
                }
            )
        }
        adapter = SavedTranslationAdapter(
            onOpen = {
                sheet.dismiss()
                open(it)
            },
            onDelete = {
                savedTranslations.remove(it)
                refresh()
            }
        )
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter
        save.setOnClickListener {
            current?.let { savedTranslations.add(it) }
            refresh()
        }
        refresh()

        sheet.setContentView(view)
        sheet.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        sheet.behavior.skipCollapsed = true
        com.skd.dictionary.utils.Glass.style(sheet)
        openDialog?.dismiss()
        openDialog = sheet
        sheet.show()
    }

    /** Shows a saved translation on the Translate tab. */
    private fun open(saved: SavedTranslation) {
        go(Screen.TRANSLATE)
        clearResult()
        source = TranslationLanguages.named(saved.source)
        target = TranslationLanguages.named(saved.target)
        showLanguages()
        setInput(saved.text)
        showTranslation(saved)
    }

    // ── Settings drawer ─────────────────────────────────────────────────────

    private val drawer: DrawerLayout by lazy { findViewById(R.id.drawer) }

    private val settingsFragment: SettingsFragment?
        get() = supportFragmentManager.findFragmentById(R.id.settingsDrawer) as? SettingsFragment

    /** Back closes the drawer; only on while it is open. */
    private val closeDrawerOnBack = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = drawer.closeDrawer(GravityCompat.START)
    }

    private fun setUpDrawer() {
        // Opened only by its buttons, so a child tracing near the edge can't pull it out
        drawer.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, GravityCompat.START)
        onBackPressedDispatcher.addCallback(this, closeDrawerOnBack)
        drawer.addDrawerListener(object : DrawerLayout.SimpleDrawerListener() {
            override fun onDrawerOpened(drawerView: View) {
                // While open it can be swiped shut
                drawer.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, GravityCompat.START)
                leaveForSettings()
            }

            override fun onDrawerClosed(drawerView: View) {
                drawer.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, GravityCompat.START)
                returnFromSettings()
            }
        })
        findViewById<View>(R.id.btnMenu).setOnClickListener {
            if (screen == Screen.HOME) showSettings() else go(Screen.HOME)
        }
    }

    private fun showSettings() {
        hideKeyboard()
        settingsFragment?.prepare()
        leaveForSettings()
        drawer.openDrawer(GravityCompat.START)
    }

    /** The screen behind goes quiet, as it does when another tab is picked. */
    private fun leaveForSettings() {
        closeDrawerOnBack.isEnabled = true
        com.skd.dictionary.utils.KidRecord.end(this)
        (supportFragmentManager.findFragmentById(R.id.readContainer) as? ReadFragment)?.setOnScreen(false)
        (supportFragmentManager.findFragmentById(R.id.numbersContainer) as? NumbersFragment)?.setOnScreen(false)
        wordsFragment?.setOnScreen(false)
        chartsFragment?.setOnScreen(false)
    }

    /** The tab comes back, with what was changed in Settings. */
    private fun returnFromSettings() {
        closeDrawerOnBack.isEnabled = false
        settingsFragment?.closed()
        showProfile()
        // A new limit counts at once
        checkPlayTime()
        (supportFragmentManager.findFragmentById(R.id.learnContainer) as? AlphabetFragment)
            ?.setPencilThickness(AppSettings(this).pencilThickness)
        showScreen()
    }

    /** Puts the profile's picture in the header. */
    private fun showProfile() {
        val size = (34 * resources.displayMetrics.density).toInt()
        findViewById<ImageButton>(R.id.btnProfile).setImageDrawable(Profile.avatar(this, size))
        Profile.fetchGooglePhoto(this) { if (!isDestroyed) showProfile() }
    }

    override fun onPause() {
        handler.removeCallbacks(countPlay)
        super.onPause()
        com.skd.dictionary.utils.KidRecord.pause(this)
    }

    override fun onResume() {
        super.onResume()
        com.skd.dictionary.utils.KidRecord.resume(this)
        // The profile, the sign-in and the pencil are changed on other screens
        showProfile()
        val learn = supportFragmentManager.findFragmentById(R.id.learnContainer)
        (learn as? AlphabetFragment)?.setPencilThickness(AppSettings(this).pencilThickness)
        handler.postDelayed(countPlay, PLAY_TICK_SECONDS * 1000)
        checkPlayTime()
    }

    // ── Tabs ────────────────────────────────────────────────────────────────

    /** One screen shows at a time; Home leads to the others. */
    private enum class Screen { HOME, LEARN, WORDS, CHARTS, READ, NUMBERS, TRANSLATE }

    private var screen = Screen.HOME
    /** The Home card whose screen is open. */
    private var card = HomePlace.ENGLISH

    private fun go(to: Screen) {
        screen = to
        showScreen()
    }

    // The screens stay alive and are only hidden, so typed text and drawings survive a switch.
    private fun showScreen() {
        val home = screen == Screen.HOME
        val translating = screen == Screen.TRANSLATE
        val learning = screen == Screen.LEARN
        val reading = screen == Screen.READ
        val counting = screen == Screen.NUMBERS
        if (!translating) hideKeyboard()
        // The parents' report times the letter and word screens from here; the others time themselves
        when (screen) {
            Screen.LEARN -> com.skd.dictionary.utils.KidRecord.begin(this, com.skd.dictionary.utils.KidRecord.LETTERS)
            Screen.WORDS -> com.skd.dictionary.utils.KidRecord.begin(this, com.skd.dictionary.utils.KidRecord.WORDS)
            Screen.CHARTS -> com.skd.dictionary.utils.KidRecord.begin(this, com.skd.dictionary.utils.KidRecord.CHARTS)
            else -> com.skd.dictionary.utils.KidRecord.end(this)
        }
        backHome.isEnabled = !home
        // The title bar's first button opens the menu on Home, and leads back to Home elsewhere
        findViewById<ImageButton>(R.id.btnMenu).apply {
            setImageResource(if (home) R.drawable.ic_menu else R.drawable.ic_home_house)
            contentDescription = getString(if (home) R.string.settings else R.string.tab_home)
        }
        findViewById<View>(R.id.homeContainer).isVisible = home
        if (home) (supportFragmentManager.findFragmentById(R.id.homeContainer) as? HomeFragment)?.refresh()
        findViewById<View>(R.id.scrollContent).isVisible = translating
        findViewById<View>(R.id.learnContainer).isVisible = learning
        findViewById<View>(R.id.wordsContainer).isVisible = screen == Screen.WORDS
        wordsFragment?.setOnScreen(screen == Screen.WORDS)
        findViewById<View>(R.id.chartsContainer).isVisible = screen == Screen.CHARTS
        chartsFragment?.setOnScreen(screen == Screen.CHARTS)
        findViewById<View>(R.id.numbersContainer).isVisible = counting
        findViewById<View>(R.id.readContainer).isVisible = reading
        readFragment?.setOnScreen(reading)
        numbersFragment?.setOnScreen(counting)
        // On Translate the bookmark takes the Translate button's place
        findViewById<View>(R.id.btnSaved).isVisible = translating
        // Inside a Home card the bar is just back, Home, the child's class and the coins
        val inCard = learning || reading || counting || screen == Screen.WORDS || screen == Screen.CHARTS
        findViewById<View>(R.id.btnBack).isVisible = inCard
        // Translate keeps to Home and the saved translations: no coins and no profile
        findViewById<View>(R.id.btnOpenTranslate).isVisible = home
        findViewById<View>(R.id.btnProfile).isVisible = !inCard && !translating
        findViewById<View>(R.id.coinButton).isVisible = !translating
        showTitle()
    }

    /** The app's name, "Translator" on Translate, or a Home card and the class, as in "Stories (LKG)". */
    private fun showTitle() {
        // Inside one chart the bar names it, as in "Birds (LKG)"
        val name = chartsFragment?.openTitle?.takeIf { screen == Screen.CHARTS } ?: card.title
        val inCard = screen != Screen.HOME && screen != Screen.TRANSLATE
        val translating = screen == Screen.TRANSLATE
        findViewById<TextView>(R.id.tvTitle).text = when {
            inCard -> getString(R.string.card_title, getString(name), ReadingCatalogue.groups[AppSettings(this).classIndex].name)
            translating -> getString(R.string.translator_title)
            else -> com.skd.dictionary.utils.Brand.name(this)
        }
        findViewById<TextView>(R.id.tvTagline).apply {
            setText(if (translating) R.string.translator_tagline else R.string.app_tagline)
            isVisible = !inCard && resources.getBoolean(R.bool.show_header_subtitle)
        }
    }

    override fun leaveRead() {
        go(Screen.HOME)
    }

    override fun chartChanged() {
        showTitle()
    }

    // ── Home ──

    /** Back from any other tab goes to Home before it leaves the app. */
    private val backHome = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            go(Screen.HOME)
        }
    }

    private val readFragment get() = supportFragmentManager.findFragmentById(R.id.readContainer) as? ReadFragment
    private val numbersFragment get() = supportFragmentManager.findFragmentById(R.id.numbersContainer) as? NumbersFragment
    private val wordsFragment get() = supportFragmentManager.findFragmentById(R.id.wordsContainer) as? WordsFragment

    private val chartsFragment get() = supportFragmentManager.findFragmentById(R.id.chartsContainer) as? ChartsFragment

    override fun openFromHome(place: HomePlace, item: String?) {
        val classIndex = AppSettings(this).classIndex
        card = place
        when (place) {
            HomePlace.ENGLISH, HomePlace.LANGUAGES -> {
                go(Screen.LEARN)
                (supportFragmentManager.findFragmentById(R.id.learnContainer) as? AlphabetFragment)
                    ?.openLanguages(place == HomePlace.LANGUAGES)
            }
            HomePlace.WORDS -> {
                go(Screen.WORDS)
                wordsFragment?.showClass(classIndex)
                wordsFragment?.sayCurrent()
            }
            HomePlace.CHARTS -> {
                go(Screen.CHARTS)
                chartsFragment?.showList(classIndex)
            }
            HomePlace.NUMBERS -> {
                go(Screen.NUMBERS)
                numbersFragment?.showClass(classIndex, item)
            }
            else -> {
                go(Screen.READ)
                val section = when (place) {
                    HomePlace.STORIES -> ReadFragment.SECTION_STORY
                    HomePlace.RHYMES -> ReadFragment.SECTION_POEM
                    HomePlace.PLAY -> ReadFragment.SECTION_PLAY
                    HomePlace.QUIZ -> ReadFragment.SECTION_QUIZ
                    else -> ReadFragment.SECTION_COLOUR
                }
                readFragment?.openSection(section, classIndex, item)
            }
        }
    }

    override fun showClass(index: Int) {
        readFragment?.showClass(index)
        numbersFragment?.showClass(index)
    }

    // ── Daily play time ──

    private var restScreen: android.app.Dialog? = null

    private val countPlay = object : Runnable {
        override fun run() {
            com.skd.dictionary.utils.ScreenTime.add(this@DictionaryActivity, PLAY_TICK_SECONDS)
            checkPlayTime()
            handler.postDelayed(this, PLAY_TICK_SECONDS * 1000)
        }
    }

    /** Puts the sleepy flower over the app once today's play time is used. */
    private fun checkPlayTime() {
        if (!com.skd.dictionary.utils.ScreenTime.isOver(this)) {
            restScreen?.dismiss()
            restScreen = null
            return
        }
        if (restScreen?.isShowing == true) return
        readFragment?.setOnScreen(false)
        numbersFragment?.setOnScreen(false)
        wordsFragment?.setOnScreen(false)
        chartsFragment?.setOnScreen(false)
        com.skd.dictionary.utils.KidRecord.end(this)
        restScreen = com.skd.dictionary.utils.RestScreen.show(this) {
            com.skd.dictionary.utils.ScreenTime.extend(this)
            checkPlayTime()
            showScreen()
        }
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        screen = Screen.values().firstOrNull { it.name == savedInstanceState.getString(KEY_SCREEN) } ?: Screen.HOME
        card = HomePlace.values().firstOrNull { it.name == savedInstanceState.getString(KEY_CARD) } ?: card
        showScreen()
        if (drawer.isDrawerOpen(GravityCompat.START)) leaveForSettings()
    }

    // ── Speech and helpers ──────────────────────────────────────────────────

    private fun preloadLanguages() {
        // Download all 8 language models in the background at startup so
        // every language translates instantly when the user picks it.
        LanguageConstants.indianLanguages.values.forEach { translatorHelper.downloadModel(it) }
    }

    private fun initTextToSpeech() {
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) isTtsReady = true
        }
    }

    private fun speak(text: String, language: TranslationLanguage, emptyMessage: Int) {
        if (text.isEmpty()) {
            toast(emptyMessage)
            return
        }
        if (!isTtsReady) {
            toast(R.string.speech_not_ready)
            return
        }
        if (tts.setLanguage(language.locale) < TextToSpeech.LANG_AVAILABLE) {
            val message = getString(R.string.voice_missing, language.name)
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            return
        }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "HOME_SPEAK")
    }

    private fun toast(message: Int) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun hideKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(etInput.windowToken, 0)
    }

    // ── Coins ──

    private val showCoinCount: (Int) -> Unit = { balance ->
        runOnUiThread {
            findViewById<TextView>(R.id.tvCoins)?.let {
                it.text = getString(R.string.coins_chip, balance)
            }
            findViewById<View>(R.id.coinButton)?.contentDescription =
                resources.getQuantityString(R.plurals.coins_balance, balance, balance)
            coinSheet?.findViewById<TextView>(R.id.tvCoinBalance)?.let {
                it.text = getString(R.string.coins_chip, balance)
                it.contentDescription = resources.getQuantityString(R.plurals.coins_balance, balance, balance)
            }
        }
    }
    private var coinSheet: BottomSheetDialog? = null

    /** The open message box, closed with the screen so it can't leak when the phone is turned. */
    private var openDialog: android.app.Dialog? = null

    /** Coins need a Gmail account once sign-in is set up; the sheet opens after signing in. */
    private val loginForCoins =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) showCoinSheet()
        }

    private fun setUpCoins() {
        val coins = Coins.get(this)
        coins.addListener(showCoinCount)
        showCoinCount(coins.balance)
        Account.resume(this)
        findViewById<View>(R.id.btnProfile).setOnClickListener { showSettings() }
        findViewById<View>(R.id.coinButton).setOnClickListener {
            if (!Account.isSignedIn(this)) askToLogIn() else showCoinSheet()
        }
    }

    /** Not signed in: how coins work, with Login / Sign up at the bottom, or Not now to carry on. */
    private fun askToLogIn() {
        val view = layoutInflater.inflate(R.layout.dialog_coins, null)
        val box = com.skd.dictionary.utils.Glass.alert(this).setView(view).create()
        view.findViewById<View>(R.id.btnCoinsLogin).setOnClickListener {
            box.dismiss()
            loginForCoins.launch(
                Intent(this, LoginActivity::class.java).putExtra(LoginActivity.EXTRA_REQUIRED, true)
            )
        }
        view.findViewById<View>(R.id.btnCoinsMine).setOnClickListener {
            box.dismiss()
            showCoinSheet()
        }
        com.skd.dictionary.utils.Glass.style(box)
        openDialog?.dismiss()
        openDialog = box
        box.show()
    }

    private fun showCoinSheet() {
        coinSheet?.dismiss()
        val view = layoutInflater.inflate(R.layout.sheet_coins, null)
        val sheet = BottomSheetDialog(this)
        sheet.setContentView(view)
        coinSheet = sheet
        sheet.setOnDismissListener { if (coinSheet === sheet) coinSheet = null }
        showCoinCount(Coins.get(this).balance)
        val account = view.findViewById<TextView>(R.id.tvCoinAccount)
        val button = view.findViewById<TextView>(R.id.btnCoinAccount)
        val email = Account.email(this)
        when {
            !Account.isSetUp(this) -> {
                account.setText(R.string.coins_sign_in_soon)
                button.setText(R.string.coins_ok)
                button.setOnClickListener { sheet.dismiss() }
            }
            email != null -> {
                account.text = getString(R.string.coins_signed_in, email)
                button.setText(R.string.coins_sign_out)
                button.setOnClickListener {
                    Account.signOut(this)
                    showProfile()
                    sheet.dismiss()
                }
            }
            else -> {
                account.setText(R.string.coins_on_phone)
                button.setText(R.string.coins_sign_in)
                button.setOnClickListener {
                    sheet.dismiss()
                    loginForCoins.launch(
                        Intent(this, LoginActivity::class.java).putExtra(LoginActivity.EXTRA_REQUIRED, true)
                    )
                }
            }
        }
        // Open fully, so a phone turned sideways shows the whole sheet, not just its top
        sheet.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        sheet.behavior.skipCollapsed = true
        com.skd.dictionary.utils.Glass.style(sheet)
        sheet.show()
    }

    override fun onDestroy() {
        Coins.get(this).removeListener(showCoinCount)
        coinSheet?.dismiss()
        openDialog?.dismiss()
        openDialog = null
        restScreen?.dismiss()
        restScreen = null
        super.onDestroy()
        requestId++
        handler.removeCallbacks(slowDownloadNotice)
        if (::tts.isInitialized) {
            tts.stop()
            tts.shutdown()
        }
        translatorHelper.closeAll()
    }

    private companion object {
        const val KEY_SOURCE = "source_language"
        const val KEY_TARGET = "target_language"
        const val KEY_SCREEN = "screen"
        const val KEY_CARD = "card"
        const val KEY_CURRENT = "current_translation"
        const val SLOW_DOWNLOAD_MILLIS = 10_000L
        const val PLAY_TICK_SECONDS = 10L
    }
}
