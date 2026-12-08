package com.cardialer.telephony.aosp

import android.content.Context
import com.cardialer.telephony.api.AudioControl
import com.cardialer.telephony.api.CallBackend
import com.cardialer.telephony.api.CallLogSource
import com.cardialer.telephony.api.ContactSource
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
interface AospBindings {
    @Binds @IntoSet
    fun contactSource(impl: AospContactSource): ContactSource

    @Binds @IntoSet
    fun callLogSource(impl: AospCallLogSource): CallLogSource

    @Binds
    fun audioControl(impl: AospAudioControl): AudioControl
}

@Module
@InstallIn(SingletonComponent::class)
object AospModule {
    @Provides @IntoSet @Singleton
    fun sim(@ApplicationContext context: Context): CallBackend = SimCallBackend(context)

    @Provides @IntoSet @Singleton
    fun hfp(@ApplicationContext context: Context): CallBackend = HfpCallBackend(context)

    @Provides @IntoSet @Singleton
    fun systemDialer(@ApplicationContext context: Context): CallBackend = SystemDialerBackend(context)
}
