package com.cardialer.core.model

/** Come vengono fatte le chiamate e da dove arrivano rubrica e registro. */
enum class CallMode { AUTO, BLUETOOTH, STANDALONE_SIM }

enum class ThemeMode {
    /** Segue il tema di sistema. */
    AUTO,
    LIGHT,
    DARK,
    /** Scuro con i fari accesi, chiaro con i fari spenti (se l'autoradio lo comunica). */
    HEADLIGHTS,
    /** Scuro dal tramonto all'alba, calcolati dalla posizione. */
    SUN,
}

enum class FavoritesLayout { LIST, GRID }

/** Cosa mostra CarDialer quando arriva una chiamata. */
enum class IncomingCallDisplay {
    /** Schermata della chiamata a tutto schermo, sopra qualunque app. */
    FULL_SCREEN,
    /** Solo la finestra flottante con Rispondi/Rifiuta: il navigatore resta visibile. */
    WINDOW,
    /** Niente: si usa la schermata dell'autoradio (la chiamata si gestisce lo stesso dall'app). */
    NONE,
}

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
    /** Finestra flottante della chiamata sopra le altre app. */
    val callOverlay: Boolean = true,
    val incomingCallDisplay: IncomingCallDisplay = IncomingCallDisplay.FULL_SCREEN,
    /** Notifica a comparsa per le chiamate in arrivo (oltre alla schermata o alla finestra). */
    val incomingNotification: Boolean = false,
    /** Parte con l'autoradio e resta attiva in background per vedere subito le chiamate. */
    val alwaysOn: Boolean = true,
    /** Suoneria di CarDialer per le chiamate del modulo Bluetooth dell'autoradio. */
    val ownRingtone: Boolean = false,
    /** Suoneria scelta tra quelle di sistema; `null` = tono di CarDialer. */
    val ringtoneUri: String? = null,
    /** Sezione "Frequenti" nei preferiti, ricavata dal registro chiamate. */
    val showFrequent: Boolean = true,
    /** Ultima tab aperta nella schermata Preferiti: i frequenti invece dei preferiti. */
    val frequentTab: Boolean = false,
    /** Preferiti separati per ogni telefono collegato (auto usata da più persone). */
    val favoritesPerPhone: Boolean = false,
    /** Cerca su internet (Google Places) i numeri non in rubrica; serve [placesApiKey]. */
    val onlineLookup: Boolean = false,
    /** Chiave API di Google Places dell'utente, salvata solo sull'autoradio. */
    val placesApiKey: String = "",
    /** Chiamata vocale: conferma a voce e chiamata automatica dopo il conto alla rovescia. */
    val voiceDialSpeech: Boolean = true,
    val voiceDialAutoCall: Boolean = true,
    /** Annuncia a voce chi sta chiamando. */
    val announceCaller: Boolean = true,
    /** Risposta automatica dopo questi secondi di squillo; 0 = disattivata. */
    val autoAnswerSeconds: Int = 0,
    /** Il tasto vocale del volante apre la chiamata vocale (autoradio FYT). */
    val steeringVoiceKey: Boolean = true,
    /** Ultima volta che si è aperto il registro: le perse successive fanno il contatore. */
    val recentsSeenMillis: Long = 0,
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
