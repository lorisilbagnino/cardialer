package com.cardialer.telephony.fyt

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Binder
import android.os.Handler
import android.os.IBinder
import android.os.IInterface
import android.os.Looper
import android.os.Parcel
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Aggiornamento ricevuto dal modulo Bluetooth FYT. */
data class FytUpdate(val code: Int, val ints: IntArray?, val floats: FloatArray?, val strings: Array<String?>?) {
    fun int(i: Int = 0): Int? = ints?.getOrNull(i)
    fun string(i: Int = 0): String? = strings?.getOrNull(i)
}

/**
 * Collegamento al servizio di sistema delle autoradio FYT (`com.syu.ms`), che inoltra comandi
 * e notifiche al chip Bluetooth usato per le chiamate. Le interfacce binder sono replicate a
 * mano (stessa sequenza di dati dei file AIDL originali).
 */
@Singleton
class FytToolkit @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var bound = false
    private var btModule: IBinder? = null

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _updates = MutableSharedFlow<FytUpdate>(replay = 0, extraBufferCapacity = 256)
    val updates: SharedFlow<FytUpdate> = _updates.asSharedFlow()

    /** Ultimo valore di ogni codice: chi si collega dopo vede subito lo stato. */
    private val _latest = MutableStateFlow<Map<Int, FytUpdate>>(emptyMap())
    val latest: StateFlow<Map<Int, FytUpdate>> = _latest.asStateFlow()

    private val _log = MutableStateFlow<List<String>>(emptyList())
    /** Diagnostica: ultimi comandi inviati e aggiornamenti ricevuti. */
    val log: StateFlow<List<String>> = _log.asStateFlow()

    /** L'autoradio ha il servizio FYT. */
    val isPresent: Boolean by lazy {
        context.packageManager.resolveService(serviceIntent(), 0) != null
    }

    private fun serviceIntent() = Intent(FytProtocol.TOOLKIT_ACTION)
        .setComponent(ComponentName(FytProtocol.TOOLKIT_PACKAGE, FytProtocol.TOOLKIT_SERVICE))

    private inner class Callback : Binder(), IInterface {
        init {
            attachInterface(this, FytProtocol.DESCRIPTOR_CALLBACK)
        }

        override fun asBinder(): IBinder = this

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code != FytProtocol.TX_CALLBACK_UPDATE) return super.onTransact(code, data, reply, flags)
            data.enforceInterface(FytProtocol.DESCRIPTOR_CALLBACK)
            val update = FytUpdate(data.readInt(), data.createIntArray(), data.createFloatArray(), data.createStringArray())
            _latest.value = _latest.value + (update.code to update)
            log("← u${update.code} ${update.ints?.contentToString()} ${update.strings?.contentToString()}")
            _updates.tryEmit(update)
            return true
        }
    }

    private val callback = Callback()

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            log("connesso a ${name.flattenToShortString()}")
            val module = runCatching { getRemoteModule(service, FytProtocol.MODULE_BT) }
                .onFailure { log("getRemoteModule fallito: $it") }
                .getOrNull()
            btModule = module
            if (module != null) {
                FytProtocol.REGISTERED_UPDATES.forEach { register(module, it) }
                _connected.value = true
            }
        }

        override fun onServiceDisconnected(name: ComponentName) {
            log("disconnesso")
            btModule = null
            _connected.value = false
            bound = false
            handler.postDelayed({ connect() }, RECONNECT_DELAY_MS)
        }
    }

    fun connect() {
        if (bound || !isPresent) return
        bound = runCatching { context.bindService(serviceIntent(), connection, Context.BIND_AUTO_CREATE) }
            .onFailure { log("bindService fallito: $it") }
            .getOrDefault(false)
        log("bindService → $bound")
    }

    /** Invia un comando al modulo Bluetooth. */
    fun cmd(code: Int, ints: IntArray? = null, strings: Array<String?>? = null): Boolean {
        val module = btModule ?: return false.also { log("→ cmd $code ignorato: non connesso") }
        log("→ cmd $code ${ints?.contentToString()} ${strings?.contentToString()}")
        return transact(module, FytProtocol.DESCRIPTOR_MODULE, FytProtocol.TX_MODULE_CMD, oneway = true) {
            writeInt(code)
            writeIntArray(ints)
            writeFloatArray(null)
            writeStringArray(strings)
        }
    }

    private fun register(module: IBinder, code: Int) {
        transact(module, FytProtocol.DESCRIPTOR_MODULE, FytProtocol.TX_MODULE_REGISTER, oneway = true) {
            writeStrongBinder(callback)
            writeInt(code)
            writeInt(1) // notifica subito il valore attuale
        }
    }

    private fun getRemoteModule(toolkit: IBinder, id: Int): IBinder? {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(FytProtocol.DESCRIPTOR_TOOLKIT)
            data.writeInt(id)
            toolkit.transact(FytProtocol.TX_TOOLKIT_GET_MODULE, data, reply, 0)
            reply.readException()
            reply.readStrongBinder()
        } finally {
            reply.recycle()
            data.recycle()
        }
    }

    private inline fun transact(target: IBinder, descriptor: String, code: Int, oneway: Boolean, write: Parcel.() -> Unit): Boolean {
        val data = Parcel.obtain()
        return try {
            data.writeInterfaceToken(descriptor)
            data.write()
            target.transact(code, data, null, if (oneway) IBinder.FLAG_ONEWAY else 0)
        } catch (e: Exception) {
            log("transact $code fallito: $e")
            false
        } finally {
            data.recycle()
        }
    }

    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT)

    private fun log(line: String) {
        Log.d(TAG, line)
        val stamped = "${timeFormat.format(Date())}  $line"
        _log.value = (_log.value + stamped).takeLast(MAX_LOG_LINES)
    }

    fun clearLog() {
        _log.value = emptyList()
    }

    private companion object {
        const val TAG = "FytToolkit"
        const val RECONNECT_DELAY_MS = 3_000L
        const val MAX_LOG_LINES = 500
    }
}
