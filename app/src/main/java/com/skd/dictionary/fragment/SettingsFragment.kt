package com.skd.dictionary.fragment

import android.app.Activity
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import com.skd.dictionary.R
import com.skd.dictionary.activity.LoginActivity
import com.skd.dictionary.utils.Account
import com.skd.dictionary.utils.AppSettings
import com.skd.dictionary.utils.Brand
import com.skd.dictionary.utils.Coins
import com.skd.dictionary.utils.Glass
import com.skd.dictionary.utils.GrownUp
import com.skd.dictionary.utils.Profile
import com.skd.dictionary.utils.ScreenTime
import com.skd.dictionary.utils.SavedTranslations
import com.skd.dictionary.utils.Stars
import com.skd.dictionary.view.DialDrawable
import com.skd.dictionary.view.SquiggleDrawable
import java.util.Locale
import kotlin.concurrent.thread

/** The drawer: the profile first, then the settings, then the app's own details. */
class SettingsFragment : Fragment() {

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

    private val playButtons = intArrayOf(
        R.id.btnPlayOff, R.id.btnPlay15, R.id.btnPlay30, R.id.btnPlay45, R.id.btnPlay60
    )

    private val panels = mapOf(
        R.id.tabProfile to R.id.panelProfile,
        R.id.tabSettings to R.id.panelPlay,
        R.id.tabAbout to R.id.panelAbout
    )

    private lateinit var dial: DialDrawable
    private lateinit var squiggle: SquiggleDrawable

    /** Speaks the sample of the voice; made the first time it is asked for. */
    private var voice: TextToSpeech? = null
    private var voiceReady = false

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@registerForActivityResult
        // A large photo takes a moment to shrink, so it is done away from the screen's thread
        val context = requireContext().applicationContext
        thread {
            val saved = Profile.setPhoto(context, uri)
            activity?.runOnUiThread {
                if (!saved) Toast.makeText(context, R.string.profile_photo_failed, Toast.LENGTH_LONG).show()
                if (view != null) refreshProfile()
            }
        }
    }

    private val login =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK && view != null) showAccount()
        }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.drawer_settings, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        settings = AppSettings(requireContext())
        find<RadioGroup>(R.id.settingsTabs).setOnCheckedChangeListener { _, tab -> showTab(tab) }
        setUpTheme()
        setUpPencil()
        setUpPlayTime()
        setUpProfile()
        // A card's ripple stays inside its rounded corners
        listOf(R.id.cardAbout, R.id.cardClear).forEach { find<View>(it).clipToOutline = true }
        find<View>(R.id.btnVoiceTry).setOnClickListener { hearVoice() }
        find<View>(R.id.rowVoice).setOnClickListener { askGrownUp { openVoiceSettings() } }
        showAbout()
        showSaved()
        find<View>(R.id.rowPrivacy).setOnClickListener { askGrownUp { openPrivacyPolicy() } }
        find<View>(R.id.rowClearSaved).setOnClickListener { confirmClearSaved() }
    }

    override fun onViewStateRestored(savedInstanceState: Bundle?) {
        super.onViewStateRestored(savedInstanceState)
        // The tab stays as it was when the screen is rebuilt, as after a change of theme
        showTab(find<RadioGroup>(R.id.settingsTabs).checkedRadioButtonId)
    }

    private fun <T : View> find(id: Int): T = requireView().findViewById(id)

    /** Called as the drawer is about to open: it always opens on the Profile tab, at the top. */
    fun prepare() {
        if (view == null) return
        find<RadioGroup>(R.id.settingsTabs).check(R.id.tabProfile)
        showTab(R.id.tabProfile)
        // Signing in, earning or saving may have happened since it was last open
        showAccount()
        showSaved()
    }

    /** Puts the keyboard away and stops the voice as the drawer closes. */
    fun closed() {
        voice?.stop()
        val name = view?.findViewById<EditText>(R.id.etProfileName) ?: return
        name.clearFocus()
        requireContext().getSystemService(InputMethodManager::class.java)
            .hideSoftInputFromWindow(name.windowToken, 0)
    }

    private fun showTab(tab: Int) {
        panels.forEach { (button, panel) -> find<View>(panel).isVisible = button == tab }
        find<NestedScrollView>(R.id.settingsScroll).scrollTo(0, 0)
        showLogout()
    }

    private fun showLogout() {
        find<View>(R.id.btnLogout).isVisible = Account.isSignedIn(requireContext()) &&
            find<RadioGroup>(R.id.settingsTabs).checkedRadioButtonId == R.id.tabProfile
    }

    override fun onResume() {
        super.onResume()
        refreshProfile()
    }

    override fun onDestroyView() {
        openDialog?.dismiss()
        openDialog = null
        voice?.shutdown()
        voice = null
        voiceReady = false
        super.onDestroyView()
    }

    private fun setUpTheme() {
        val current = themes.firstOrNull { it.mode == settings.themeMode } ?: themes.first()
        find<TextView>(R.id.tvThemeValue).setText(current.label)
        val group = find<RadioGroup>(R.id.optionsTheme)
        group.check(current.button)
        group.setOnCheckedChangeListener { _, checkedId ->
            val picked = themes.first { it.button == checkedId }
            settings.themeMode = picked.mode
            find<TextView>(R.id.tvThemeValue).setText(picked.label)
            AppCompatDelegate.setDefaultNightMode(picked.mode)
        }
    }

    private fun setUpPlayTime() {
        dial = DialDrawable(resources.displayMetrics.density, colour(R.color.bg_soft_button), colour(R.color.primary))
        find<View>(R.id.tvPlayDial).background = dial
        val group = find<RadioGroup>(R.id.optionsPlayTime)
        group.check(playButtons[ScreenTime.CHOICES.indexOf(settings.playMinutes).coerceAtLeast(0)])
        group.setOnCheckedChangeListener { _, checkedId ->
            settings.playMinutes = ScreenTime.CHOICES[playButtons.indexOf(checkedId)]
            showPlayTime()
        }
        showPlayTime()
    }

    private fun showPlayTime() {
        val minutes = settings.playMinutes
        find<TextView>(R.id.tvPlayTimeValue).text =
            if (minutes == 0) getString(R.string.play_time_off) else getString(R.string.play_time_minutes, minutes)
        find<TextView>(R.id.tvPlayDial).text = if (minutes == 0) "∞" else minutes.toString()
        dial.share = if (minutes == 0) 1f else minutes / ScreenTime.CHOICES.last().toFloat()
    }

    private fun setUpPencil() {
        val context = requireContext()
        squiggle = SquiggleDrawable(resources.displayMetrics.density, colour(R.color.primary))
        find<View>(R.id.viewPencilPreview).background = squiggle
        pencilButtons.forEachIndexed { index, id ->
            find<RadioButton>(id).background = pencilDot(index + 1)
        }
        val group = find<RadioGroup>(R.id.groupPencil)
        group.check(pencilButtons[AppSettings(context).pencilThickness - 1])
        group.setOnCheckedChangeListener { _, checkedId ->
            val level = pencilButtons.indexOf(checkedId) + 1
            settings.pencilThickness = level
            showPencil(level)
        }
        showPencil(settings.pencilThickness)
    }

    /** A dot that grows with the level, ringed when it is the one chosen. */
    private fun pencilDot(level: Int): StateListDrawable {
        val density = resources.displayMetrics.density
        fun circle(fill: Int, edge: Int? = null) = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fill)
            if (edge != null) setStroke((2 * density).toInt(), edge)
        }
        fun dot(colour: Int, ringed: Boolean): LayerDrawable {
            val ring = if (ringed) circle(colour(R.color.primary_container), colour(R.color.primary)) else circle(Color.TRANSPARENT)
            return LayerDrawable(arrayOf(ring, circle(colour))).apply {
                val ringSize = (42 * density).toInt()
                val dotSize = ((8 + 5 * level) * density).toInt()
                setLayerSize(0, ringSize, ringSize)
                setLayerSize(1, dotSize, dotSize)
                setLayerGravity(0, android.view.Gravity.CENTER)
                setLayerGravity(1, android.view.Gravity.CENTER)
            }
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_checked), dot(colour(R.color.primary), true))
            addState(intArrayOf(), dot(colour(R.color.guide_line), false))
        }
    }

    private fun colour(id: Int) = ContextCompat.getColor(requireContext(), id)

    private fun showPencil(level: Int) {
        find<TextView>(R.id.tvPencilValue).text =
            getString(R.string.pencil_level, level, AppSettings.PENCIL_LEVELS)
        squiggle.thicknessDp = PREVIEW_DP * AppSettings.pencilScale(level)
    }

    private fun setUpProfile() {
        val name = find<EditText>(R.id.etProfileName)
        val save = {
            Profile.setName(requireContext(), name.text.toString())
            name.setText(Profile.name(requireContext()).orEmpty())
            name.clearFocus()
            requireContext().getSystemService(InputMethodManager::class.java)
                .hideSoftInputFromWindow(name.windowToken, 0)
            Toast.makeText(requireContext(), R.string.profile_saved, Toast.LENGTH_SHORT).show()
            refreshProfile()
        }
        find<View>(R.id.btnProfileSave).setOnClickListener { save() }
        name.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) save()
            action == EditorInfo.IME_ACTION_DONE
        }
        val choosePhoto = View.OnClickListener {
            pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        find<View>(R.id.btnProfilePhoto).setOnClickListener(choosePhoto)
        find<View>(R.id.ivProfilePhoto).setOnClickListener(choosePhoto)
        find<View>(R.id.btnProfileAccount).setOnClickListener {
            login.launch(
                Intent(requireContext(), LoginActivity::class.java)
                    .putExtra(LoginActivity.EXTRA_REQUIRED, true)
                    .putExtra(LoginActivity.EXTRA_FOR_PROFILE, true)
            )
        }
        find<View>(R.id.btnLogout).setOnClickListener {
            Account.signOut(requireContext())
            showAccount()
        }
        find<View>(R.id.btnDeleteAccount).setOnClickListener { askGrownUp { confirmDeleteAccount() } }
        showAccount()
    }

    /**
     * Signed in: the picture and name to change, and Log out at the bottom. Signed out: a plain
     * picture and the Sign in card.
     */
    private fun showAccount() {
        val signedIn = Account.isSignedIn(requireContext())
        find<EditText>(R.id.etProfileName).setText(Profile.name(requireContext()).orEmpty())
        find<View>(R.id.btnProfilePhoto).isVisible = signedIn
        find<View>(R.id.ivProfilePhoto).isClickable = signedIn
        find<View>(R.id.cardName).isVisible = signedIn
        find<View>(R.id.cardSignIn).isVisible = !signedIn && Account.isSetUp(requireContext())
        showLogout()
        find<View>(R.id.btnDeleteAccount).apply {
            isVisible = signedIn
            isEnabled = true
        }
        refreshProfile()
    }

    /** Draws the name, picture and what has been earned again, after any of them has changed. */
    private fun refreshProfile() {
        val context = requireContext()
        find<TextView>(R.id.tvProfileTitle).text = Profile.name(context) ?: getString(R.string.profile_guest)
        find<TextView>(R.id.tvProfileValue).text =
            Account.email(context) ?: getString(R.string.profile_signed_out)
        find<ImageView>(R.id.ivProfilePhoto)
            .setImageDrawable(Profile.avatar(context, (96 * resources.displayMetrics.density).toInt()))
        val stars = Stars.total(context)
        val left = Stars.PER_BADGE - stars % Stars.PER_BADGE
        find<TextView>(R.id.tvStatCoins).text = Coins.get(context).balance.toString()
        find<TextView>(R.id.tvStatStars).text = stars.toString()
        find<TextView>(R.id.tvStatBadges).text = (stars / Stars.PER_BADGE).toString()
        find<TextView>(R.id.tvBadgeNext).text = resources.getQuantityString(R.plurals.stars_to_badge, left, left)
        find<ProgressBar>(R.id.progressBadge).apply {
            max = Stars.PER_BADGE
            progress = stars % Stars.PER_BADGE
        }
        Profile.fetchGooglePhoto(context) { if (view != null) refreshProfile() }
    }

    private fun showAbout() {
        val context = requireContext()
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        find<TextView>(R.id.tvAboutName).text = Brand.name(context)
        find<TextView>(R.id.tvAboutValue).text = getString(R.string.about_version, version.orEmpty())
    }

    private fun showSaved() {
        val count = SavedTranslations(requireContext()).all().size
        find<TextView>(R.id.tvSavedCount).text = resources.getQuantityString(R.plurals.saved_count, count, count)
    }

    /** Says a line in the voice the app speaks with, so a change of voice can be heard. */
    private fun hearVoice() {
        val ready = voice
        if (ready != null) {
            if (voiceReady) say(ready)
            return
        }
        voice = TextToSpeech(requireContext().applicationContext) { status ->
            view?.post {
                if (status == TextToSpeech.SUCCESS) {
                    voiceReady = true
                    voice?.let(::say)
                } else if (view != null) {
                    Toast.makeText(requireContext(), R.string.voice_settings_unavailable, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun say(engine: TextToSpeech) {
        engine.language = Locale("en", "IN")
        engine.speak(getString(R.string.voice_sample), TextToSpeech.QUEUE_FLUSH, null, "sample")
    }

    private fun openPrivacyPolicy() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.privacy_policy_url))))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(requireContext(), R.string.no_browser, Toast.LENGTH_SHORT).show()
        }
    }

    private fun openVoiceSettings() {
        try {
            startActivity(Intent("com.android.settings.TTS_SETTINGS"))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(requireContext(), R.string.voice_settings_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    /** Runs [then] once a grown-up has answered the sum. */
    private fun askGrownUp(then: () -> Unit) {
        openDialog?.dismiss()
        openDialog = GrownUp.ask(requireContext()) { if (view != null) then() }
    }

    private fun confirmDeleteAccount() {
        Glass.alert(requireContext())
            .setTitle(R.string.delete_account)
            .setMessage(R.string.delete_account_confirm)
            .setPositiveButton(R.string.delete_account_yes) { _, _ -> deleteAccount() }
            .setNegativeButton(R.string.cancel, null)
            .create().also { Glass.style(it); openDialog?.dismiss(); openDialog = it }.show()
    }

    private fun deleteAccount() {
        val context = requireContext().applicationContext
        val button = find<View>(R.id.btnDeleteAccount)
        button.isEnabled = false
        Account.delete(requireActivity()) { result ->
            val message = when (result) {
                Account.Deletion.DELETED -> R.string.delete_account_done
                Account.Deletion.WRONG_ACCOUNT -> R.string.delete_account_wrong
                Account.Deletion.FAILED -> R.string.delete_account_failed
                Account.Deletion.CANCELLED -> null
            }
            if (message != null) Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            if (view != null) showAccount()
        }
    }

    private fun confirmClearSaved() {
        Glass.alert(requireContext())
            .setTitle(R.string.clear_saved)
            .setMessage(R.string.clear_saved_confirm)
            .setPositiveButton(R.string.delete_all) { _, _ ->
                SavedTranslations(requireContext()).clear()
                showSaved()
            }
            .setNegativeButton(R.string.cancel, null)
            .create().also { Glass.style(it); openDialog?.dismiss(); openDialog = it }.show()
    }

    private class Theme(val button: Int, val label: Int, val mode: Int)

    companion object {
        /** Height of the preview line at the middle thickness. */
        private const val PREVIEW_DP = 12f
    }
}
