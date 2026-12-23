package com.skd.dictionary.utils

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import java.io.File
import java.util.Calendar

/**
 * New questions from the question bank in the app's Firebase project, fetched at most once a
 * day and kept on the phone, so the questions change without an app update and still work with
 * no internet. Only questions come down; nothing about the child goes up.
 *
 * In Firestore, collection `questionBank`, one document per bank named like `en_quiz_nursery`
 * (language, subject, level), with a field `rows`: a list of questions written the same way as
 * the app's own quiz files ("question | picture | right answer | wrong | wrong").
 * Without the Firebase file in the app, this does nothing and the app's own questions are used.
 */
object QuestionBank {
    private const val TAG = "QuestionBank"
    private const val COLLECTION = "questionBank"
    private const val PREFS = "question_bank"

    private fun folder(context: Context) = File(context.filesDir, "question-bank").apply { mkdirs() }

    /** The rows of bank [id] fetched last time, or none. */
    fun rows(context: Context, id: String): List<String> = try {
        File(folder(context), "$id.txt").takeIf { it.exists() }?.readLines()?.filter { it.isNotBlank() }.orEmpty()
    } catch (e: Exception) {
        emptyList()
    }

    /** Fetches the banks once a day, when the app has its Firebase project. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        try {
            if (FirebaseApp.getApps(app).isEmpty()) return
            val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val today = Calendar.getInstance().let { it.get(Calendar.YEAR) * 1000 + it.get(Calendar.DAY_OF_YEAR) }
            if (prefs.getInt("fetched_day", -1) == today) return
            FirebaseFirestore.getInstance().collection(COLLECTION).get()
                .addOnSuccessListener { docs ->
                    val dir = folder(app)
                    for (doc in docs) {
                        val rows = (doc.get("rows") as? List<*>)?.mapNotNull { (it as? String)?.trim() }?.filter { it.isNotEmpty() }
                        if (rows.isNullOrEmpty() || !doc.id.matches(Regex("[a-z0-9_]+"))) continue
                        File(dir, "${doc.id}.txt").writeText(rows.joinToString("\n"))
                    }
                    prefs.edit().putInt("fetched_day", today).apply()
                }
                .addOnFailureListener { Log.w(TAG, "question bank not fetched", it) }
        } catch (e: Exception) {
            Log.w(TAG, "question bank not available", e)
        }
    }
}
