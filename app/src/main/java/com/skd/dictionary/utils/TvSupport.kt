package com.skd.dictionary.utils

import android.app.Activity
import android.app.Application
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import com.skd.dictionary.BuildConfig
import com.skd.dictionary.R

/**
 * Android TV: there is no touch screen, and the remote's arrows move a focus from one thing to the
 * next. On a TV every button, tile and picture that can be tapped can also be reached with the
 * arrows, and the one in focus grows a little and gets a thick golden ring, so a child can see
 * where they are from the sofa. Phones and tablets are not changed.
 */
object TvSupport {

    fun isTv(context: Context): Boolean {
        // The set-top box app is always on a TV: many Android boxes say they are phones
        if (BuildConfig.STB) return true
        val ui = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        return ui?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    }

    /** Called once by the app: every screen it opens on a TV gets the remote's focus ring. */
    fun install(app: Application) {
        if (!isTv(app)) return
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(activity: Activity) = watch(activity)
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    private fun watch(activity: Activity) {
        val root = activity.window?.decorView ?: return
        if (root.getTag(TAG_WATCHED) == true) return
        root.setTag(TAG_WATCHED, true)
        // Many TVs cut off the edges of the picture (overscan): on a set-top box the screens keep
        // clear of the outer 5% sideways and 3% top and bottom, as Android TV advises
        if (BuildConfig.STB) activity.findViewById<View>(android.R.id.content)?.let { content ->
            val m = content.resources.displayMetrics
            content.setPadding(
                (m.widthPixels * 0.05f).toInt(), (m.heightPixels * 0.03f).toInt(),
                (m.widthPixels * 0.05f).toInt(), (m.heightPixels * 0.03f).toInt(),
            )
        }
        val observer = root.viewTreeObserver
        // Views made in code after the screen opens (game tiles, answers, crayons) are reached too
        observer.addOnGlobalLayoutListener { reachable(root) }
        observer.addOnGlobalFocusChangeListener { old, new ->
            old?.let(::plain)
            new?.let(::ring)
        }
    }

    /** Everything that can be tapped can take the focus, so the remote can reach it. */
    private fun reachable(view: View) {
        if (view.visibility != View.VISIBLE) return
        if (view.isClickable && !view.isFocusable && view.isEnabled) view.isFocusable = true
        if (view is ViewGroup) for (i in 0 until view.childCount) reachable(view.getChildAt(i))
    }

    private fun ring(view: View) {
        if (view is EditText) return
        view.setTag(TAG_SCALE, view.scaleX)
        view.animate().scaleX(view.scaleX * GROW).scaleY(view.scaleY * GROW).setDuration(120).start()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            view.setTag(TAG_FOREGROUND, view.foreground)
            view.foreground = GradientDrawable().apply {
                cornerRadius = 18f * view.resources.displayMetrics.density
                setStroke((4 * view.resources.displayMetrics.density).toInt(), RING)
            }
        }
        view.translationZ = 8f * view.resources.displayMetrics.density
    }

    private fun plain(view: View) {
        if (view is EditText) return
        val scale = view.getTag(TAG_SCALE) as? Float ?: 1f
        view.animate().scaleX(scale).scaleY(scale).setDuration(120).start()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            view.foreground = view.getTag(TAG_FOREGROUND) as? android.graphics.drawable.Drawable
        }
        view.translationZ = 0f
    }

    private const val GROW = 1.08f
    private const val RING = 0xFFFFB300.toInt()
    private val TAG_WATCHED = R.id.tv_watched
    private val TAG_SCALE = R.id.tv_scale
    private val TAG_FOREGROUND = R.id.tv_foreground
}
