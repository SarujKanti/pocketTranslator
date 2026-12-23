package com.skd.dictionary.activity

import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.skd.dictionary.R
import com.skd.dictionary.utils.Account
import com.skd.dictionary.utils.AppSettings
import com.skd.dictionary.utils.Glass
import com.skd.dictionary.utils.Profile
import com.skd.dictionary.utils.SavedTranslations
import com.skd.dictionary.utils.VersionLook
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.roundToInt

/** The settings: theme, pencil thickness, profile, voice and the saved translations, over the menu bar. */
class SettingsActivity : AppCompatActivity() {

    // Very big letters in the phone's settings are held to a size the screens fit
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.skd.dictionary.utils.KidScale.wrap(newBase))
    }

    private lateinit var settings: AppSettings

    /** The open message box, closed with the screen so it can't leak when the phone is turned. */
    private var openDialog: Dialog? = null

    private val themes = listOf(
        Theme(R.id.btnThemeDefault, R.string.theme_default, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM),
        Theme(R.id.btnThemeLight, R.string.theme_light, AppCompatDelegate.MODE_NIGHT_NO),
        Theme(R.id.btnThemeDark, R.string.theme_dark, AppCompatDelegate.MODE_NIGHT_YES)
    )
    private val pencilButtons = intArrayOf(
        R.id.btnPencil1, R.id.btnPencil2, R.id.btnPencil3, R.id.btnPencil4, R.id.btnPencil5
    )

    /** The rows that open: the row, what opens under it, and its arrow. */
    private val sections = listOf(
        Section(R.id.rowTheme, R.id.optionsTheme, R.id.ivThemeChevron),
        Section(R.id.rowPencil, R.id.optionsPencil, R.id.ivPencilChevron),
        Section(R.id.rowProfile, R.id.optionsProfile, R.id.ivProfileChevron)
    )

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@registerForActivityResult
        // A large photo takes a moment to shrink, so it is done away from the screen's thread
        thread {
            val saved = Profile.setPhoto(applicationContext, uri)
            runOnUiThread {
                if (!saved) Toast.makeText(this, R.string.profile_photo_failed, Toast.LENGTH_LONG).show()
                refreshProfile()
            }
        }
    }

    private val login =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) showAccount()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_settings)
        settings = AppSettings(this)
        setUpWindow()
        setUpMenuBar()
        findViewById<View>(R.id.btnSettingsBack).setOnClickListener { finish() }

        sections.forEach { section ->
            findViewById<View>(section.row).setOnClickListener {
                show(section, !findViewById<View>(section.options).isVisible)
            }
        }
        setUpTheme()
        setUpPencil()
        setUpProfile()
        // A card's ripple stays inside its rounded corners
        listOf(R.id.cardAccount, R.id.cardPreferences, R.id.cardClear)
            .forEach { findViewById<View>(it).clipToOutline = true }
        findViewById<View>(R.id.rowVoice).setOnClickListener { openVoiceSettings() }
        findViewById<View>(R.id.rowClearSaved).setOnClickListener { confirmClearSaved() }
        findViewById<View>(R.id.rowParents).setOnClickListener { askGrownUp() }

        // Sections stay as they were when the screen is rebuilt, as after a change of theme
        val open = savedInstanceState?.getIntArray(KEY_OPEN)
        when {
            open != null -> sections.filter { it.row in open }.forEach { show(it, true) }
            intent.getBooleanExtra(EXTRA_OPEN_PROFILE, false) -> show(sections.last(), true)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val open = sections.filter { findViewById<View>(it.options).isVisible }.map { it.row }
        outState.putIntArray(KEY_OPEN, open.toIntArray())
    }

    override fun onResume() {
        super.onResume()
        refreshProfile()
    }

    override fun onDestroy() {
        openDialog?.dismiss()
        openDialog = null
        super.onDestroy()
    }

    override fun finish() {
        super.finish()
        // Settings behaves as one of the tabs, so it goes without sliding away
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    /** The main screen's menu bar, with Settings picked. Another tab goes back to that one. */
    private fun setUpMenuBar() {
        val bar = findViewById<BottomNavigationView>(R.id.bottomNav)
        bar.menu.findItem(R.id.tabTranslate).isVisible = settings.translateTab
        bar.selectedItemId = R.id.tabSettings
        bar.setOnItemSelectedListener { item ->
            if (item.itemId != R.id.tabSettings) {
                setResult(RESULT_OK, Intent().putExtra(EXTRA_TAB, item.itemId))
                finish()
            }
            true
        }
    }

    private fun setUpWindow() {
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
        VersionLook.applyBars(this, header, findViewById(R.id.bottomNav))
        val navContainer = findViewById<View>(R.id.navContainer)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.settingsRoot)) { root, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
            // The title bar's colour runs up behind the status bar.
            header.setPadding(header.paddingLeft, bars.top, header.paddingRight, 0)
            header.updateLayoutParams {
                height = bars.top + resources.getDimensionPixelSize(R.dimen.header_height)
            }
            root.setPadding(bars.left, 0, bars.right, max(bars.bottom, keyboard.bottom))
            // The typing box gets the menu bar's room while the keyboard is up.
            navContainer.isVisible = !insets.isVisible(WindowInsetsCompat.Type.ime())
            WindowInsetsCompat.CONSUMED
        }
    }

    private fun show(section: Section, open: Boolean) {
        findViewById<View>(section.options).isVisible = open
        findViewById<View>(section.chevron).rotation = if (open) 180f else 0f
    }

    private fun setUpTheme() {
        val current = themes.firstOrNull { it.mode == settings.themeMode } ?: themes.first()
        findViewById<TextView>(R.id.tvThemeValue).setText(current.label)
        val group = findViewById<RadioGroup>(R.id.optionsTheme)
        group.check(current.button)
        group.setOnCheckedChangeListener { _, checkedId ->
            val picked = themes.first { it.button == checkedId }
            settings.themeMode = picked.mode
            findViewById<TextView>(R.id.tvThemeValue).setText(picked.label)
            AppCompatDelegate.setDefaultNightMode(picked.mode)
        }
    }

    private fun setUpPencil() {
        val group = findViewById<RadioGroup>(R.id.groupPencil)
        group.check(pencilButtons[settings.pencilThickness - 1])
        group.setOnCheckedChangeListener { _, checkedId ->
            val level = pencilButtons.indexOf(checkedId) + 1
            settings.pencilThickness = level
            showPencil(level)
        }
        showPencil(settings.pencilThickness)
    }

    private fun showPencil(level: Int) {
        findViewById<TextView>(R.id.tvPencilValue).text =
            getString(R.string.pencil_level, level, AppSettings.PENCIL_LEVELS)
        val height = PREVIEW_DP * AppSettings.pencilScale(level) * resources.displayMetrics.density
        findViewById<View>(R.id.viewPencilPreview).updateLayoutParams {
            this.height = height.roundToInt()
        }
    }

    private fun setUpProfile() {
        val name = findViewById<EditText>(R.id.etProfileName)
        val save = {
            Profile.setName(this, name.text.toString())
            name.setText(Profile.name(this).orEmpty())
            name.clearFocus()
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(name.windowToken, 0)
            Toast.makeText(this, R.string.profile_saved, Toast.LENGTH_SHORT).show()
            refreshProfile()
        }
        findViewById<View>(R.id.btnProfileSave).setOnClickListener { save() }
        name.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) save()
            action == EditorInfo.IME_ACTION_DONE
        }
        val choosePhoto = View.OnClickListener {
            pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        findViewById<View>(R.id.btnProfilePhoto).setOnClickListener(choosePhoto)
        findViewById<View>(R.id.ivProfilePhoto).setOnClickListener(choosePhoto)
        showAccount()
    }

    /** The name, and who is signed in with the button to change that. */
    private fun showAccount() {
        findViewById<EditText>(R.id.etProfileName).setText(Profile.name(this).orEmpty())
        val email = Account.email(this)
        findViewById<TextView>(R.id.tvProfileAccount).text =
            if (email != null) getString(R.string.profile_signed_in, email)
            else getString(R.string.profile_signed_out)
        val button = findViewById<Button>(R.id.btnProfileAccount)
        button.setText(if (email != null) R.string.coins_sign_out else R.string.login_google)
        button.isVisible = Account.isSetUp(this)
        button.setOnClickListener {
            if (email != null) {
                Account.signOut(this)
                showAccount()
            } else {
                login.launch(
                    Intent(this, LoginActivity::class.java)
                        .putExtra(LoginActivity.EXTRA_REQUIRED, true)
                        .putExtra(LoginActivity.EXTRA_FOR_PROFILE, true)
                )
            }
        }
        refreshProfile()
    }

    /** Draws the name and picture again, after either has changed. */
    private fun refreshProfile() {
        val density = resources.displayMetrics.density
        findViewById<TextView>(R.id.tvProfileTitle).text =
            Profile.name(this) ?: getString(R.string.profile)
        findViewById<TextView>(R.id.tvProfileValue).text =
            Account.email(this) ?: getString(R.string.profile_signed_out)
        findViewById<ImageView>(R.id.ivProfileRow)
            .setImageDrawable(Profile.avatar(this, (44 * density).toInt()))
        findViewById<ImageView>(R.id.ivProfilePhoto)
            .setImageDrawable(Profile.avatar(this, (84 * density).toInt()))
        Profile.fetchGooglePhoto(this) { if (!isDestroyed) refreshProfile() }
    }

    private fun openVoiceSettings() {
        try {
            startActivity(Intent("com.android.settings.TTS_SETTINGS"))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.voice_settings_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    private fun confirmClearSaved() {
        Glass.alert(this)
            .setTitle(R.string.clear_saved)
            .setMessage(R.string.clear_saved_confirm)
            .setPositiveButton(R.string.delete_all) { _, _ -> SavedTranslations(this).clear() }
            .setNegativeButton(R.string.cancel, null)
            .create().also { Glass.style(it); openDialog?.dismiss(); openDialog = it }.show()
    }

    private class Theme(val button: Int, val label: Int, val mode: Int)

    private class Section(val row: Int, val options: Int, val chevron: Int)

    companion object {
        /** True to arrive with the Profile section already open. */
        const val EXTRA_OPEN_PROFILE = "open_profile"

        /** In the result: the tab of the main screen picked from the menu bar. */
        const val EXTRA_TAB = "tab"
        private const val KEY_OPEN = "open_sections"

        /** Height of the preview line at the middle thickness. */
        private const val PREVIEW_DP = 12f
    }

    /** The parents' report opens after a sum a small child can't do yet. */
    private fun askGrownUp() {
        val a = (6..9).random()
        val b = (6..9).random()
        val answer = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setPadding(48, 24, 48, 24)
        }
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(R.string.parents_gate_title)
            .setMessage(getString(R.string.parents_gate_ask, a, b))
            .setView(answer)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                if (answer.text.toString().trim() == (a * b).toString()) {
                    startActivity(Intent(this, ParentsReportActivity::class.java))
                } else {
                    Toast.makeText(this, R.string.parents_gate_wrong, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
