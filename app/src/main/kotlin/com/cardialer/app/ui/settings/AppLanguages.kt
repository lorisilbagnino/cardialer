package com.cardialer.app.ui.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/**
 * Lingue dell'interfaccia. Il nome è scritto nella lingua stessa, così si riconosce anche se
 * l'app è impostata su una lingua che non si capisce. Per aggiungerne una: traduzione in
 * `values-xx/strings.xml`, una riga qui e una in `res/xml/locales_config.xml`.
 */
val APP_LANGUAGES = listOf(
    "it" to "Italiano",
    "en" to "English",
)

object AppLanguage {
    /** Tag della lingua scelta, `""` = automatica (lingua di sistema). */
    fun current(): String = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore(',').substringBefore('-')

    fun set(tag: String) {
        AppCompatDelegate.setApplicationLocales(
            if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag),
        )
    }
}
