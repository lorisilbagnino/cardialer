package com.cardialer.app.ui

import com.cardialer.app.ui.common.DefaultDialerBanner
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import com.cardialer.app.voice.VoiceDialActivity
import com.cardialer.app.update.UpdateBanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cardialer.app.MainViewModel
import com.cardialer.app.R
import com.cardialer.app.ui.favorites.FavoritesScreen
import com.cardialer.app.ui.recents.RecentsScreen
import com.cardialer.app.ui.contacts.ContactsScreen
import com.cardialer.app.ui.keypad.KeypadScreen
import com.cardialer.app.ui.settings.SettingsScreen
import com.cardialer.core.model.AppSettings

enum class Destination(@StringRes val label: Int, val icon: ImageVector) {
    FAVORITES(R.string.nav_favorites, Icons.Filled.Star),
    RECENTS(R.string.nav_recents, Icons.Filled.History),
    CONTACTS(R.string.nav_contacts, Icons.Filled.Contacts),
    KEYPAD(R.string.nav_keypad, Icons.Filled.Dialpad),
    SETTINGS(R.string.nav_settings, Icons.Filled.Settings),
}

/**
 * Struttura principale: barra di navigazione laterale in orizzontale (il caso tipico delle
 * autoradio 2DIN), in basso sugli schermi verticali.
 */
@Composable
fun AppScaffold(settings: AppSettings, viewModel: MainViewModel) {
    var current by rememberSaveable { mutableStateOf(Destination.FAVORITES) }
    val dialRequest by viewModel.dialRequest.collectAsStateWithLifecycle()
    val missed by viewModel.missedCount.collectAsStateWithLifecycle()
    val openRecents by viewModel.openRecents.collectAsStateWithLifecycle()
    LaunchedEffect(openRecents) { if (openRecents > 0) current = Destination.RECENTS }
    var keypadInitial by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(dialRequest) {
        dialRequest?.let {
            keypadInitial = it
            current = Destination.KEYPAD
            viewModel.consumeDialRequest()
        }
    }

    // La Surface imposta anche il colore del testo predefinito (LocalContentColor).
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    // La tastiera copre la barra di navigazione senza ridurla: lo spazio per la tastiera lo
    // lasciano solo i contenuti (imePadding), così liste e campi restano visibili.
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
        val content = @Composable { modifier: Modifier ->
            Column(modifier.imePadding()) {
                UpdateBanner()
                DefaultDialerBanner()
                Box(Modifier.weight(1f).fillMaxWidth()) {
                when (current) {
                    Destination.FAVORITES -> FavoritesScreen()
                    Destination.RECENTS -> RecentsScreen()
                    Destination.CONTACTS -> ContactsScreen()
                    Destination.KEYPAD -> KeypadScreen(initialNumber = keypadInitial)
                    Destination.SETTINGS -> SettingsScreen(settings, viewModel)
                }
                }
            }
        }

        if (maxWidth >= maxHeight) {
            Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .fillMaxHeight()
                        .width(128.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Destination.entries.forEach { dest ->
                        if (dest == Destination.SETTINGS) VoiceNavItem(Modifier.fillMaxWidth().weight(1f))
                        NavItem(dest, dest == current, { current = dest }, Modifier.fillMaxWidth().weight(1f), badge = if (dest == Destination.RECENTS) missed else 0)
                    }
                }
                content(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                content(Modifier.weight(1f).fillMaxWidth())
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(96.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Destination.entries.forEach { dest ->
                        if (dest == Destination.SETTINGS) VoiceNavItem(Modifier.fillMaxHeight().weight(1f))
                        NavItem(dest, dest == current, { current = dest }, Modifier.fillMaxHeight().weight(1f), badge = if (dest == Destination.RECENTS) missed else 0)
                    }
                }
            }
        }
    }
    }
}

/** Pulsante della chiamata vocale, evidenziato col colore d'accento. */
@Composable
private fun VoiceNavItem(modifier: Modifier) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button) {
                context.startActivity(Intent(context, VoiceDialActivity::class.java))
            }
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(colors.primary), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Mic, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(32.dp))
        }
        Text(
            stringResource(R.string.voice_dial_short),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NavItem(dest: Destination, selected: Boolean, onClick: () -> Unit, modifier: Modifier, badge: Int = 0) {
    val colors = MaterialTheme.colorScheme
    val tint = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) colors.secondaryContainer else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        BadgedBox(
            badge = {
                if (badge > 0) {
                    Badge(containerColor = MaterialTheme.colorScheme.error) {
                        Text(if (badge > 99) "99+" else badge.toString(), style = MaterialTheme.typography.labelMedium)
                    }
                }
            },
        ) {
            Icon(dest.icon, contentDescription = null, tint = tint, modifier = Modifier.size(36.dp))
        }
        Text(
            stringResource(dest.label),
            color = tint,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
