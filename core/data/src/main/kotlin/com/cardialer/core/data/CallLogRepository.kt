package com.cardialer.core.data

import com.cardialer.core.model.CallLogEntry
import com.cardialer.core.model.CallMode
import com.cardialer.core.model.DataSource
import com.cardialer.telephony.api.CallLogSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CallLogRepository @Inject constructor(
    private val sources: Set<@JvmSuppressWildcards CallLogSource>,
    settingsRepository: SettingsRepository,
) {
    private val all: Flow<List<CallLogEntry>> =
        if (sources.isEmpty()) flowOf(emptyList())
        else combine(sources.map { it.entries }) { lists -> lists.flatMap { it } }

    /** Registro della modalità scelta: del telefono Bluetooth, della SIM, o tutti e due. */
    val entries: Flow<List<CallLogEntry>> = combine(all, settingsRepository.settings) { entries, s ->
        entries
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
