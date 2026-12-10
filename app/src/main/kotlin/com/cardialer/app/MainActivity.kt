package com.cardialer.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.core.content.ContextCompat
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardialer.app.ui.AppScaffold
import com.cardialer.app.crash.CrashActivity
import com.cardialer.app.crash.CrashReporter
import com.cardialer.app.ui.scale.ScaledUi
import com.cardialer.app.ui.theme.CarDialerTheme
import com.cardialer.app.ui.theme.isDarkTheme
import dagger.hilt.android.AndroidEntryPoint
import com.cardialer.app.update.AppUpdater
import com.cardialer.app.call.CallKeys
import com.cardialer.app.service.AlwaysOn
import com.cardialer.core.data.CallController
import androidx.lifecycle.lifecycleScope
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()
    @Inject lateinit var updater: AppUpdater
    @Inject lateinit var callController: CallController
    @Inject lateinit var alwaysOn: AlwaysOn

    override fun onStart() {
        super.onStart()
        alwaysOn.ensureRunning()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Errore avvenuto mentre l'app era in background: lo si mostra al primo avvio.
        if (CrashReporter.pendingReport(this) != null) {
            startActivity(Intent(this, CrashActivity::class.java))
        }
        enableEdgeToEdge()
        handleDialIntent(intent)
        updater.checkIfDue()
        setContent {
            RequestStartupPermissions()

            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val current = settings ?: return@setContent

            val headlights by viewModel.headlightsOn.collectAsStateWithLifecycle()
            val dark = isDarkTheme(current.themeMode, headlights)
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            CarDialerTheme(darkTheme = dark, accent = androidx.compose.ui.graphics.Color(current.accentColor)) {
                ScaledUi(uiScale = current.uiScale, fontScale = current.fontScale) {
                    AppScaffold(settings = current, viewModel = viewModel)
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean =
        CallKeys.handle(keyCode, this, callController, lifecycleScope, inCallScreen = false) || super.onKeyDown(keyCode, event)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDialIntent(intent)
    }

    private fun handleDialIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_CALL_BUTTON) {
            viewModel.onOpenRecents()
            return
        }
        if (intent?.action != Intent.ACTION_DIAL && intent?.action != Intent.ACTION_VIEW) return
        val number = intent.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart
        viewModel.onDialRequest(number.orEmpty())
    }

    /** Al primo avvio (e finché mancano) chiede tutti i permessi necessari in un colpo solo. */
    @Composable
    private fun RequestStartupPermissions() {
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            if (result.values.any { !it }) {
                Toast.makeText(this, R.string.permissions_needed, Toast.LENGTH_LONG).show()
            }
        }
        LaunchedEffect(Unit) {
            val missing = STARTUP_PERMISSIONS.filter {
                ContextCompat.checkSelfPermission(this@MainActivity, it) != PackageManager.PERMISSION_GRANTED
            }
            if (missing.isNotEmpty()) launcher.launch(missing.toTypedArray())
        }
    }

    private companion object {
        val STARTUP_PERMISSIONS = buildList {
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.READ_PHONE_STATE)
            add(Manifest.permission.READ_CALL_LOG)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
