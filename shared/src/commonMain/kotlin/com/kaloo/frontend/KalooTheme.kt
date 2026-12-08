package com.kaloo.frontend

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val KalooBgDark = Color(0xFF0B1120)
val KalooSurface = Color(0xFF162032)
val KalooSurfaceVariant = Color(0xFF1E293B)
val KalooEmerald = Color(0xFF10B981)
val KalooOrange = Color(0xFFF97316)
val KalooTextPrimary = Color(0xFFF8FAFC)
val KalooTextSecondary = Color(0xFF94A3B8)
val KalooBorder = Color(0xFF334155)

private val KalooDarkColors = darkColorScheme(
    primary = KalooEmerald,
    onPrimary = Color(0xFF042F2E),
    secondary = KalooOrange,
    onSecondary = Color.White,
    background = KalooBgDark,
    onBackground = KalooTextPrimary,
    surface = KalooSurface,
    onSurface = KalooTextPrimary,
    surfaceVariant = KalooSurfaceVariant,
    onSurfaceVariant = KalooTextSecondary,
    outline = KalooBorder,
    error = Color(0xFFEF4444)
)

@Composable
fun KalooTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KalooDarkColors,
        content = content
    )
}