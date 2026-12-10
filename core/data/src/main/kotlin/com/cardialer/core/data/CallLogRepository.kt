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
     * Sulle autoradio FYT il registro del telefono arriva dal modulo Bluetooth; quello di Android,
     * senza SIM, contiene solo voci vecchie o di altri sistemi e non va mostrato.
     */
    private fun hideAndroidLog(): Boolean =
        sources.any { it.isBluetoothPhoneLog && it.isAvailable() } &&
            backends.none { it.id == BackendId.TELECOM_SIM && it.isAvailable() }

    /** Voci di ogni sorgente, con la sorgente da cui vengono. */
    private val all: Flow<List<Pair<CallLogSource, List<CallLogEntry>>>> =
        if (sources.isEmpty()) flowOf(emptyList())
        else combine(sources.map { source -> source.entries.map { source to it } }) { it.toList() }

    /** Registro della modalità scelta: del telefono Bluetooth, della SIM, o tutti e due. */
    val entries: Flow<List<CallLogEntry>> = combine(all, settingsFlow) { bySource, s ->
        val hideAndroid = hideAndroidLog()
        bySource
            .filter { (source, _) -> !hideAndroid || source.isBluetoothPhoneLog }
            .flatMap { it.second }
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
