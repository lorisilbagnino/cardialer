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
    ) : CallState

    enum class Status { DIALING, RINGING_INCOMING, ACTIVE, ON_HOLD, DISCONNECTING }
}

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
