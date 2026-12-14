package com.cardialer.telephony.fyt

import com.cardialer.telephony.api.CallBackend
import com.cardialer.telephony.api.CallLogSource
import com.cardialer.telephony.api.ContactSource
import com.cardialer.telephony.api.PhoneSync
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
interface FytModule {
    @Binds @IntoSet
    fun callBackend(impl: FytCallBackend): CallBackend

    @Binds @IntoSet
    fun contactSource(impl: FytContactSource): ContactSource

    @Binds @IntoSet
    fun callLogSource(impl: FytCallLogSource): CallLogSource

    @Binds @IntoSet
    fun phoneSync(impl: FytPhoneSync): PhoneSync
}
