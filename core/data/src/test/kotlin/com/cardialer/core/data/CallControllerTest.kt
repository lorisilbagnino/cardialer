package com.cardialer.core.data

import com.cardialer.core.model.AppSettings
import com.cardialer.core.model.CallEnd
import com.cardialer.core.model.CallMode
import com.cardialer.core.model.CallRoute
import com.cardialer.core.model.CallState
import com.cardialer.core.model.NumberFormatMode
import com.cardialer.telephony.api.BackendId
import com.cardialer.telephony.api.CallBackend
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Canale finto: i numeri che iniziano con "+" falliscono subito (come sulle autoradio che
 * tolgono il "+"), gli altri restano in chiamata.
 */
private class FakeBackend(
    private val scope: CoroutineScope,
    override val id: BackendId = BackendId.FYT,
    override val prefersZeroZeroPrefix: Boolean = false,
    private val failsWith: (String) -> Boolean = { it.startsWith("+") },
    private val observes: Boolean = true,
) : CallBackend {
    override val route = CallRoute.BLUETOOTH_PHONE
    override val callState = MutableStateFlow<CallState>(CallState.Idle)
    override val callEnds = MutableSharedFlow<CallEnd>(extraBufferCapacity = 8)
    override val observesCalls get() = observes
    val dialed = mutableListOf<String>()

    override fun isAvailable() = true

    override suspend fun dial(number: String): Boolean {
        dialed += number
        callState.value = CallState.Active("1", number, null, CallState.Status.DIALING, route, null, false)
        if (failsWith(number)) {
            scope.launch {
                delay(500)
                callState.value = CallState.Idle
                callEnds.emit(CallEnd(number, wasOutgoing = true, wasConnected = false, failed = true))
            }
        }
        return true
    }

    override suspend fun answer() = Unit
    override suspend fun reject() = Unit
    override suspend fun hangup() {
        val number = (callState.value as? CallState.Active)?.number.orEmpty()
        callState.value = CallState.Idle
        callEnds.emit(CallEnd(number, wasOutgoing = true, wasConnected = false, failed = false))
    }
}

private class SystemBackend : CallBackend {
    override val id = BackendId.SYSTEM_DIALER
    override val route = CallRoute.BLUETOOTH_PHONE
    override val callState = MutableStateFlow<CallState>(CallState.Idle)
    override val callEnds = MutableSharedFlow<CallEnd>()
    override val observesCalls = false
    override fun isAvailable() = true
    override suspend fun dial(number: String) = true
    override suspend fun answer() = Unit
    override suspend fun reject() = Unit
    override suspend fun hangup() = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
class CallControllerTest {
    /** Scope figlio del test: i suoi lavori avanzano con advanceUntilIdle; va chiuso alla fine. */
    private fun TestScope.childScope() = CoroutineScope(coroutineContext + Job())

    private fun controller(scope: CoroutineScope, backend: CallBackend, mode: NumberFormatMode = NumberFormatMode.AUTO) =
        CallController(
            setOf(backend, SystemBackend()),
            flowOf(AppSettings(callMode = CallMode.AUTO, numberFormatMode = mode, countryPrefix = "+39")),
            scope,
        )

    private fun test(body: suspend TestScope.(CoroutineScope) -> Unit) = runTest {
        val scope = childScope()
        try {
            body(scope)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun retriesWithoutPlusWhenThePlusFormatFails() = test { scope ->
        val backend = FakeBackend(scope)
        val c = controller(scope, backend)
        advanceUntilIdle()
        c.dial("+39 333 1234567")
        advanceUntilIdle()
        assertEquals(listOf("+393331234567", "00393331234567"), backend.dialed)
        assertTrue(c.current.value?.state?.number == "00393331234567")
    }

    @Test
    fun fytPrefers00First() = test { scope ->
        val backend = FakeBackend(scope, prefersZeroZeroPrefix = true)
        val c = controller(scope, backend)
        advanceUntilIdle()
        c.dial("+39 333 1234567")
        advanceUntilIdle()
        assertEquals(listOf("00393331234567"), backend.dialed)
    }

    @Test
    fun reportsFailureWhenEveryFormatFails() = test { scope ->
        val backend = FakeBackend(scope, failsWith = { true })
        val c = controller(scope, backend)
        advanceUntilIdle()
        val statuses = mutableListOf<DialStatus?>()
        scope.launch { c.dialStatus.collect { statuses += it } }
        c.dial("333 1234567")
        advanceUntilIdle()
        assertEquals(listOf("3331234567", "00393331234567", "+393331234567"), backend.dialed)
        assertTrue(statuses.any { it is DialStatus.Failed })
        assertTrue(statuses.any { it is DialStatus.Retrying })
    }

    @Test
    fun noRetryInFixedFormatMode() = test { scope ->
        val backend = FakeBackend(scope)
        val c = controller(scope, backend, NumberFormatMode.AS_SAVED)
        advanceUntilIdle()
        c.dial("+39 333 1234567")
        advanceUntilIdle()
        assertEquals(listOf("+393331234567"), backend.dialed)
    }

    @Test
    fun noRetryWhenCallsAreNotObservable() = test { scope ->
        val backend = FakeBackend(scope, observes = false)
        val c = controller(scope, backend)
        advanceUntilIdle()
        c.dial("+39 333 1234567")
        advanceUntilIdle()
        assertEquals(listOf("+393331234567"), backend.dialed)
    }

    @Test
    fun userHangupIsNotRetried() = test { scope ->
        val backend = FakeBackend(scope, failsWith = { false })
        val c = controller(scope, backend)
        advanceUntilIdle()
        c.dial("+39 333 1234567")
        delay(1_000)
        backend.hangup()
        advanceUntilIdle()
        assertEquals(listOf("+393331234567"), backend.dialed)
    }
}
