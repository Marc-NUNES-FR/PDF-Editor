package org.marc.documents.editor.annotator

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Palette de couleurs pour le texte. */
val textColorPalette = listOf(
    Color(0xFF111827),
    Color(0xFF2563EB),
    Color(0xFFDC2626),
    Color(0xFFEAB308),
    Color(0xFF16A34A),
    Color(0xFF9333EA)
)

/** Dialogue d'édition d'une annotation texte : contenu, taille, couleur, police. */
@Composable
fun TextStyleEditDialog(
    annotation: TextAnnotation,
    onSave: (TextAnnotation) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(annotation.text) }
    var textSize by remember { mutableStateOf(annotation.textSizeSp) }
    var color by remember { mutableStateOf(annotation.color) }
    var fontFamily by remember { mutableStateOf(annotation.fontFamily) }
    var bold by remember { mutableStateOf(annotation.bold) }
    var italic by remember { mutableStateOf(annotation.italic) }

    val fontOptions = listOf("Default", "Serif", "Monospace")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Modifier le texte") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Texte") },
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Taille : ${textSize.toInt()} sp", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = textSize,
                    onValueChange = { textSize = it },
                    valueRange = 8f..72f
                )

                Text("Couleur", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    textColorPalette.forEach { c ->
                        val selected = c == color
                        Surface(
                            shape = CircleShape,
                            border = BorderStroke(
                                width = 2.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .size(28.dp)
                                .clickable { color = c }
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(4.dp)
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(c)
                            )
                        }
                    }
                }

                Text("Police", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    fontOptions.forEach { font ->
                        FilterChip(
                            selected = fontFamily == font,
                            onClick = { fontFamily = font },
                            label = { Text(font) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Gras")
                    Switch(checked = bold, onCheckedChange = { bold = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Italique")
                    Switch(checked = italic, onCheckedChange = { italic = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        annotation.copy(
                            text = text,
                            textSizeSp = textSize,
                            color = color,
                            fontFamily = fontFamily,
                            bold = bold,
                            italic = italic
                        )
                    )
                }
            ) {
                Text("ENREGISTRER")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) {
                    Text("SUPPRIMER", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) {
                    Text("ANNULER")
                }
            }
        }
    )
}
