package com.skd.dictionary.utils

import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions

/** On-device translation between any two languages, one translator per pair. */
class TranslatorHelper {

    private val translators = mutableMapOf<Pair<String, String>, Translator>()

    private fun translator(source: String, target: String): Translator =
        translators.getOrPut(source to target) {
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(source)
                .setTargetLanguage(target)
                .build()
            Translation.getClient(options)
        }

    fun translate(
        text: String,
        sourceLanguage: String,
        targetLanguage: String,
        onSuccess: (String) -> Unit,
        onError: (Exception) -> Unit
    ) {
        val translator = translator(sourceLanguage, targetLanguage)
        translator.downloadModelIfNeeded()
            .addOnSuccessListener {
                translator.translate(text)
                    .addOnSuccessListener(onSuccess)
                    .addOnFailureListener(onError)
            }
            .addOnFailureListener(onError)
    }

    /** Fetches a language pack ahead of time. English is built in. */
    fun downloadModel(language: String) {
        translator(TranslateLanguage.ENGLISH, language).downloadModelIfNeeded()
    }

    fun closeAll() {
        translators.values.forEach { it.close() }
        translators.clear()
    }
}
