package com.skd.dictionary.fragment

import android.app.Activity
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.NestedScrollView
import androidx.drawerlayout.widget.DrawerLayout
import androidx.fragment.app.Fragment
import com.skd.dictionary.R
import com.skd.dictionary.activity.LoginActivity
import com.skd.dictionary.utils.Account
import com.skd.dictionary.utils.AppSettings
import com.skd.dictionary.utils.Glass
import com.skd.dictionary.utils.GrownUp
import com.skd.dictionary.utils.Profile
import com.skd.dictionary.utils.ScreenTime
import com.skd.dictionary.utils.SavedTranslations
import com.skd.dictionary.utils.VersionLook
import kotlin.concurrent.thread
import kotlin.math.roundToInt

/** The settings: theme, pencil thickness, profile, voice and the saved translations, in the drawer. */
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

    /** The rows that open: the row, what opens under it, and its arrow. */
    private val sections = listOf(
        Section(R.id.rowTheme, R.id.optionsTheme, R.id.ivThemeChevron),
        Section(R.id.rowPencil, R.id.optionsPencil, R.id.ivPencilChevron),
        Section(R.id.rowPlayTime, R.id.optionsPlayTime, R.id.ivPlayTimeChevron),
        Section(R.id.rowAbout, R.id.optionsAbout, R.id.ivAboutChevron),
        Section(R.id.rowProfile, R.id.optionsProfile, R.id.ivProfileChevron)
    )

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
        VersionLook.applyBars(requireActivity(), find(R.id.settingsHeader))
        find<View>(R.id.btnSettingsBack).setOnClickListener {
            requireActivity().findViewById<DrawerLayout>(R.id.drawer).closeDrawers()
        }

        sections.forEach { section ->
            find<View>(section.row).setOnClickListener {
                show(section, !find<View>(section.options).isVisible)
            }
        }
        setUpTheme()
        setUpPencil()
        setUpPlayTime()
        setUpProfile()
        // A card's ripple stays inside its rounded corners
        listOf(R.id.cardAccount, R.id.cardPreferences, R.id.cardAbout, R.id.cardClear)
            .forEach { find<View>(it).clipToOutline = true }
        find<View>(R.id.rowVoice).setOnClickListener { askGrownUp { openVoiceSettings() } }
        showVersion()
        find<View>(R.id.rowPrivacy).setOnClickListener { askGrownUp { openPrivacyPolicy() } }
        find<View>(R.id.rowClearSaved).setOnClickListener { confirmClearSaved() }

        // Sections stay as they were when the screen is rebuilt, as after a change of theme
        val open = savedInstanceState?.getIntArray(KEY_OPEN)
        if (open != null) sections.filter { it.row in open }.forEach { show(it, true) }
    }

    private fun <T : View> find(id: Int): T = requireView().findViewById(id)

    /**
     * Called as the drawer is about to open: it starts at the top with everything folded away, or
     * with the Profile section open when the profile's picture was tapped.
     */
    fun prepare(openProfile: Boolean) {
        if (view == null) return
        sections.forEach { show(it, false) }
        if (openProfile) show(sections.last(), true)
        find<NestedScrollView>(R.id.settingsScroll).scrollTo(0, 0)
        // Signing in may have happened elsewhere since it was last open
        showAccount()
    }

    /** Puts the keyboard away as the drawer closes. */
    fun closed() {
        val name = view?.findViewById<EditText>(R.id.etProfileName) ?: return
        name.clearFocus()
        requireContext().getSystemService(InputMethodManager::class.java)
            .hideSoftInputFromWindow(name.windowToken, 0)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val view = view ?: return
        val open = sections.filter { view.findViewById<View>(it.options).isVisible }.map { it.row }
        outState.putIntArray(KEY_OPEN, open.toIntArray())
    }

    override fun onResume() {
        super.onResume()
        refreshProfile()
    }

    override fun onDestroyView() {
        openDialog?.dismiss()
        openDialog = null
        super.onDestroyView()
    }

    private fun show(section: Section, open: Boolean) {
        find<View>(section.options).isVisible = open
        find<View>(section.chevron).rotation = if (open) 180f else 0f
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
        val group = find<RadioGroup>(R.id.optionsPlayTime)
        group.check(playButtons[ScreenTime.CHOICES.indexOf(settings.playMinutes).coerceAtLeast(0)])
        group.setOnCheckedChangeListener { _, checkedId ->
            settings.playMinutes = ScreenTime.CHOICES[playButtons.indexOf(checkedId)]
            showPlayTime()
        }
        showPlayTime()
    }

    private fun showPlayTime() {
        find<TextView>(R.id.tvPlayTimeValue).text = settings.playMinutes.let {
            if (it == 0) getString(R.string.play_time_off) else getString(R.string.play_time_minutes, it)
        }
    }

    private fun setUpPencil() {
        val group = find<RadioGroup>(R.id.groupPencil)
        group.check(pencilButtons[settings.pencilThickness - 1])
        group.setOnCheckedChangeListener { _, checkedId ->
            val level = pencilButtons.indexOf(checkedId) + 1
            settings.pencilThickness = level
            showPencil(level)
        }
        showPencil(settings.pencilThickness)
    }

    private fun showPencil(level: Int) {
        find<TextView>(R.id.tvPencilValue).text =
            getString(R.string.pencil_level, level, AppSettings.PENCIL_LEVELS)
        val height = PREVIEW_DP * AppSettings.pencilScale(level) * resources.displayMetrics.density
        find<View>(R.id.viewPencilPreview).updateLayoutParams {
            this.height = height.roundToInt()
        }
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
     * Signed in: the picture and name to change, and Log out at the bottom. Signed out: neither,
     * only the Sign in button.
     */
    private fun showAccount() {
        val signedIn = Account.isSignedIn(requireContext())
        find<EditText>(R.id.etProfileName).setText(Profile.name(requireContext()).orEmpty())
        listOf(R.id.ivProfilePhoto, R.id.btnProfilePhoto, R.id.etProfileName, R.id.btnProfileSave)
            .forEach { find<View>(it).isVisible = signedIn }
        find<View>(R.id.btnProfileAccount).isVisible = !signedIn && Account.isSetUp(requireContext())
        find<View>(R.id.btnLogout).isVisible = signedIn
        find<View>(R.id.btnDeleteAccount).apply {
            isVisible = signedIn
            isEnabled = true
        }
        refreshProfile()
    }

    /** Draws the name and picture again, after either has changed. */
    private fun refreshProfile() {
        val density = resources.displayMetrics.density
        find<TextView>(R.id.tvProfileTitle).text =
            Profile.name(requireContext()) ?: getString(R.string.profile)
        find<TextView>(R.id.tvProfileValue).text =
            Account.email(requireContext()) ?: getString(R.string.sign_in)
        find<ImageView>(R.id.ivProfileRow)
            .setImageDrawable(Profile.avatar(requireContext(), (44 * density).toInt()))
        find<ImageView>(R.id.ivProfilePhoto)
            .setImageDrawable(Profile.avatar(requireContext(), (84 * density).toInt()))
        Profile.fetchGooglePhoto(requireContext()) { if (view != null) refreshProfile() }
    }

    private fun showVersion() {
        val context = requireContext()
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        find<TextView>(R.id.tvAboutValue).text = getString(R.string.about_version, version.orEmpty())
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
            .setPositiveButton(R.string.delete_all) { _, _ -> SavedTranslations(requireContext()).clear() }
            .setNegativeButton(R.string.cancel, null)
            .create().also { Glass.style(it); openDialog?.dismiss(); openDialog = it }.show()
    }

    private class Theme(val button: Int, val label: Int, val mode: Int)

    private class Section(val row: Int, val options: Int, val chevron: Int)

    companion object {
        private const val KEY_OPEN = "open_sections"

        /** Height of the preview line at the middle thickness. */
        private const val PREVIEW_DP = 12f
    }
}
