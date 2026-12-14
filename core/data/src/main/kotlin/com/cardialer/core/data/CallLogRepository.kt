package com.cardialer.core.data

import com.cardialer.core.model.AppSettings
import com.cardialer.core.model.CallLogEntry
import com.cardialer.core.model.CallMode
import com.cardialer.core.model.DataSource
import com.cardialer.telephony.api.BackendId
import com.cardialer.telephony.api.CallBackend
import com.cardialer.telephony.api.CallLogSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CallLogRepository internal constructor(
    private val sources: Set<CallLogSource>,
    private val backends: Set<CallBackend>,
    settingsFlow: Flow<AppSettings>,
) {
    @Inject
    constructor(
        sources: Set<@JvmSuppressWildcards CallLogSource>,
        backends: Set<@JvmSuppressWildcards CallBackend>,
        settingsRepository: SettingsRepository,
    ) : this(sources, backends, settingsRepository.settings)

    /**
     * Sulle autoradio FYT il registro del telefono arriva dal modulo Bluetooth. Quello di Android
     * contiene anche voci vecchie scritte dal sistema o da altre app (spesso chiamate perse ferme
     * a mesi prima): se ne tengono solo le chiamate fatte con la SIM dell'autoradio.
     */
    private fun fytLog(): Boolean = sources.any { it.isBluetoothPhoneLog && it.isAvailable() }

    private fun simAvailable(): Boolean = backends.any { it.id == BackendId.TELECOM_SIM && it.isAvailable() }

    /** Voci di ogni sorgente, con la sorgente da cui vengono. */
    private val all: Flow<List<Pair<CallLogSource, List<CallLogEntry>>>> =
        if (sources.isEmpty()) flowOf(emptyList())
        else combine(sources.map { source -> source.entries.map { source to it } }) { it.toList() }

    /** Registro della modalità scelta: del telefono Bluetooth, della SIM, o tutti e due. */
    val entries: Flow<List<CallLogEntry>> = combine(all, settingsFlow) { bySource, s ->
        val fyt = fytLog()
        val sim = fyt && simAvailable()
        bySource
            .flatMap { (source, list) ->
                when {
                    !fyt || source.isBluetoothPhoneLog -> list
                    sim -> list.filter { it.viaSim }
                    else -> emptyList()
                }
            }
            .filter {
                when (s.callMode) {
                    CallMode.AUTO -> true
                    CallMode.BLUETOOTH -> it.source == DataSource.BLUETOOTH_PHONE
                    CallMode.STANDALONE_SIM -> it.source != DataSource.BLUETOOTH_PHONE
                }
            }
            .sortedByDescending { it.timestampMillis }
    }

    fun refresh() = sources.forEach { it.refresh() }
}
