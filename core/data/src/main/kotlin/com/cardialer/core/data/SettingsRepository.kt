package com.cardialer.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cardialer.core.model.AppSettings
import com.cardialer.core.model.CallMode
import com.cardialer.core.model.IncomingCallDisplay
import com.cardialer.core.model.DataSource
import com.cardialer.core.model.FavoritesLayout
import com.cardialer.core.model.NumberFormatMode
import com.cardialer.core.model.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore("settings")

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val store = context.settingsStore

    val settings: Flow<AppSettings> = store.data.map { p ->
        val defaults = AppSettings()
        AppSettings(
            callMode = p[CALL_MODE].toEnum(defaults.callMode),
            countryPrefix = p[COUNTRY_PREFIX] ?: defaults.countryPrefix,
            numberFormatMode = p[NUMBER_FORMAT].toEnum(defaults.numberFormatMode),
            uiScale = p[UI_SCALE]?.coerceIn(AppSettings.MIN_UI_SCALE, AppSettings.MAX_UI_SCALE),
            fontScale = (p[FONT_SCALE] ?: defaults.fontScale)
                .coerceIn(AppSettings.MIN_FONT_SCALE, AppSettings.MAX_FONT_SCALE),
            themeMode = p[THEME_MODE].toEnum(defaults.themeMode),
            accentColor = p[ACCENT_COLOR] ?: defaults.accentColor,
            favoritesLayout = p[FAVORITES_LAYOUT].toEnum(defaults.favoritesLayout),
            contactSources = p[CONTACT_SOURCES]
                ?.mapNotNull { name -> DataSource.entries.firstOrNull { it.name == name } }
                ?.toSet()
                ?: defaults.contactSources,
            callOverlay = p[CALL_OVERLAY] ?: defaults.callOverlay,
            incomingCallDisplay = p[INCOMING_DISPLAY].toEnum(defaults.incomingCallDisplay),
            incomingNotification = p[INCOMING_NOTIFICATION] ?: defaults.incomingNotification,
            alwaysOn = p[ALWAYS_ON] ?: defaults.alwaysOn,
            ownRingtone = p[OWN_RINGTONE] ?: defaults.ownRingtone,
            ringtoneUri = p[RINGTONE_URI]?.takeIf { it.isNotEmpty() },
            showFrequent = p[SHOW_FREQUENT] ?: defaults.showFrequent,
            frequentTab = p[FREQUENT_TAB] ?: defaults.frequentTab,
            favoritesPerPhone = p[FAVORITES_PER_PHONE] ?: defaults.favoritesPerPhone,
            onlineLookup = p[ONLINE_LOOKUP] ?: defaults.onlineLookup,
            placesApiKey = p[PLACES_API_KEY] ?: defaults.placesApiKey,
            voiceDialSpeech = p[VOICE_SPEECH] ?: defaults.voiceDialSpeech,
            voiceDialAutoCall = p[VOICE_AUTO_CALL] ?: defaults.voiceDialAutoCall,
            announceCaller = p[ANNOUNCE_CALLER] ?: defaults.announceCaller,
            autoAnswerSeconds = p[AUTO_ANSWER] ?: defaults.autoAnswerSeconds,
            steeringVoiceKey = p[STEERING_VOICE] ?: defaults.steeringVoiceKey,
            recentsSeenMillis = p[RECENTS_SEEN] ?: defaults.recentsSeenMillis,
        )
    }

    suspend fun setCallMode(mode: CallMode) = edit { it[CALL_MODE] = mode.name }

    suspend fun setCountryPrefix(prefix: String) = edit { it[COUNTRY_PREFIX] = prefix.trim() }

    suspend fun setNumberFormatMode(mode: NumberFormatMode) = edit { it[NUMBER_FORMAT] = mode.name }

    /** `null` = scala automatica. */
    suspend fun setUiScale(scale: Float?) = edit {
        if (scale == null) it.remove(UI_SCALE)
        else it[UI_SCALE] = scale.coerceIn(AppSettings.MIN_UI_SCALE, AppSettings.MAX_UI_SCALE)
    }

    suspend fun setFontScale(scale: Float) = edit {
        it[FONT_SCALE] = scale.coerceIn(AppSettings.MIN_FONT_SCALE, AppSettings.MAX_FONT_SCALE)
    }

    suspend fun setThemeMode(mode: ThemeMode) = edit { it[THEME_MODE] = mode.name }

    suspend fun setAccentColor(argb: Long) = edit { it[ACCENT_COLOR] = argb }

    suspend fun setFavoritesLayout(layout: FavoritesLayout) =
        edit { it[FAVORITES_LAYOUT] = layout.name }

    suspend fun setCallOverlay(enabled: Boolean) = edit { it[CALL_OVERLAY] = enabled }
    suspend fun setIncomingCallDisplay(display: IncomingCallDisplay) = edit { it[INCOMING_DISPLAY] = display.name }
    suspend fun setIncomingNotification(enabled: Boolean) = edit { it[INCOMING_NOTIFICATION] = enabled }
    suspend fun setAlwaysOn(enabled: Boolean) = edit { it[ALWAYS_ON] = enabled }
    suspend fun setOwnRingtone(enabled: Boolean) = edit { it[OWN_RINGTONE] = enabled }
    suspend fun setRingtoneUri(uri: String?) = edit { it[RINGTONE_URI] = uri.orEmpty() }
    suspend fun setShowFrequent(enabled: Boolean) = edit { it[SHOW_FREQUENT] = enabled }
    suspend fun setFrequentTab(enabled: Boolean) = edit { it[FREQUENT_TAB] = enabled }
    suspend fun setFavoritesPerPhone(enabled: Boolean) = edit { it[FAVORITES_PER_PHONE] = enabled }
    suspend fun setOnlineLookup(enabled: Boolean) = edit { it[ONLINE_LOOKUP] = enabled }
    suspend fun setPlacesApiKey(key: String) = edit { it[PLACES_API_KEY] = key.trim() }
    suspend fun setVoiceDialSpeech(enabled: Boolean) = edit { it[VOICE_SPEECH] = enabled }
    suspend fun setVoiceDialAutoCall(enabled: Boolean) = edit { it[VOICE_AUTO_CALL] = enabled }

    suspend fun setAnnounceCaller(enabled: Boolean) = edit { it[ANNOUNCE_CALLER] = enabled }
    suspend fun setAutoAnswerSeconds(seconds: Int) = edit { it[AUTO_ANSWER] = seconds.coerceIn(0, 60) }
    suspend fun setSteeringVoiceKey(enabled: Boolean) = edit { it[STEERING_VOICE] = enabled }
    suspend fun markRecentsSeen(millis: Long = System.currentTimeMillis()) = edit { it[RECENTS_SEEN] = millis }

    suspend fun setContactSourceEnabled(source: DataSource, enabled: Boolean) = edit { p ->
        val current = p[CONTACT_SOURCES] ?: AppSettings().contactSources.map { it.name }.toSet()
        p[CONTACT_SOURCES] = if (enabled) current + source.name else current - source.name
    }

    private suspend fun edit(block: suspend (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        store.edit(block)
    }

    private inline fun <reified E : Enum<E>> String?.toEnum(default: E): E =
        this?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default

    private companion object {
        val CALL_MODE = stringPreferencesKey("call_mode")
        val COUNTRY_PREFIX = stringPreferencesKey("country_prefix")
        val NUMBER_FORMAT = stringPreferencesKey("number_format")
        val UI_SCALE = floatPreferencesKey("ui_scale")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_COLOR = longPreferencesKey("accent_color")
        val FAVORITES_LAYOUT = stringPreferencesKey("favorites_layout")
        val CONTACT_SOURCES = stringSetPreferencesKey("contact_sources")
        val CALL_OVERLAY = booleanPreferencesKey("call_overlay")
        val INCOMING_DISPLAY = stringPreferencesKey("incoming_call_display")
        val INCOMING_NOTIFICATION = booleanPreferencesKey("incoming_notification")
        val ALWAYS_ON = booleanPreferencesKey("always_on")
        val OWN_RINGTONE = booleanPreferencesKey("own_ringtone")
        val RINGTONE_URI = stringPreferencesKey("ringtone_uri")
        val SHOW_FREQUENT = booleanPreferencesKey("show_frequent")
        val FREQUENT_TAB = booleanPreferencesKey("frequent_tab")
        val FAVORITES_PER_PHONE = booleanPreferencesKey("favorites_per_phone")
        val ONLINE_LOOKUP = booleanPreferencesKey("online_lookup")
        val PLACES_API_KEY = stringPreferencesKey("places_api_key")
        val VOICE_SPEECH = booleanPreferencesKey("voice_speech")
        val VOICE_AUTO_CALL = booleanPreferencesKey("voice_auto_call")
        val ANNOUNCE_CALLER = booleanPreferencesKey("announce_caller")
        val AUTO_ANSWER = intPreferencesKey("auto_answer_seconds")
        val STEERING_VOICE = booleanPreferencesKey("steering_voice_key")
        val RECENTS_SEEN = longPreferencesKey("recents_seen")
    }
}
