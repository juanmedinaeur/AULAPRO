package com.aulapro.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Navy = Color(0xFF0D2B52)
private val Sky = Color(0xFF9CCBFF)

private val Light = lightColorScheme(
    primary = Navy,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E8FF),
    onPrimaryContainer = Navy,
    secondary = Color(0xFF2F6FB3),
    secondaryContainer = Color(0xFFE3F0FF),
    onSecondaryContainer = Navy,
    background = Color(0xFFF7F9FC),
    surface = Color(0xFFF7F9FC),
    surfaceContainerHighest = Color.White,
    surfaceContainer = Color(0xFFEDF3FB),
)

private val Dark = darkColorScheme(
    primary = Sky,
    onPrimary = Color(0xFF062042),
    primaryContainer = Color(0xFF1C4373),
    onPrimaryContainer = Color(0xFFD6E8FF),
    secondary = Sky,
    secondaryContainer = Color(0xFF223B5C),
    onSecondaryContainer = Color(0xFFD6E8FF),
    background = Color(0xFF0B1422),
    surface = Color(0xFF0B1422),
    surfaceContainerHighest = Color(0xFF16243A),
    surfaceContainer = Color(0xFF121E31),
)

@Composable
fun AulaProTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
