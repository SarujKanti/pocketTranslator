package com.skd.dictionary.ui

import android.app.Dialog
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * Compose in a message box or sheet looks for its owners on the dialog's own window, not on the
 * screen behind it, so [screen]'s owners are put there before the dialog shows. Compose in it is
 * let go when the dialog closes, as its views leave the window.
 */
fun <T> Dialog.letComposeIn(screen: T) where T : LifecycleOwner, T : SavedStateRegistryOwner {
    val decor = window?.decorView ?: return
    decor.setViewTreeLifecycleOwner(screen)
    decor.setViewTreeSavedStateRegistryOwner(screen)
}
