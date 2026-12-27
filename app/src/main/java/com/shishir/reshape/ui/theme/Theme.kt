/*
 * ReShape — PDF & Image Toolkit
 * Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 * Unauthorized copying or redistribution of this code is prohibited.
 */
package com.shishir.reshape.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val BrandRed = Color(0xFFE53935)
val BrandRedDark = Color(0xFFFF8A80)

private val LightColors = lightColorScheme(
    primary = Color(0xFFE53935),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFEBEE),
    onPrimaryContainer = Color(0xFFB71C1C),
    secondary = Color(0xFF5C5F66),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF1F2F5),
    onSecondaryContainer = Color(0xFF33363B),
    background = Color(0xFFFAFAFB),
    onBackground = Color(0xFF1A1B1E),
    surface = Color.White,
    onSurface = Color(0xFF1A1B1E),
    surfaceVariant = Color(0xFFF3F4F6),
    onSurfaceVariant = Color(0xFF5C5F66),
    outline = Color(0xFFE3E4E8),
    outlineVariant = Color(0xFFEDEEF1),
    error = Color(0xFFBA1A1A),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFF8A80),
    onPrimary = Color(0xFF4A0E0A),
    primaryContainer = Color(0xFF5C1A16),
    onPrimaryContainer = Color(0xFFFFDAD5),
    secondary = Color(0xFFB9BBC2),
    onSecondary = Color(0xFF22242A),
    secondaryContainer = Color(0xFF2A2B31),
    onSecondaryContainer = Color(0xFFDDDEE4),
    background = Color(0xFF101014),
    onBackground = Color(0xFFECECF1),
    surface = Color(0xFF17171C),
    onSurface = Color(0xFFECECF1),
    surfaceVariant = Color(0xFF232329),
    onSurfaceVariant = Color(0xFFB4B6BE),
    outline = Color(0xFF3A3A42),
    outlineVariant = Color(0xFF2B2B32),
    error = Color(0xFFFFB4AB),
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ReShapeTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        shapes = AppShapes,
        content = content,
    )
}
