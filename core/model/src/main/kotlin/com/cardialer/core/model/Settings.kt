package com.cardialer.core.model

/** Come vengono fatte le chiamate e da dove arrivano rubrica e registro. */
enum class CallMode { AUTO, BLUETOOTH, STANDALONE_SIM }

enum class ThemeMode { AUTO, LIGHT, DARK }

enum class FavoritesLayout { LIST, GRID }

data class AppSettings(
    val callMode: CallMode = CallMode.AUTO,
    /** Prefisso del proprio paese, usato per convertire i numeri tra formato nazionale e internazionale. */
    val countryPrefix: String = DEFAULT_COUNTRY_PREFIX,
    val numberFormatMode: NumberFormatMode = NumberFormatMode.AUTO,
    /** Scala dell'interfaccia; `null` = calcolata in automatico da risoluzione e densità. */
    val uiScale: Float? = null,
    val fontScale: Float = 1f,
    val themeMode: ThemeMode = ThemeMode.DARK,
    /** Colore d'accento ARGB, da abbinare agli interni dell'auto. */
    val accentColor: Long = DEFAULT_ACCENT,
    val favoritesLayout: FavoritesLayout = FavoritesLayout.GRID,
    val contactSources: Set<DataSource> = setOf(DataSource.BLUETOOTH_PHONE, DataSource.DEVICE),
) {
    companion object {
        const val DEFAULT_ACCENT = 0xFF66BB6A
        const val DEFAULT_COUNTRY_PREFIX = "+39"
        const val MIN_UI_SCALE = 0.75f
        const val MAX_UI_SCALE = 1.5f
        const val MIN_FONT_SCALE = 0.85f
        const val MAX_FONT_SCALE = 1.4f
    }
}
