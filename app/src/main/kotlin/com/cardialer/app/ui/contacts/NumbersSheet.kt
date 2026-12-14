package com.cardialer.app.ui.contacts

import com.cardialer.app.ui.common.displayNumber
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cardialer.app.R
import com.cardialer.app.ui.common.ContactAvatar
import com.cardialer.app.ui.common.numberTypeLabel
import com.cardialer.app.ui.theme.CallGreen
import com.cardialer.core.model.Contact

/**
 * Tutti i numeri di un contatto (pressione prolungata). Tocco sulla riga = chiama quel numero;
 * stella = lo imposta come numero del tap singolo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NumbersSheet(
    contact: Contact,
    onDismiss: () -> Unit,
    onCall: (String) -> Unit,
    onSetDefault: (String) -> Unit,
    /** `null` = non mostrare il pulsante dei preferiti. */
    isFavorite: Boolean? = null,
    onToggleFavorite: () -> Unit = {},
) {
    val default = contact.defaultNumber
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ContactAvatar(contact, size = 64.dp)
                Text(
                    contact.displayName,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isFavorite != null) {
                    FilledTonalButton(onClick = onToggleFavorite, modifier = Modifier.heightIn(min = 56.dp)) {
                        Icon(
                            if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            stringResource(if (isFavorite) R.string.favorite_remove else R.string.favorite_add),
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
            contact.numbers.forEach { number ->
                val isDefault = number == default
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 80.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable(role = Role.Button) { onCall(number.number) }
                        .padding(start = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(Modifier.size(48.dp).clip(CircleShape).background(CallGreen), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(displayNumber(number.number), style = MaterialTheme.typography.titleLarge)
                        Text(
                            numberTypeLabel(number) + if (isDefault) " · " + stringResource(R.string.number_default) else "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isDefault) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (contact.numbers.size > 1) {
                        Box(
                            Modifier
                                .size(80.dp)
                                .clickable(enabled = !isDefault, role = Role.Button) { onSetDefault(number.number) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (isDefault) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                contentDescription = stringResource(R.string.number_set_default),
                                tint = if (isDefault) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
