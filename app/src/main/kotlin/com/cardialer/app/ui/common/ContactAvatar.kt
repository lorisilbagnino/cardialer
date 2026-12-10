package com.cardialer.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.cardialer.core.model.Contact
import kotlin.math.abs

private val AVATAR_COLORS = listOf(
    0xFF5C6BC0, 0xFF26A69A, 0xFFEF6C00, 0xFF8E24AA, 0xFF43A047,
    0xFF1E88E5, 0xFFD81B60, 0xFF6D4C41, 0xFF00838F, 0xFF7CB342,
).map { Color(it) }

/**
 * Iniziali del nome: prima lettera della prima e dell'ultima parola ("Mario Rossi" → "MR").
 * Le parole tra parentesi o senza lettere non contano; `null` se il nome non ha lettere
 * (per esempio è un numero di telefono), così non si mostra una cifra.
 */
fun initialsOf(name: String): String? {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val letters = words
        .filter { it.first() != '(' && it.first() != '[' }
        .map { w -> w.trimStart { !it.isLetterOrDigit() } }
        .filter { it.firstOrNull()?.isLetter() == true }
        .map { it.first() }
        .ifEmpty { words.mapNotNull { w -> w.firstOrNull(Char::isLetter) } }
    return when {
        letters.isEmpty() -> null
        letters.size == 1 -> letters[0].uppercase()
        else -> (letters.first().uppercase() + letters.last().uppercase())
    }
}

/** Foto del contatto, o le iniziali su un colore ricavato dal nome. */
@Composable
fun ContactAvatar(contact: Contact, size: Dp = 56.dp, modifier: Modifier = Modifier) {
    val placeholder = @Composable {
        Box(
            Modifier.size(size).clip(CircleShape)
                .background(AVATAR_COLORS[abs(contact.key.hashCode()) % AVATAR_COLORS.size]),
            contentAlignment = Alignment.Center,
        ) {
            val initials = initialsOf(contact.displayName)
            if (initials != null) {
                Text(initials, color = Color.White, fontWeight = FontWeight.Medium, fontSize = (size.value * 0.38f).sp)
            } else {
                Icon(Icons.Filled.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.6f))
            }
        }
    }
    if (contact.photoUri == null) {
        Box(modifier) { placeholder() }
    } else {
        SubcomposeAsyncImage(
            model = contact.photoUri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.size(size).clip(CircleShape),
            loading = { placeholder() },
            error = { placeholder() },
        )
    }
}
