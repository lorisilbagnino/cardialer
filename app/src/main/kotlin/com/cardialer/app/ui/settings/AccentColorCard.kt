package com.cardialer.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cardialer.app.R
import com.cardialer.app.ui.theme.ACCENT_FAMILIES
import com.cardialer.app.ui.theme.contentColorFor
import com.cardialer.app.ui.theme.familyOf

/**
 * Scelta del colore d'accento: una riga di colori base; toccandone uno lo si applica e
 * compaiono sotto le sue varianti, dalla più chiara alla più scura.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccentColorCard(selected: Long, onSelect: (Long) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(familyOf(selected)?.name) }
    val family = ACCENT_FAMILIES.firstOrNull { it.name == expanded }

    SettingCard {
        Text(stringResource(R.string.settings_accent), style = MaterialTheme.typography.titleLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ACCENT_FAMILIES.forEach { f ->
                val name = stringResource(f.name)
                Swatch(
                    color = f.base,
                    size = 56.dp,
                    isSelected = selected in f.variants,
                    showCheck = false,
                    description = name,
                ) {
                    expanded = f.name
                    if (selected !in f.variants) onSelect(f.base)
                }
            }
        }
        if (family != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(family.name), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                family.variants.forEachIndexed { i, argb ->
                    Swatch(
                        color = argb,
                        size = 64.dp,
                        isSelected = argb == selected,
                        showCheck = true,
                        description = "${stringResource(family.name)} ${i + 1}",
                    ) { onSelect(argb) }
                }
            }
        }
    }
}

@Composable
private fun Swatch(
    color: Long,
    size: Dp,
    isSelected: Boolean,
    showCheck: Boolean,
    description: String,
    onClick: () -> Unit,
) {
    val c = Color(color)
    Box(
        Modifier
            .size(size)
            .semantics {
                contentDescription = description
                this.selected = isSelected
            }
            .border(
                width = if (isSelected) 3.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                shape = CircleShape,
            )
            .padding(if (isSelected) 6.dp else 3.dp)
            .clip(CircleShape)
            .background(c)
            .clickable(role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected && showCheck) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = contentColorFor(c), modifier = Modifier.size(size / 2))
        }
    }
}
