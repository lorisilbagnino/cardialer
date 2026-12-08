package com.cardialer.app.call

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardialer.app.ui.scale.ScaledUi
import com.cardialer.app.ui.theme.CarDialerTheme
import com.cardialer.app.ui.theme.isDarkTheme
import dagger.hilt.android.AndroidEntryPoint
import com.cardialer.core.data.CallController
import androidx.lifecycle.lifecycleScope
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

/** Se la schermata della chiamata è in primo piano: in quel caso la finestra flottante si nasconde. */
object InCallVisibility {
    val visible = MutableStateFlow(false)
}

/** Schermata della chiamata in corso, anche sopra la schermata di blocco. */
@AndroidEntryPoint
class InCallActivity : AppCompatActivity() {
    private val viewModel: InCallViewModel by viewModels()
    @Inject lateinit var callController: CallController

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean =
        CallKeys.handle(keyCode, this, callController, lifecycleScope, inCallScreen = true) || super.onKeyDown(keyCode, event)

    override fun onResume() {
        super.onResume()
        InCallVisibility.visible.value = true
    }

    override fun onPause() {
        InCallVisibility.visible.value = false
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val ui by viewModel.ui.collectAsStateWithLifecycle()
            val current = settings ?: return@setContent

            // Chiusa la chiamata, la schermata resta un attimo con "Chiamata terminata".
            LaunchedEffect(ui.call == null) {
                if (ui.call == null) {
                    delay(1_500)
                    finish()
                }
            }

            val headlights by viewModel.headlightsOn.collectAsStateWithLifecycle()
            val dark = isDarkTheme(current.themeMode, headlights)
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            CarDialerTheme(darkTheme = dark, accent = Color(current.accentColor)) {
                ScaledUi(uiScale = current.uiScale, fontScale = current.fontScale) {
                    InCallScreen(viewModel)
                }
            }
        }
    }
}
