package com.cardialer.app.di

import com.cardialer.telephony.aosp.AospAudioControl
import com.cardialer.telephony.api.AudioControl
import com.cardialer.telephony.api.VehicleSignals
import com.cardialer.telephony.fyt.FytAudioControl
import com.cardialer.telephony.fyt.FytToolkit
import com.cardialer.telephony.fyt.FytVehicleSignals
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Provider
import javax.inject.Singleton

/** Sceglie le implementazioni in base all'autoradio: FYT (ATOTO…) o Android standard. */
@Module
@InstallIn(SingletonComponent::class)
object PlatformModule {
    @Provides
    @Singleton
    fun audioControl(fyt: FytToolkit, fytAudio: Provider<FytAudioControl>, aosp: Provider<AospAudioControl>): AudioControl =
        if (fyt.isPresent) fytAudio.get() else aosp.get()

    @Provides
    @Singleton
    fun vehicleSignals(fyt: FytToolkit, fytSignals: Provider<FytVehicleSignals>): VehicleSignals =
        if (fyt.isPresent) fytSignals.get() else NoVehicleSignals

    private object NoVehicleSignals : VehicleSignals {
        override val headlightsOn: StateFlow<Boolean?> = MutableStateFlow(null)
    }
}
