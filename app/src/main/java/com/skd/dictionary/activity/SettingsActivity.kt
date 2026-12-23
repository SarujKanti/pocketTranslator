package com.skd.dictionary.activity

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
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
import com.skd.dictionary.utils.Profile
import com.skd.dictionary.utils.SavedTranslations
import com.skd.dictionary.utils.VersionLook
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.core.graphics.drawable.toBitmap
import com.skd.dictionary.ui.SettingsActions
import com.skd.dictionary.ui.SettingsScreen
import com.skd.dictionary.ui.SettingsState
import com.skd.dictionary.ui.WordbloomTheme
import kotlin.concurrent.thread
import kotlin.math.max

/** The settings: theme, pencil thickness, profile, voice and the saved translations, over the menu bar. */
class SettingsActivity : AppCompatActivity() {

    private lateinit var settings: AppSettings

    private val themeModes = listOf(
        AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
        AppCompatDelegate.MODE_NIGHT_NO,
        AppCompatDelegate.MODE_NIGHT_YES,
    )

    /** What Compose draws; set again whenever something on the screen changes. */
    private var state by mutableStateOf<SettingsState?>(null)

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@registerForActivityResult
        // A large photo takes a moment to shrink, so it is done away from the screen's thread
        thread {
            val saved = Profile.setPhoto(applicationContext, uri)
            runOnUiThread {
                if (!saved) Toast.makeText(this, R.string.profile_photo_failed, Toast.LENGTH_LONG).show()
                refresh()
            }
        }
    }

    private val login =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) refresh()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_settings)
        settings = AppSettings(this)
        setUpWindow()
        setUpMenuBar()
        findViewById<View>(R.id.btnSettingsBack).setOnClickListener { finish() }
        val openProfile = savedInstanceState == null && intent.getBooleanExtra(EXTRA_OPEN_PROFILE, false)
        refresh(openProfile)
        val actions = SettingsActions(
            onParents = { askGrownUp() },
            onTheme = { i ->
                settings.themeMode = themeModes[i]
                refresh()
                AppCompatDelegate.setDefaultNightMode(themeModes[i])
            },
            onPencil = { level ->
                settings.pencilThickness = level
                refresh()
            },
            onSaveName = { name ->
                Profile.setName(this, name)
                currentFocus?.let { getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0) }
                Toast.makeText(this, R.string.profile_saved, Toast.LENGTH_SHORT).show()
                refresh()
            },
            onPhoto = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            onAccount = {
                if (Account.email(this) != null) {
                    Account.signOut(this)
                    refresh()
                } else {
                    login.launch(
                        Intent(this, LoginActivity::class.java)
                            .putExtra(LoginActivity.EXTRA_REQUIRED, true)
                            .putExtra(LoginActivity.EXTRA_FOR_PROFILE, true)
                    )
                }
            },
            onVoice = { openVoiceSettings() },
            onClearSaved = { SavedTranslations(this).clear() },
        )
        findViewById<ComposeView>(R.id.settingsContent).setContent {
            WordbloomTheme { state?.let { SettingsScreen(it, actions) } }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun finish() {
        super.finish()
        // Settings behaves as one of the tabs, so it goes without sliding away
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    /** Reads the settings and the profile again, and draws them. */
    private fun refresh(openProfile: Boolean = state?.openProfile ?: false) {
        val density = resources.displayMetrics.density
        val email = Account.email(this)
        state = SettingsState(
            theme = themeModes.indexOf(settings.themeMode).coerceAtLeast(0),
            pencil = settings.pencilThickness,
            pencilLevels = AppSettings.PENCIL_LEVELS,
            pencilScale = { AppSettings.pencilScale(it) },
            name = Profile.name(this).orEmpty(),
            title = Profile.name(this) ?: getString(R.string.profile),
            accountLine = if (email != null) getString(R.string.profile_signed_in, email) else getString(R.string.profile_signed_out),
            signedIn = email != null,
            canSignIn = Account.isSetUp(this),
            rowPicture = (44 * density).toInt().let { Profile.avatar(this, it).toBitmap(it, it).asImageBitmap() },
            bigPicture = (84 * density).toInt().let { Profile.avatar(this, it).toBitmap(it, it).asImageBitmap() },
            openProfile = openProfile,
        )
        Profile.fetchGooglePhoto(this) { if (!isDestroyed) refresh() }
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

    private fun openVoiceSettings() {
        try {
            startActivity(Intent("com.android.settings.TTS_SETTINGS"))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.voice_settings_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        /** True to arrive with the Profile section already open. */
        const val EXTRA_OPEN_PROFILE = "open_profile"

        /** In the result: the tab of the main screen picked from the menu bar. */
        const val EXTRA_TAB = "tab"
    }

    /** The parents' report opens after a sum a small child can't do yet. */
    private fun askGrownUp() {
        val a = (6..9).random()
        val b = (6..9).random()
        val answer = android.widget.EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setPadding(48, 24, 48, 24)
        }
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(R.string.parents_gate_title)
            .setMessage(getString(R.string.parents_gate_ask, a, b))
            .setView(answer)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                if (answer.text.toString().trim() == (a * b).toString()) {
                    startActivity(android.content.Intent(this, ParentsReportActivity::class.java))
                } else {
                    android.widget.Toast.makeText(this, R.string.parents_gate_wrong, android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
