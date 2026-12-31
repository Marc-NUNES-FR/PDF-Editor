package org.marc.documents.editor.annotator

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val stylePanelColors = listOf(
    Color.Black, Color(0xFF2563EB), Color(0xFFDC2626),
    Color(0xFF16A34A), Color(0xFFEA580C), Color(0xFF9333EA),
    Color(0xFF6B7280), Color.White
)

private val presetStyles = listOf(
    Triple(Color.Black, Color.White, 16f),
    Triple(Color(0xFFDC2626), Color.White, 16f),
    Triple(Color(0xFF2563EB), Color(0xFFDBEAFE), 20f),
    Triple(Color.White, Color.Black, 16f)
)

@Composable
fun TextStylePanel(
    annotation: TextAnnotation,
    onDismiss: () -> Unit,
    onUpdate: (TextAnnotation) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // En-tête
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Style", style = MaterialTheme.typography.titleLarge)
            IconButton(onClick = onDismiss) {
                Icon(Icons.Filled.Close, contentDescription = "Fermer")
            }
        }

        // Couleur du texte
        StyleSection(label = "Couleur du texte") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                stylePanelColors.forEach { color ->
                    ColorSwatch(
                        color = color,
                        selected = annotation.color == color,
                        onClick = { onUpdate(annotation.copy(color = color)) }
                    )
                }
            }
        }

        // Couleur de bordure
        StyleSection(label = "Couleur de bordure") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ColorSwatch(
                    color = Color.Transparent,
                    selected = annotation.borderColor == null,
                    showDiagonal = true,
                    onClick = { onUpdate(annotation.copy(borderColor = null)) }
                )
                stylePanelColors.forEach { color ->
                    ColorSwatch(
                        color = color,
                        selected = annotation.borderColor == color,
                        onClick = { onUpdate(annotation.copy(borderColor = color)) }
                    )
                }
            }
        }

        // Couleur de fond
        StyleSection(label = "Couleur de fond") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ColorSwatch(
                    color = Color.Transparent,
                    selected = annotation.fillColor == null,
                    showDiagonal = true,
                    onClick = { onUpdate(annotation.copy(fillColor = null)) }
                )
                stylePanelColors.forEach { color ->
                    ColorSwatch(
                        color = color,
                        selected = annotation.fillColor == color,
                        onClick = { onUpdate(annotation.copy(fillColor = color)) }
                    )
                }
            }
        }

        // Trait (épaisseur bordure)
        StyleSection(label = "Trait") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Slider(
                    value = annotation.borderWidthDp,
                    onValueChange = { onUpdate(annotation.copy(borderWidthDp = it)) },
                    valueRange = 0f..6f,
                    modifier = Modifier.weight(1f)
                )
                Text("${annotation.borderWidthDp.toInt()} pt", fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
            }
        }

        // Taille du texte
        StyleSection(label = "Taille du texte") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Slider(
                    value = annotation.textSizeSp,
                    onValueChange = { onUpdate(annotation.copy(textSizeSp = it)) },
                    valueRange = 8f..72f,
                    modifier = Modifier.weight(1f)
                )
                Text("${annotation.textSizeSp.toInt()} pt", fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
            }
        }

        // Opacité
        StyleSection(label = "Opacité") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Slider(
                    value = annotation.opacity,
                    onValueChange = { onUpdate(annotation.copy(opacity = it)) },
                    valueRange = 0.1f..1f,
                    modifier = Modifier.weight(1f)
                )
                Text("${(annotation.opacity * 100).toInt()} %", fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
            }
        }

        // Police de caractères
        StyleSection(label = "Police de caractères") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Default" to "Aa", "Serif" to "Aa", "Monospace" to "Aa").forEach { (font, label) ->
                    val active = annotation.fontFamily == font
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(
                                if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable { onUpdate(annotation.copy(fontFamily = font)) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, fontSize = 14.sp, color = if (active) Color.White else Color.Black)
                    }
                }
            }
        }

        // Alignement horizontal
        StyleSection(label = "Alignement horizontal") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Gauche", "Centre", "Droite").forEachIndexed { index, label ->
                    val active = annotation.horizontalAlign == index
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(
                                if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable { onUpdate(annotation.copy(horizontalAlign = index)) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            when (index) {
                                0 -> "≡"
                                1 -> "≡"
                                2 -> "≡"
                                else -> "≡"
                            },
                            fontSize = 16.sp,
                            color = if (active) Color.White else Color.Black
                        )
                    }
                }
            }
        }

        // Alignement vertical
        StyleSection(label = "Alignement vertical") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Haut", "Centre", "Bas").forEachIndexed { index, label ->
                    val active = annotation.verticalAlign == index
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(
                                if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable { onUpdate(annotation.copy(verticalAlign = index)) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            when (index) {
                                0 -> "↑"
                                1 -> "↕"
                                2 -> "↓"
                                else -> "↕"
                            },
                            fontSize = 16.sp,
                            color = if (active) Color.White else Color.Black
                        )
                    }
                }
            }
        }

        // Préréglages
        StyleSection(label = "Préréglages") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                presetStyles.forEach { (fg, bg, size) ->
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(bg, RoundedCornerShape(6.dp))
                            .border(1.dp, Color.LightGray, RoundedCornerShape(6.dp))
                            .clickable {
                                onUpdate(annotation.copy(color = fg, fillColor = bg, textSizeSp = size))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("T", fontSize = 20.sp, color = fg)
                    }
                }
            }
        }
    }
}

@Composable
private fun StyleSection(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

@Composable
private fun ColorSwatch(
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
    showDiagonal: Boolean = false
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .background(color, RoundedCornerShape(50))
            .then(
                if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(50))
                else Modifier.border(1.dp, Color.LightGray, RoundedCornerShape(50))
            )
            .clickable { onClick() }
    ) {
        if (showDiagonal) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("∕", fontSize = 16.sp, color = Color(0xFFDC2626))
            }
        }
    }
}
