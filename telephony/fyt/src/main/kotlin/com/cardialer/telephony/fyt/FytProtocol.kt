package com.cardialer.telephony.fyt

/**
 * Protocollo del modulo Bluetooth delle autoradio FYT (app di sistema `com.syu.ms` e
 * `com.syu.bt`). Non è documentato: i valori vengono da
 * - github.com/Pacjonek/fyt-dialer (Apache 2.0): servizio, modulo e comandi di chiamata;
 * - log diagnostici pubblicati in github.com/Nixouuu/CarLauncherFYT (issue #1–#4).
 *
 * I codici marcati "DA VERIFICARE" sono dedotti dai log e vanno controllati sull'autoradio
 * con la pagina Impostazioni › Diagnostica FYT, che registra tutti gli aggiornamenti ricevuti.
 */
object FytProtocol {
    const val TOOLKIT_PACKAGE = "com.syu.ms"
    const val TOOLKIT_SERVICE = "app.ToolkitService"
    const val TOOLKIT_ACTION = "com.syu.ms.toolkit"
    const val BT_APP_PACKAGE = "com.syu.bt"

    const val DESCRIPTOR_TOOLKIT = "com.syu.ipc.IRemoteToolkit"
    const val DESCRIPTOR_MODULE = "com.syu.ipc.IRemoteModule"
    const val DESCRIPTOR_CALLBACK = "com.syu.ipc.IModuleCallback"

    const val TX_TOOLKIT_GET_MODULE = 1
    const val TX_MODULE_CMD = 1
    const val TX_MODULE_GET = 2
    const val TX_MODULE_REGISTER = 3
    const val TX_MODULE_UNREGISTER = 4
    const val TX_CALLBACK_UPDATE = 1

    const val MODULE_BT = 2

    // Comandi (confermati da fyt-dialer)
    const val C_DIAL = 7
    const val C_REDIAL = 8
    const val C_ANSWER = 9
    const val C_HANGUP = 10
    /** Scarica la rubrica dal telefono. DA VERIFICARE. */
    const val C_DOWNLOAD_PHONEBOOK = 26

    // Aggiornamenti
    /** Nome del telefono collegato (confermato). */
    const val U_PHONE_NAME = 7
    /** Numero della chiamata in corso. DA VERIFICARE. */
    const val U_CALL_NUMBER = 8
    /** Stato del telefono, vedi [phoneState]. DA VERIFICARE. */
    const val U_PHONE_STATE = 9
    /** Voce della rubrica: [nome, numero]. DA VERIFICARE. */
    const val U_PHONEBOOK_ENTRY = 22
    /** Stato del download della rubrica: 2 = in corso, 0 = finito. DA VERIFICARE. */
    const val U_PHONEBOOK_STATUS = 29

    /** Codici aggiornamento registrati: tutti quelli plausibili, per la diagnostica. */
    val REGISTERED_UPDATES = 0..40

    enum class PhoneState { DISCONNECTED, CONNECTING, IDLE, DIALING, RINGING, ACTIVE }

    /** Valori di [U_PHONE_STATE]. 0, 2 e 6 osservati nei log; 3, 4, 5 DA VERIFICARE. */
    fun phoneState(value: Int): PhoneState = when (value) {
        0 -> PhoneState.DISCONNECTED
        1, 6 -> PhoneState.CONNECTING
        2 -> PhoneState.IDLE
        3 -> PhoneState.DIALING
        4 -> PhoneState.RINGING
        else -> PhoneState.ACTIVE
    }

    const val PHONEBOOK_DOWNLOADING = 2
}
