package com.cardialer.app.ui.theme

import androidx.annotation.StringRes
import com.cardialer.app.R

/** Famiglia di colori: la tonalità base e le sue varianti, dalla più chiara alla più scura. */
data class AccentFamily(@StringRes val name: Int, val variants: List<Long>) {
    val base: Long get() = variants[variants.size / 2]
}

/** Toni della palette Material, scelti per restare riconoscibili sia su tema scuro sia chiaro. */
val ACCENT_FAMILIES = listOf(
    AccentFamily(R.string.color_red, listOf(0xFFEF9A9A, 0xFFE57373, 0xFFF44336, 0xFFD32F2F, 0xFFB71C1C)),
    AccentFamily(R.string.color_orange, listOf(0xFFFFCC80, 0xFFFFB74D, 0xFFFF9800, 0xFFF57C00, 0xFFE65100)),
    AccentFamily(R.string.color_yellow, listOf(0xFFFFF59D, 0xFFFFEE58, 0xFFFFD600, 0xFFFBC02D, 0xFFF57F17)),
    AccentFamily(R.string.color_green, listOf(0xFFA5D6A7, 0xFF81C784, 0xFF66BB6A, 0xFF43A047, 0xFF2E7D32)),
    AccentFamily(R.string.color_teal, listOf(0xFF80CBC4, 0xFF4DB6AC, 0xFF26A69A, 0xFF00897B, 0xFF00695C)),
    AccentFamily(R.string.color_light_blue, listOf(0xFF81D4FA, 0xFF4FC3F7, 0xFF29B6F6, 0xFF039BE5, 0xFF0277BD)),
    AccentFamily(R.string.color_blue, listOf(0xFF90CAF9, 0xFF64B5F6, 0xFF2196F3, 0xFF1976D2, 0xFF0D47A1)),
    AccentFamily(R.string.color_indigo, listOf(0xFF9FA8DA, 0xFF7986CB, 0xFF5C6BC0, 0xFF3949AB, 0xFF1A237E)),
    AccentFamily(R.string.color_purple, listOf(0xFFCE93D8, 0xFFBA68C8, 0xFF9C27B0, 0xFF7B1FA2, 0xFF4A148C)),
    AccentFamily(R.string.color_pink, listOf(0xFFF48FB1, 0xFFF06292, 0xFFE91E63, 0xFFC2185B, 0xFF880E4F)),
    AccentFamily(R.string.color_brown, listOf(0xFFD7B19D, 0xFFBC8A6E, 0xFFA1887F, 0xFF8D6E63, 0xFF5D4037)),
    AccentFamily(R.string.color_silver, listOf(0xFFF5F5F5, 0xFFE0E0E0, 0xFFBDBDBD, 0xFF9E9E9E, 0xFF757575)),
)

fun familyOf(argb: Long): AccentFamily? = ACCENT_FAMILIES.firstOrNull { argb in it.variants }
