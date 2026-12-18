package com.example.dynamicisland.core

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions

/** ترجمة أوفلاين بـ ML Kit (بيحمّل نموذج اللغة مرة واحدة). عربي ← إنجليزي، وأي لغة ← عربي. */
object Translate {
    fun isArabic(t: String): Boolean {
        val letters = t.count { it.isLetter() }
        if (letters == 0) return false
        val ar = t.count { it in '\u0600'..'\u06FF' }
        return ar * 2 > letters
    }

    fun translate(text: String, onResult: (String?) -> Unit) {
        val t = text.take(500)
        LanguageIdentification.getClient().identifyLanguage(t)
            .addOnSuccessListener { code ->
                val src = TranslateLanguage.fromLanguageTag(code)
                if (src == null) {
                    onResult(null)
                } else {
                    val target = if (src == TranslateLanguage.ARABIC) TranslateLanguage.ENGLISH else TranslateLanguage.ARABIC
                    if (src == target) {
                        onResult(null)
                    } else {
                        val tr = Translation.getClient(
                            TranslatorOptions.Builder().setSourceLanguage(src).setTargetLanguage(target).build()
                        )
                        tr.downloadModelIfNeeded(DownloadConditions.Builder().build())
                            .addOnSuccessListener {
                                tr.translate(t)
                                    .addOnSuccessListener { r ->
                                        onResult(r)
                                        tr.close()
                                    }
                                    .addOnFailureListener {
                                        onResult(null)
                                        tr.close()
                                    }
                            }
                            .addOnFailureListener {
                                onResult(null)
                                tr.close()
                            }
                    }
                }
            }
            .addOnFailureListener { onResult(null) }
    }
}
