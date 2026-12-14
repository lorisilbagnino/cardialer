package com.cardialer.core.data

import com.cardialer.core.model.AppSettings
import com.cardialer.core.model.CallDirection
import com.cardialer.core.model.CallEnd
import com.cardialer.core.model.CallLogEntry
import com.cardialer.core.model.CallMode
import com.cardialer.core.model.CallRoute
import com.cardialer.core.model.CallState
import com.cardialer.core.model.DataSource
import com.cardialer.telephony.api.BackendId
import com.cardialer.telephony.api.CallBackend
import com.cardialer.telephony.api.CallLogSource
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

private class FakeLog(
    list: List<CallLogEntry>,
    override val isBluetoothPhoneLog: Boolean,
) : CallLogSource {
    override val entries = flowOf(list)
    override fun refresh() = Unit
}

private class FakeSim(private val ready: Boolean) : CallBackend {
    override val id = BackendId.TELECOM_SIM
    override val route = CallRoute.SIM
    override val callState = MutableStateFlow<CallState>(CallState.Idle)
    override val callEnds = MutableSharedFlow<CallEnd>()
    override val observesCalls = false
    override fun isAvailable() = ready
    override suspend fun dial(number: String) = true
    override suspend fun answer() = Unit
    override suspend fun reject() = Unit
    override suspend fun hangup() = Unit
}

class CallLogRepositoryTest {
    private fun entry(id: String, source: DataSource, ts: Long, viaSim: Boolean = false) =
        CallLogEntry(id, "333", null, CallDirection.MISSED, ts, 0, source, viaSim)

    private val android = FakeLog(
        listOf(entry("old", DataSource.DEVICE, 1), entry("sim", DataSource.DEVICE, 3, viaSim = true)),
        isBluetoothPhoneLog = false,
    )
    private val fyt = FakeLog(listOf(entry("phone", DataSource.BLUETOOTH_PHONE, 2)), isBluetoothPhoneLog = true)

    private fun ids(sources: Set<CallLogSource>, simReady: Boolean, mode: CallMode = CallMode.AUTO) = runBlocking {
        CallLogRepository(sources, setOf(FakeSim(simReady)), flowOf(AppSettings(callMode = mode))).entries.first().map { it.id }
    }

    @Test
    fun androidLogHiddenOnFytWithoutSim() {
        assertEquals(listOf("phone"), ids(setOf(android, fyt), simReady = false))
    }

    @Test
    fun onlySimCallsOfAndroidLogShownOnFytWithSim() {
        assertEquals(listOf("sim", "phone"), ids(setOf(android, fyt), simReady = true))
    }

    @Test
    fun androidLogShownWithoutFyt() {
        assertEquals(listOf("sim", "old"), ids(setOf(android), simReady = false))
    }
}
