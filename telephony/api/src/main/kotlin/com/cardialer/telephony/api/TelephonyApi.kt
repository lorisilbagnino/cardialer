package com.cardialer.telephony.api

import com.cardialer.core.model.CallEnd
import com.cardialer.core.model.CallLogEntry
import com.cardialer.core.model.CallRoute
import com.cardialer.core.model.CallState
import com.cardialer.core.model.Contact
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

enum class BackendId { FYT, TELECOM_BLUETOOTH, TELECOM_SIM, SYSTEM_DIALER }

/**
 * Un canale per fare le chiamate: telefono Bluetooth tramite il modulo FYT, telefono
 * Bluetooth tramite lo stack Android (HFP client), SIM dell'autoradio, o il dialer di sistema.
 */
interface CallBackend {
    val id: BackendId
    val route: CallRoute
    val callState: StateFlow<CallState>
    /** Una voce per ogni chiamata terminata. */
    val callEnds: SharedFlow<CallEnd>

    /**
     * `true` se l'app vede lo stato delle chiamate di questo canale. Serve per ritentare con
     * un altro formato del numero: senza stato non si può sapere se la chiamata è partita.
     */
    val observesCalls: Boolean

    /** Il canale c'è e può chiamare adesso (es. telefono collegato, SIM pronta). */
    fun isAvailable(): Boolean

    /** Questo canale toglie il "+" dal numero: meglio usare la forma con 00. */
    val prefersZeroZeroPrefix: Boolean get() = false

    /** @return `false` se la richiesta non è nemmeno stata accettata. */
    suspend fun dial(number: String): Boolean
    suspend fun answer()
    suspend fun reject()
    suspend fun hangup()
    suspend fun setHold(onHold: Boolean) {}
    suspend fun sendDtmf(digit: Char) {}
    suspend fun setMuted(muted: Boolean) {}
    /** Sposta l'audio della chiamata tra auto e telefono (vedi [CallState.Active.canTransferAudio]). */
    suspend fun setAudioOnPhone(onPhone: Boolean) {}
    /** Sceglie la linea (SIM) per una chiamata in [CallState.Status.SELECTING_ACCOUNT]. */
    suspend fun selectAccount(key: String) {}
}

/**
 * Una sorgente di contatti. Ogni [Contact] emesso indica la propria [DataSource]: una sola
 * sorgente può fornirne più di una (es. la rubrica di Android contiene contatti locali,
 * Google e quelli sincronizzati dal telefono Bluetooth).
 */
interface ContactSource {
    /** Si aggiorna da solo quando i contatti cambiano. */
    val contacts: Flow<List<Contact>>
    fun isAvailable(): Boolean
    /** Forza una rilettura (es. dopo che l'utente ha concesso il permesso). */
    fun refresh()
}

interface CallLogSource {
    /** Si aggiorna da solo; vuoto se manca il permesso. */
    val entries: Flow<List<CallLogEntry>>
    fun refresh()

    /**
     * Registro del telefono Bluetooth tenuto dal modulo dell'autoradio (FYT): quando c'è, il
     * registro di Android senza SIM contiene solo voci vecchie o estranee.
     */
    val isBluetoothPhoneLog: Boolean get() = false
    fun isAvailable(): Boolean = true
}

/**
 * Controlli audio della chiamata. Volume e mute sono sempre disponibili; gain, limiter e
 * riduzione del rumore solo se il produttore li espone (vedi [capabilities]).
 */
interface AudioControl {
    val capabilities: Set<Capability>
    val callVolume: StateFlow<Int>
    val maxCallVolume: Int
    fun setCallVolume(level: Int)
    fun setMicGainDb(db: Float) {}
    fun setLimiterEnabled(enabled: Boolean) {}
    fun setNoiseSuppressionEnabled(enabled: Boolean) {}

    /**
     * Sensibilità alta del microfono nelle chiamate, se l'autoradio la espone (sulle FYT il chip
     * Bluetooth ha due livelli). `null` = non regolabile.
     */
    val micBoost: StateFlow<Boolean?> get() = UNSUPPORTED
    fun setMicBoost(enabled: Boolean) {}

    enum class Capability { MIC_GAIN, LIMITER, NOISE_SUPPRESSION }

    companion object {
        private val UNSUPPORTED: StateFlow<Boolean?> = kotlinx.coroutines.flow.MutableStateFlow(null)
    }
}

/** Segnali dell'auto letti dall'autoradio, quando disponibili. */
interface VehicleSignals {
    /** `true` fari accesi, `false` spenti, `null` se l'autoradio non lo comunica. */
    val headlightsOn: StateFlow<Boolean?>

    /** Pressioni del tasto vocale del volante, se l'autoradio le comunica. */
    val voiceKeyPresses: Flow<Unit> get() = kotlinx.coroutines.flow.emptyFlow()
}

/** Fase del download di rubrica e registro dal telefono Bluetooth. */
enum class SyncPhase { IDLE, REQUESTED, CONTACTS, CALL_LOG }

/** Anomalie del download che conviene segnalare (vedi [PhoneSync.report]). */
enum class SyncProblem {
    /** Richiesto l'aggiornamento ma il modulo non ha risposto. */
    NO_RESPONSE,
    /** Rubrica scaricata ma nessuna voce del registro chiamate. */
    EMPTY_CALL_LOG,
    /** Voci del registro con un tipo che l'app non conosce. */
    UNKNOWN_CALL_TYPES,
    /** Chiamate perse assenti o molto più vecchie delle altre. */
    MISSED_CALLS_STALE,
}

data class PhoneSyncState(
    val phase: SyncPhase = SyncPhase.IDLE,
    /** Voci ricevute nella fase in corso. */
    val received: Int = 0,
    /** Voci dell'ultimo download completo (`null` se non ancora fatto). */
    val contacts: Int? = null,
    val calls: Int? = null,
    val lastSyncMillis: Long? = null,
    /** Nome del telefono collegato, se il modulo lo comunica. */
    val phoneName: String? = null,
    val connected: Boolean = false,
    val problem: SyncProblem? = null,
    /** Chiamata persa più recente nel registro scaricato (per spiegare [SyncProblem.MISSED_CALLS_STALE]). */
    val newestMissedMillis: Long? = null,
)

/**
 * Download di rubrica e registro dal telefono Bluetooth, quando l'autoradio lo gestisce da sé
 * (modulo FYT): stato, aggiornamento manuale e diagnostica.
 */
interface PhoneSync {
    val state: StateFlow<PhoneSyncState>
    fun isAvailable(): Boolean
    fun refresh()
    fun dismissProblem()
    /** Riepilogo per la diagnostica, senza nomi né numeri. */
    fun report(): String
}
