package com.cardialer.app.ui.common

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate

/**
 * Contesto con la lingua scelta nell'app. Serve per notifiche e messaggi creati fuori dalle
 * activity: su Android < 13 AppCompat applica la lingua solo alle activity.
 */
fun Context.withAppLocale(): Context {
    val locales = AppCompatDelegate.getApplicationLocales()
    if (locales.isEmpty) return this
    val config = Configuration(resources.configuration)
    config.setLocales(LocaleList.forLanguageTags(locales.toLanguageTags()))
    return createConfigurationContext(config)
}
