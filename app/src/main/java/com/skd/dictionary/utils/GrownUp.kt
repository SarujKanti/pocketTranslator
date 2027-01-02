package com.skd.dictionary.utils

import android.app.Dialog
import android.content.Context
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.skd.dictionary.R
import kotlin.random.Random

/**
 * A sum to answer before anything meant for a parent: signing in, deleting the account, leaving
 * the app and clearing the report. A four or five year old can't multiply, so can't get past it.
 */
object GrownUp {

    class Question(val first: Int, val second: Int) {
        fun isRight(answer: String): Boolean = answer.trim().toIntOrNull() == first * second
    }

    fun question(random: Random = Random.Default) =
        Question(random.nextInt(6, 10), random.nextInt(6, 10))

    /** Asks a new sum and runs [onPassed] only for the right answer. Returns the box shown. */
    fun ask(context: Context, onPassed: () -> Unit): Dialog {
        val question = question()
        val density = context.resources.displayMetrics.density
        val answer = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            imeOptions = EditorInfo.IME_ACTION_DONE
            filters = arrayOf(InputFilter.LengthFilter(3))
            gravity = Gravity.CENTER
            textSize = 22f
            hint = context.getString(R.string.grown_up_hint)
        }
        val side = (24 * density).toInt()
        val box = FrameLayout(context).apply {
            setPadding(side, 0, side, 0)
            addView(answer)
        }
        val dialog = Glass.alert(context)
            .setTitle(R.string.grown_up_title)
            .setMessage(context.getString(R.string.grown_up_ask, question.first, question.second))
            .setView(box)
            .setPositiveButton(R.string.grown_up_continue) { _, _ ->
                if (question.isRight(answer.text.toString())) onPassed()
                else Toast.makeText(context, R.string.grown_up_wrong, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.cancel, null)
            .create()
        answer.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            }
            action == EditorInfo.IME_ACTION_DONE
        }
        Glass.style(dialog)
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        answer.requestFocus()
        dialog.show()
        return dialog
    }
}
