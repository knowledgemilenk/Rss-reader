package com.vigil.reader.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Light = lightColorScheme(
    primary = Color(0xFF006A66), onPrimary = Color.White,
    primaryContainer = Color(0xFF9DF2EB), onPrimaryContainer = Color(0xFF00201E),
    secondary = Color(0xFF4A6361), secondaryContainer = Color(0xFFCCE8E5), onSecondaryContainer = Color(0xFF051F1E),
    tertiary = Color(0xFF8A4F00), tertiaryContainer = Color(0xFFFFDCBE), onTertiaryContainer = Color(0xFF2C1600),
    background = Color(0xFFF8FAF9), surface = Color(0xFFF8FAF9),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF1F4F3), surfaceContainer = Color(0xFFEBEFEE),
    surfaceContainerHigh = Color(0xFFE6E9E8), surfaceContainerHighest = Color(0xFFE0E3E2),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF6FDBD3), onPrimary = Color(0xFF003734),
    primaryContainer = Color(0xFF00504C), onPrimaryContainer = Color(0xFF9DF2EB),
    secondary = Color(0xFFB0CCC9), secondaryContainer = Color(0xFF324B49), onSecondaryContainer = Color(0xFFCCE8E5),
    tertiary = Color(0xFFFFB870), tertiaryContainer = Color(0xFF693C00), onTertiaryContainer = Color(0xFFFFDCBE),
    background = Color(0xFF0F1413), surface = Color(0xFF0F1413),
    surfaceContainerLowest = Color(0xFF0A0F0E), surfaceContainerLow = Color(0xFF171D1C), surfaceContainer = Color(0xFF1B2120),
    surfaceContainerHigh = Color(0xFF252B2A), surfaceContainerHighest = Color(0xFF303635),
)

private fun ColorScheme.black() = copy(
    background = Color.Black, surface = Color.Black,
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0B0B0B), surfaceContainer = Color(0xFF101010),
    surfaceContainerHigh = Color(0xFF161616), surfaceContainerHighest = Color(0xFF1E1E1E),
)

@Immutable
data class Signal(val kev: Color, val onKev: Color, val watch: Color, val onWatch: Color)

val LocalSignal = staticCompositionLocalOf { Signal(Color.Red, Color.White, Color.Yellow, Color.Black) }
val LocalDark = staticCompositionLocalOf { false }

@Composable
fun VigilTheme(theme: Int, dynamic: Boolean, content: @Composable () -> Unit) {
    val dark = when (theme) { 1 -> false; 2, 3 -> true; else -> isSystemInDarkTheme() }
    val ctx = LocalContext.current
    var scheme = when {
        dynamic && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> Dark
        else -> Light
    }
    if (theme == 3) scheme = scheme.black()
    val signal = if (dark) Signal(Color(0xFFFFB4AB), Color(0xFF690005), Color(0xFFFFD166), Color(0xFF3A2A00))
    else Signal(Color(0xFFBA1A1A), Color.White, Color(0xFF8A5A00), Color.White)
    androidx.compose.runtime.CompositionLocalProvider(LocalSignal provides signal, LocalDark provides dark) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
