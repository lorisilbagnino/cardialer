package com.cardialer.app.call

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.cardialer.app.ui.common.withAppLocale
import com.cardialer.core.data.ApplicationScope
import com.cardialer.core.data.CallController
import com.cardialer.core.data.ContactsRepository
import com.cardialer.core.data.CurrentCall
import com.cardialer.core.data.SettingsRepository
import com.cardialer.core.model.AppSettings
import com.cardialer.core.model.Contact
import com.cardialer.telephony.api.VehicleSignals
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import com.cardialer.core.model.IncomingCallDisplay
import com.cardialer.core.model.CallState
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Finestra flottante della chiamata sopra le altre app (permesso "Mostra sopra altre app").
 * Compare quando c'è una chiamata e la schermata di chiamata non è in primo piano.
 */
@Singleton
class CallOverlay @Inject constructor(
    @ApplicationContext private val appContext: Context,
    val controller: CallController,
    contacts: ContactsRepository,
    settingsRepository: SettingsRepository,
    vehicle: VehicleSignals,
    @ApplicationScope private val scope: CoroutineScope,
) {
    val settings: StateFlow<AppSettings> = settingsRepository.settings.stateIn(scope, SharingStarted.Eagerly, AppSettings())
    val headlightsOn = vehicle.headlightsOn
    private val contactList = contacts.contacts.stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Contatto della chiamata in corso, se è in rubrica. */
    val contact: StateFlow<Contact?> = combine(controller.current, contactList) { call, all ->
        call?.let { contacts.findByNumber(all, it.state.number) }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    private val prefs = appContext.getSharedPreferences("call_overlay", Context.MODE_PRIVATE)
    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var params: WindowManager.LayoutParams? = null
    private var windowManager: WindowManager? = null

    fun canDraw(): Boolean = Settings.canDrawOverlays(appContext)

    fun start() {
        scope.launch(Dispatchers.Main) {
            combine(
                controller.current.map { it?.state?.status },
                settings,
                InCallVisibility.visible,
            ) { status, s, screenVisible ->
                when {
                    status == null || screenVisible -> false
                    // Squillo: la finestra c'è se è la scelta per le chiamate in arrivo, mai con "Nessuna".
                    status == CallState.Status.RINGING_INCOMING -> when (s.incomingCallDisplay) {
                        IncomingCallDisplay.WINDOW -> true
                        IncomingCallDisplay.NONE -> false
                        IncomingCallDisplay.FULL_SCREEN -> s.callOverlay
                    }
                    else -> s.callOverlay || s.incomingCallDisplay == IncomingCallDisplay.WINDOW
                }
            }.distinctUntilChanged()
                .collect { show -> if (show && canDraw()) show() else hide() }
        }
    }

    fun openCallScreen() {
        appContext.startActivity(Intent(appContext, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Sposta la finestra di (dx, dy) pixel restando dentro lo schermo. */
    fun moveBy(dx: Float, dy: Float) {
        val p = params ?: return
        val v = view ?: return
        val wm = windowManager ?: return
        val (w, h) = screenSize(wm)
        p.x = (p.x + dx.toInt()).coerceIn(0, (w - v.width).coerceAtLeast(0))
        p.y = (p.y + dy.toInt()).coerceIn(0, (h - v.height).coerceAtLeast(0))
        runCatching { wm.updateViewLayout(v, p) }
    }

    fun savePosition() {
        params?.let { prefs.edit().putInt("x", it.x).putInt("y", it.y).apply() }
    }

    private fun show() {
        if (view != null) return
        // Su Android 11+ le finestre sopra le app vanno create da un "window context".
        val windowContext = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val display = appContext.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            appContext.createDisplayContext(display).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        } else appContext
        val wm = windowContext.getSystemService(WindowManager::class.java)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.getInt("x", 160)
            y = prefs.getInt("y", 60)
        }
        val lifecycleOwner = OverlayOwner().also { it.start() }
        val compose = ComposeView(windowContext.withAppLocale()).apply {
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setContent { CallBubble(this@CallOverlay) }
        }
        runCatching { wm.addView(compose, lp) }.onSuccess {
            view = compose
            owner = lifecycleOwner
            params = lp
            windowManager = wm
        }
    }

    private fun hide() {
        val v = view ?: return
        runCatching { windowManager?.removeView(v) }
        owner?.stop()
        view = null
        owner = null
        params = null
    }

    private fun screenSize(wm: WindowManager): Pair<Int, Int> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            wm.currentWindowMetrics.bounds.let { it.width() to it.height() }
        } else {
            appContext.resources.displayMetrics.let { it.widthPixels to it.heightPixels }
        }

    val current: StateFlow<CurrentCall?> get() = controller.current

    /** Ciclo di vita minimo per ospitare Compose in una finestra fuori da un'activity. */
    private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val savedState = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

        fun start() {
            savedState.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun stop() {
            registry.currentState = Lifecycle.State.DESTROYED
        }
    }
}
