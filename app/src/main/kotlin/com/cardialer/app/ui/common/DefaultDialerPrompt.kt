package com.cardialer.app.ui.common

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telecom.TelecomManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.cardialer.app.R
import com.cardialer.telephony.aosp.PhoneAccounts

/** Richiesta del ruolo "app Telefono predefinita" (necessario per le chiamate gestite da Android). */
fun defaultDialerIntent(context: Context): Intent =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        context.getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_DIALER)
    } else {
        Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
            .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
    }

fun isDefaultDialer(context: Context): Boolean =
    context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage == context.packageName

/**
 * Serve essere l'app Telefono predefinita: c'è una SIM o un telefono collegato tramite il
 * Bluetooth di Android, e non è un'autoradio FYT (lì le chiamate passano dal modulo FYT).
 */
private fun needsDefaultDialer(context: Context): Boolean {
    val fyt = runCatching { context.packageManager.getPackageInfo("com.syu.ms", 0) }.isSuccess
    return !fyt && (PhoneAccounts.sims(context).isNotEmpty() || PhoneAccounts.bluetooth(context) != null)
}

/** Avviso in cima all'app: senza il ruolo le chiamate della SIM non arrivano a CarDialer. */
@Composable
fun DefaultDialerBanner() {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    val prefs = remember { context.getSharedPreferences("ui", Context.MODE_PRIVATE) }
    var dismissed by remember { mutableStateOf(prefs.getBoolean(KEY_DISMISSED, false)) }
    val show = remember(tick) { !isDefaultDialer(context) && needsDefaultDialer(context) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { tick++ }
    if (!show || dismissed) return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(Icons.Filled.Phone, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(32.dp))
        Text(
            stringResource(R.string.default_dialer_banner),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.weight(1f),
        )
        FilledTonalButton(onClick = { runCatching { launcher.launch(defaultDialerIntent(context)) } }) {
            Text(stringResource(R.string.default_dialer_set))
        }
        IconButton(
            onClick = {
                dismissed = true
                prefs.edit().putBoolean(KEY_DISMISSED, true).apply()
            },
            modifier = Modifier.size(56.dp),
        ) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.voice_cancel)) }
    }
}

private const val KEY_DISMISSED = "default_dialer_banner_dismissed"
