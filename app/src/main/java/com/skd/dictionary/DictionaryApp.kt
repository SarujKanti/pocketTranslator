package com.skd.dictionary

import android.app.Activity
import android.app.Application
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Bundle
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.emoji2.bundled.BundledEmojiCompatConfig
import androidx.emoji2.text.EmojiCompat
import com.skd.dictionary.utils.AppSettings
import com.skd.dictionary.utils.TvSupport

class DictionaryApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // Before any screen is created, so none of them is first drawn in the wrong theme.
        AppCompatDelegate.setDefaultNightMode(AppSettings(this).themeMode)
        // Android 7 to 11 lack newer emoji (coin, superhero, kite, mango...) and would show
        // empty boxes; this draws them from a font kept in the app. Newer Android is untouched.
        // Android 12 and newer have them all, so there the font is never loaded (less memory, faster start).
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.R) {
            EmojiCompat.init(BundledEmojiCompatConfig(this).setReplaceAll(false))
        }
        // On Android TV the remote reaches everything that can be tapped, with a ring on the one in focus
        TvSupport.install(this)
        holdPhonesUpright()
    }

    /** Phones stay upright; tablets and TVs turn as they like. */
    private fun holdPhonesUpright() {
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, state: Bundle?) {
                val screen = activity.resources.configuration
                val television = screen.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION
                // Only the app's own screens: a see-through one from a library may not be turned
                if (screen.smallestScreenWidthDp < 600 && !television && activity.javaClass.name.startsWith("com.skd.")) {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
            }

            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}
