package com.cardialer.telephony.fyt

/**
 * Protocollo del modulo Bluetooth delle autoradio FYT (app di sistema `com.syu.ms` e
 * `com.syu.bt`). Non è documentato: i valori vengono da
 * - github.com/Pacjonek/fyt-dialer (Apache 2.0): servizio, modulo e comandi di chiamata;
 * - log diagnostici pubblicati in github.com/Nixouuu/CarLauncherFYT (issue #1–#4).
 *
 * - github.com/chrisuthe/7870-Projects (Apache 2.0): id dei moduli, MAIN e SOUND.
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

    // Moduli (FinalMainServer). I codici sono unici solo dentro un modulo.
    const val MODULE_MAIN = 0
    const val MODULE_BT = 2
    const val MODULE_SOUND = 4

    // Comandi (confermati da fyt-dialer)
    const val C_DIAL = 7
    const val C_REDIAL = 8
    const val C_ANSWER = 9
    const val C_HANGUP = 10
    /** Scarica la rubrica dal telefono (comando "PK" del chip: solo la rubrica, non il registro). */
    const val C_DOWNLOAD_PHONEBOOK = 26

    /**
     * Scaricano le liste del registro chiamate (comandi "PH", "PI", "PJ" del chip, da com.syu.ms):
     * di norma effettuate, ricevute e perse. Le voci arrivano in [U_CALL_LOG_ENTRY].
     */
    val C_DOWNLOAD_CALL_LISTS = listOf(35, 36, 37)

    /** Sigla del chip per i comandi del download, per la diagnostica. */
    fun downloadCommandName(code: Int) = when (code) {
        26 -> "PK"
        35 -> "PH"
        36 -> "PI"
        37 -> "PJ"
        else -> code.toString()
    }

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

    /** Codici aggiornamento registrati per modulo: tutti quelli plausibili del BT, per la diagnostica. */
    val REGISTERED_UPDATES: Map<Int, List<Int>> = mapOf(
        MODULE_BT to (0..40).toList(),
        MODULE_MAIN to listOf(2, 3, 4, 12, 31, 32, 33, 42, 50),
        // U_SPECTRUM (0) escluso: aggiorna 10 volte al secondo.
        MODULE_SOUND to listOf(2, 3),
    )

    // MAIN
    /** Luci di posizione/fari (filo ILL o CAN): cambia quando si accendono i fari. 0 = spenti. */
    const val U_MAIN_LAMPLET = 4

    /** Comando dell'assistente vocale (tasto vocale del volante). DA VERIFICARE il valore. */
    const val U_MAIN_VA_CMD = 42

    // SOUND
    /** Volume corrente (quello della chiamata durante una chiamata). DA VERIFICARE il massimo. */
    const val U_SOUND_VOL = 2
    const val C_SOUND_VOL = 0
    const val VOL_UP = -1
    const val VOL_DOWN = -2
    /** Massimo presunto del volume MCU FYT. DA VERIFICARE. */
    const val SOUND_VOL_MAX = 40

    enum class PhoneState { DISCONNECTED, CONNECTING, IDLE, DIALING, RINGING, ACTIVE }

    /**
     * Valori di [U_PHONE_STATE]: 0 scollegato, 1 collegamento, 2 collegato, 3 composizione,
     * 4 squillo, 5 conversazione, 7 in chiamata (dal codice di com.syu.ms). Su alcune unità le
     * chiamate in arrivo passano da 3 invece che da 4.
     */
    fun phoneState(value: Int): PhoneState = when (value) {
        0 -> PhoneState.DISCONNECTED
        1, 6 -> PhoneState.CONNECTING
        2 -> PhoneState.IDLE
        3 -> PhoneState.DIALING
        4 -> PhoneState.RINGING
        else -> PhoneState.ACTIVE
    }

    const val PHONEBOOK_DOWNLOADING = 2
    /** [U_PHONEBOOK_STATUS] durante il download del registro chiamate (voci in [U_CALL_LOG_ENTRY]). */
    const val CALL_LOG_DOWNLOADING = 4

    /**
     * Voce del registro chiamate del telefono: ints [tipo], strings [nome, numero, "yyyy/MM/dd
     * HH:mm:ss"]. Arriva dopo la rubrica. Dal codice di com.syu.ms (risposta "PD" del chip);
     * significato dei tipi DA VERIFICARE.
     */
    const val U_CALL_LOG_ENTRY = 35

    /**
     * Audio della chiamata tra auto e telefono: ints [0] o [1] imposta, [2] alterna (comando
     * "CO" del chip). Stato in [U_AUDIO_ON_PHONE]. Dal codice di com.syu.ms: quale valore
     * corrisponda al telefono è DA VERIFICARE (si assume 1 = telefono).
     */
    const val C_AUDIO_TRANSFER = 14
    const val U_AUDIO_ON_PHONE = 18

    /** Sensibilità del microfono del chip Bluetooth: stringa "0" normale, "1" alta. */
    const val C_MIC_SENSITIVITY = 23
    /** Stato della sensibilità del microfono (0/1); non tutte le unità lo inviano. */
    const val U_MIC_SENSITIVITY = 32

    /**
     * Numero in chiamata ([U_CALL_NUMBER]): una sola stringa, oppure più stringhe col numero
     * in seconda posizione (chiamate multiple). Si prende la prima che sembra un numero.
     */
    fun callNumber(strings: Array<String?>?): String {
        val list = strings?.filterNotNull().orEmpty()
        return list.firstOrNull { s -> s.count(Char::isDigit) >= 3 && s.none(Char::isLetter) } ?: list.firstOrNull().orEmpty()
    }
}
