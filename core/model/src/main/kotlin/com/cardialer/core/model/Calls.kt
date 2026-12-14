package com.cardialer.core.model

enum class CallDirection { INCOMING, OUTGOING, MISSED, REJECTED }

data class CallLogEntry(
    val id: String,
    val number: String,
    val name: String?,
    val direction: CallDirection,
    val timestampMillis: Long,
    val durationSeconds: Long,
    val source: DataSource,
    /** Chiamata fatta con la SIM dell'autoradio (registro di Android, account della telefonia). */
    val viaSim: Boolean = false,
)

/** Canale usato per la chiamata. */
enum class CallRoute { BLUETOOTH_PHONE, SIM }

sealed interface CallState {
    data object Idle : CallState

    data class Active(
        val id: String,
        val number: String,
        val name: String?,
        val status: Status,
        val route: CallRoute,
        /** Inizio della conversazione (System.currentTimeMillis), `null` finché non si risponde. */
        val connectedAtMillis: Long?,
        val isMuted: Boolean,
        val canHold: Boolean = false,
        val canMute: Boolean = true,
        val canSendDtmf: Boolean = true,
        /** Si può spostare l'audio sul telefono (e riportarlo in auto). */
        val canTransferAudio: Boolean = false,
        /** L'audio è sul telefono invece che negli altoparlanti dell'auto. */
        val audioOnPhone: Boolean = false,
        /** Nome della linea usata (es. "SIM 1 · TIM"), quando ce n'è più d'una. */
        val accountLabel: String? = null,
        /** In [Status.SELECTING_ACCOUNT]: le SIM tra cui scegliere. */
        val accountChoices: List<AccountChoice> = emptyList(),
    ) : CallState

    enum class Status {
        DIALING, RINGING_INCOMING, ACTIVE, ON_HOLD, DISCONNECTING,
        /** Android aspetta che si scelga la SIM (doppia SIM senza predefinita). */
        SELECTING_ACCOUNT,
    }
}

/** Linea scelta per una chiamata: [key] identifica l'account di Android. */
data class AccountChoice(val key: String, val label: String)

/** Fine di una chiamata, usata per capire se un tentativo è fallito e va ripetuto con un altro formato. */
data class CallEnd(
    val number: String,
    val wasOutgoing: Boolean,
    val wasConnected: Boolean,
    /** Terminata per errore (numero non valido, rete…), non perché qualcuno ha riagganciato. */
    val failed: Boolean,
    /** Inizio della chiamata (squillo o composizione), 0 se non noto. */
    val startedAtMillis: Long = 0,
    /** Inizio della conversazione, se c'è stata risposta. */
    val connectedAtMillis: Long? = null,
)
