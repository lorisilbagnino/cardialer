package com.cardialer.telephony.fyt

import com.cardialer.telephony.api.AudioControl
import com.cardialer.telephony.api.VehicleSignals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/** Fari dal modulo MAIN delle autoradio FYT (filo ILL o CAN, secondo l'installazione). */
@Singleton
class FytVehicleSignals @Inject constructor(toolkit: FytToolkit) : VehicleSignals {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val headlightsOn: StateFlow<Boolean?> = toolkit.latest
        .map { it[FytProtocol.MODULE_MAIN to FytProtocol.U_MAIN_LAMPLET]?.int()?.let { v -> v != 0 } }
        .stateIn(scope, SharingStarted.Eagerly, null)
}

/**
 * Volume tramite il modulo SOUND delle autoradio FYT: durante le chiamate Bluetooth l'audio
 * passa dall'MCU e il volume di Android non ha effetto.
 */
@Singleton
class FytAudioControl @Inject constructor(private val toolkit: FytToolkit) : AudioControl {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val capabilities: Set<AudioControl.Capability> = emptySet()
    override val maxCallVolume: Int = FytProtocol.SOUND_VOL_MAX

    override val callVolume: StateFlow<Int> = toolkit.latest
        .map { it[FytProtocol.MODULE_SOUND to FytProtocol.U_SOUND_VOL]?.int() ?: 0 }
        .stateIn(scope, SharingStarted.Eagerly, 0)

    override fun setCallVolume(level: Int) {
        val current = callVolume.value
        val target = level.coerceIn(0, maxCallVolume)
        when (target) {
            current + 1 -> toolkit.cmd(FytProtocol.MODULE_SOUND, FytProtocol.C_SOUND_VOL, intArrayOf(FytProtocol.VOL_UP), null)
            current - 1 -> toolkit.cmd(FytProtocol.MODULE_SOUND, FytProtocol.C_SOUND_VOL, intArrayOf(FytProtocol.VOL_DOWN), null)
            else -> toolkit.cmd(FytProtocol.MODULE_SOUND, FytProtocol.C_SOUND_VOL, intArrayOf(target), null)
        }
    }
}
