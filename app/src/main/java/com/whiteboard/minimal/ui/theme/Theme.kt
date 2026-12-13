package com.whiteboard.minimal.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.whiteboard.minimal.data.CanvasTheme

/** Pure black canvas theme with a subtle charcoal surface for floating controls. */
private val BlackColorScheme = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF262626),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFB3B3B3),
    onSecondary = Color.Black,
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF1A1A1A),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF262626),
    onSurfaceVariant = Color(0xFFD9D9D9),
    outline = Color(0xFF3A3A3A),
    outlineVariant = Color(0xFF2A2A2A),
    error = Color(0xFFFF6B6B),
    onError = Color.Black,
    scrim = Color(0xCC000000),
)

/** Pure white canvas theme with a soft grey surface for floating controls. */
private val WhiteColorScheme = lightColorScheme(
    primary = Color.Black,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6E6E6),
    onPrimaryContainer = Color.Black,
    secondary = Color(0xFF5A5A5A),
    onSecondary = Color.White,
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF000000),
    surface = Color(0xFFF2F2F2),
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFE8E8E8),
    onSurfaceVariant = Color(0xFF2B2B2B),
    outline = Color(0xFFC8C8C8),
    outlineVariant = Color(0xFFDDDDDD),
    error = Color(0xFFD32F2F),
    onError = Color.White,
    scrim = Color(0x66000000),
)

@Composable
fun WhiteboardTheme(
    theme: CanvasTheme,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (theme == CanvasTheme.BLACK) BlackColorScheme else WhiteColorScheme,
        content = content,
    )
}
