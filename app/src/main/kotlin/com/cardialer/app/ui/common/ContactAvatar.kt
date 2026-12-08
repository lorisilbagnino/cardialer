package com.cardialer.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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

fun initialsOf(name: String): String {
    val words = name.trim().split(' ').filter { it.isNotEmpty() && it.first().isLetterOrDigit() }
    return when {
        words.isEmpty() -> "#"
        words.size == 1 -> words[0].take(1).uppercase()
        else -> (words.first().take(1) + words.last().take(1)).uppercase()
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
            Text(
                initialsOf(contact.displayName),
                color = Color.White,
                fontWeight = FontWeight.Medium,
                fontSize = (size.value * 0.38f).sp,
            )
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
