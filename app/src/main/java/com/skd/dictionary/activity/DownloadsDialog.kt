package com.skd.dictionary.activity

import android.app.Activity
import android.app.Dialog
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.widget.TextViewCompat
import com.google.android.play.core.assetpacks.AssetPackState
import com.google.android.play.core.assetpacks.model.AssetPackStatus
import com.skd.dictionary.R
import com.skd.dictionary.utils.ContentPacks
import com.skd.dictionary.utils.Glass
import com.skd.dictionary.utils.ReadLanguage
import com.skd.dictionary.utils.ReadingCatalogue

/**
 * Settings' Downloads: each class's stories and rhymes, and Create my story's voice, with how big
 * they are and whether they are on the phone, like Lingokids' My Downloads. A grown-up can
 * download one ahead of a trip or delete one to free space.
 */
class DownloadsDialog(private val activity: Activity) {

    private class Row(val name: String, val label: String, var bytes: Long, val state: TextView, val button: Button)

    private val rows = mutableListOf<Row>()
    private var dialog: Dialog? = null

    private val listener: (AssetPackState) -> Unit = { state ->
        rows.firstOrNull { it.name == state.name() }?.let { row ->
            if (state.totalBytesToDownload() > 0) row.bytes = state.totalBytesToDownload()
            if (state.status() == AssetPackStatus.WAITING_FOR_WIFI ||
                state.status() == AssetPackStatus.REQUIRES_USER_CONFIRMATION
            ) ContentPacks.askIfNeeded(activity, state)
            show(row, state)
        }
    }

    fun show(): Dialog {
        val density = activity.resources.displayMetrics.density
        val pad = (20 * density).toInt()
        val list = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
        }
        list.addView(TextView(activity).apply {
            setText(R.string.downloads_about)
            TextViewCompat.setTextAppearance(this, R.style.TextAppearance_Dictionary_SettingsValue)
            setPadding(0, 0, 0, pad / 2)
        })
        val packs = ContentPacks.all(activity).map {
            Triple(it.name, "${ReadLanguage.nameOf(it.language)} · ${className(it.level)}", it.bytes)
        } + Triple(ContentPacks.VOICE, activity.getString(R.string.downloads_voice), 0L)
        for ((name, label, bytes) in packs) list.addView(row(name, label, bytes))

        ContentPacks.addListener(activity, listener)
        ContentPacks.states(activity, rows.map { it.name }) { states ->
            for (row in rows) {
                val state = states[row.name]
                if (state != null && state.totalBytesToDownload() > 0) row.bytes = state.totalBytesToDownload()
                show(row, state)
            }
        }
        rows.forEach { show(it, null) }

        return Glass.alert(activity)
            .setTitle(R.string.downloads_title)
            .setView(ScrollView(activity).apply { addView(list) })
            .setPositiveButton(R.string.downloads_close, null)
            .setOnDismissListener { ContentPacks.removeListener(listener) }
            .create()
            .also { Glass.style(it); dialog = it; it.show() }
    }

    fun dismiss() = dialog?.dismiss()

    private fun row(name: String, label: String, bytes: Long): View {
        val density = activity.resources.displayMetrics.density
        val line = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (6 * density).toInt(), 0, (6 * density).toInt())
        }
        val words = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        words.addView(TextView(activity).apply {
            text = label
            TextViewCompat.setTextAppearance(this, R.style.TextAppearance_Dictionary_SettingsTitle)
        })
        val state = TextView(activity).apply {
            TextViewCompat.setTextAppearance(this, R.style.TextAppearance_Dictionary_SettingsValue)
        }
        words.addView(state)
        line.addView(words, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val button = Button(activity, null, 0, com.google.android.material.R.style.Widget_Material3_Button_TextButton)
        line.addView(button)
        rows += Row(name, label, bytes, state, button)
        return line
    }

    /** Shows [row] as on the phone, downloading, or not downloaded yet. */
    private fun show(row: Row, state: AssetPackState?) {
        val size = if (row.bytes > 0) ContentPacks.megabytes(row.bytes) else ""
        val status = state?.status()
        when {
            state != null && (status == AssetPackStatus.DOWNLOADING || status == AssetPackStatus.TRANSFERRING ||
                status == AssetPackStatus.PENDING) -> {
                val total = state.totalBytesToDownload().coerceAtLeast(1)
                val percent = (state.bytesDownloaded() * 100 / total).toInt().coerceIn(0, 100)
                row.state.text = activity.getString(R.string.downloads_progress, percent)
                row.button.visibility = View.INVISIBLE
            }
            // A preview APK carries every pack inside: nothing to download or delete
            ContentPacks.inApp(activity, marker(row.name)) -> {
                row.state.setText(R.string.downloads_in_app)
                row.button.visibility = View.GONE
            }
            ContentPacks.isReady(activity, row.name) -> {
                row.state.text = activity.getString(R.string.downloads_on_phone, size)
                row.button.visibility = View.VISIBLE
                row.button.setText(R.string.downloads_delete)
                row.button.setOnClickListener {
                    row.button.isEnabled = false
                    ContentPacks.remove(activity, row.name) {
                        row.button.isEnabled = true
                        show(row, null)
                    }
                }
            }
            else -> {
                row.state.text = activity.getString(R.string.downloads_not_yet, size)
                row.button.visibility = View.VISIBLE
                row.button.setText(R.string.downloads_get)
                row.button.setOnClickListener {
                    row.state.text = activity.getString(R.string.downloads_progress, 0)
                    row.button.visibility = View.INVISIBLE
                    ContentPacks.download(activity, listOf(row.name)) {
                        android.widget.Toast.makeText(activity, R.string.pack_failed, android.widget.Toast.LENGTH_LONG).show()
                        show(row, null)
                    }
                }
            }
        }
    }

    private fun marker(name: String) = if (name == ContentPacks.VOICE) ContentPacks.VOICE_FILE else "read/packs/$name"

    /** "Nursery", "LKG", "Class 1"… for a class key. */
    private fun className(level: String) =
        ReadingCatalogue.groups.firstOrNull { it.key == level }?.name ?: level
}
