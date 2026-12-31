package org.marc.documents.editor.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0030AC),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF1A47D6),
    onPrimaryContainer = Color(0xFFC2CBFF),
    secondaryContainer = Color(0xFFAEBBFD),
    onSecondaryContainer = Color(0xFF3C4983),
    background = Color(0xFFFBF8FF),
    surface = Color(0xFFFBF8FF),
    surfaceDim = Color(0xFFDAD9E5),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F2FF),
    surfaceContainerHigh = Color(0xFFE8E7F3),
    onSurface = Color(0xFF1A1B23),
    onSurfaceVariant = Color(0xFF444655),
    outline = Color(0xFF747686),
    outlineVariant = Color(0xFFC4C5D7),
    error = Color(0xFFBA1A1A)
)

@Composable
fun DocumentsEditorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColorScheme,
        content = content
    )
}
