package com.skd.dictionary.utils

import android.app.Activity
import android.app.Dialog
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.TextView
import com.skd.dictionary.R

/**
 * The "time for a rest" screen. It covers the app and Back does not close it. A grown-up gets more
 * time by holding the button down, which a little child's quick tap does not do.
 */
object RestScreen {
    private const val HOLD_MS = 3000L

    fun show(activity: Activity, onMore: () -> Unit): Dialog {
        val dialog = Dialog(activity, android.R.style.Theme_Material_Light_NoActionBar)
        dialog.setContentView(R.layout.screen_rest)
        dialog.setCancelable(false)
        val button = dialog.findViewById<TextView>(R.id.btnRestMore)!!
        val idle = activity.getString(R.string.rest_more, ScreenTime.EXTRA_MINUTES)
        button.text = idle
        val handler = Handler(Looper.getMainLooper())
        val give = Runnable { onMore() }
        fun hold(down: Boolean) {
            handler.removeCallbacks(give)
            if (down) handler.postDelayed(give, HOLD_MS)
            button.text = if (down) activity.getString(R.string.rest_holding) else idle
        }
        button.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> hold(true)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> hold(false)
            }
            true
        }
        // A TV remote or keyboard holds its OK button the same way
        button.setOnKeyListener { _, code, event ->
            if (code != KeyEvent.KEYCODE_DPAD_CENTER && code != KeyEvent.KEYCODE_ENTER) return@setOnKeyListener false
            if (event.action == KeyEvent.ACTION_UP) hold(false) else if (event.repeatCount == 0) hold(true)
            true
        }
        dialog.setOnDismissListener { handler.removeCallbacks(give) }
        dialog.show()
        return dialog
    }
}
