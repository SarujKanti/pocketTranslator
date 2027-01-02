package com.skd.dictionary.utils

import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.install.model.UpdateAvailability
import com.skd.dictionary.R

/**
 * Says so when Google Play has a newer version of the app, with a button to the app's Play page.
 * Only a copy installed from Google Play can ask; any other gets an error from Play, which is
 * ignored. Make it in onCreate.
 */
class AppUpdates(
    private val activity: ComponentActivity,
    private val manager: AppUpdateManager = AppUpdateManagerFactory.create(activity)
) : DefaultLifecycleObserver {

    private var message: Dialog? = null

    init {
        activity.lifecycle.addObserver(this)
    }

    override fun onResume(owner: LifecycleOwner) {
        manager.appUpdateInfo
            .addOnSuccessListener { info ->
                // The answer can arrive after the screen has been left
                if (!activity.isFinishing && !activity.isDestroyed &&
                    shouldTell(info.updateAvailability(), answeredThisRun)
                ) tell()
            }
            .addOnFailureListener { Log.i(TAG, "No update check: ${it.message}") }
    }

    override fun onDestroy(owner: LifecycleOwner) {
        message?.dismiss()
        message = null
    }

    private fun tell() {
        if (message?.isShowing == true) return
        message = Glass.alert(activity)
            .setTitle(R.string.update_title)
            .setMessage(R.string.update_message)
            .setPositiveButton(R.string.update_now) { _, _ ->
                answeredThisRun = true
                GrownUp.ask(activity) { openPlayPage() }
            }
            .setNegativeButton(R.string.update_later) { _, _ -> answeredThisRun = true }
            .setOnCancelListener { answeredThisRun = true }
            .create().also { Glass.style(it); it.show() }
    }

    private fun openPlayPage() {
        // A preview build has its own ID; the Play page is the released app's
        val id = activity.packageName.removeSuffix(".preview")
        try {
            open("market://details?id=$id")
        } catch (e: ActivityNotFoundException) {
            try {
                open("https://play.google.com/store/apps/details?id=$id")
            } catch (none: ActivityNotFoundException) {
                Log.w(TAG, "Nothing can open the Play page", none)
            }
        }
    }

    private fun open(address: String) {
        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)))
    }

    companion object {
        private const val TAG = "AppUpdates"

        /** Once answered, the message stays away until the app is started again. */
        private var answeredThisRun = false

        fun shouldTell(availability: Int, answered: Boolean): Boolean =
            availability == UpdateAvailability.UPDATE_AVAILABLE && !answered
    }
}
