package com.salvia.fukkum.utils

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

object LocaleHelper {

    const val TAG_SYSTEM = ""
    const val TAG_ENGLISH = "en"
    const val TAG_PERSIAN = "fa"

    fun applyLanguage(tag: String) {
        val localeList = if (tag.isBlank()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(tag)
        }
        AppCompatDelegate.setApplicationLocales(localeList)
    }

    fun currentLanguageTag(): String {
        val locales = AppCompatDelegate.getApplicationLocales()
        if (locales.isEmpty) return TAG_SYSTEM
        val lang = locales[0]?.language.orEmpty().lowercase()
        return when {
            lang.startsWith("fa") -> TAG_PERSIAN
            lang.startsWith("en") -> TAG_ENGLISH
            else -> TAG_SYSTEM
        }
    }
}
