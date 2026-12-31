package org.marc.documents.editor.fillandsign

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun StampsDialog(
    state: FillAndSignUiState,
    onSelectStamp: (StampPreset) -> Unit,
    onOpenCustomBuilder: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("STANDARD", "PERSONNALISÉ")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Timbres")
                IconButton(onClick = onOpenCustomBuilder) {
                    Icon(Icons.Outlined.Add, contentDescription = "Nouveau tampon")
                }
            }
        },
        text = {
            Column(modifier = Modifier.heightIn(max = 420.dp)) {
                TabRow(selectedTabIndex = selectedTab) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = { Text(title) }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                val itemsList = if (selectedTab == 0) state.standardStamps else state.customStamps
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(itemsList, key = { it.id }) { stamp ->
                        Surface(
                            onClick = { onSelectStamp(stamp) },
                            shape = RoundedCornerShape(6.dp),
                            color = stamp.backgroundColor,
                            border = BorderStroke(1.dp, stamp.contentColor.copy(alpha = 0.5f))
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stamp.text,
                                    color = stamp.contentColor,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("FERMER") }
        }
    )
}

@Composable
fun CustomStampDialog(
    onSave: (String, Color, Color, StampShape, Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf("") }
    var includeDate by remember { mutableStateOf(false) }
    var includeTime by remember { mutableStateOf(false) }
    var selectedShape by remember { mutableStateOf(StampShape.RECTANGLE) }

    val colorPairs = listOf(
        Color(0xFFDCEFD8) to Color(0xFF2E6B24),
        Color(0xFFFFDAD6) to Color(0xFF93000A),
        Color(0xFFE3EBFF) to Color(0xFF1A47D6),
        Color(0xFFFEF08A) to Color(0xFF111827),
        Color(0xFF6750A4) to Color(0xFFFFFFFF),
        Color(0xFFC2410C) to Color(0xFFFFFFFF)
    )
    var selectedColorIndex by remember { mutableIntStateOf(1) }
    val (bg, fg) = colorPairs[selectedColorIndex]

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nouveau tampon personnalisé") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = bg,
                    border = BorderStroke(1.dp, fg.copy(alpha = 0.5f)),
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(
                        text = text.ifBlank { "Entrez le texte du tampon" },
                        color = fg,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("Entrez le texte du tampon") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Date")
                    Switch(checked = includeDate, onCheckedChange = { includeDate = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Temps")
                    Switch(checked = includeTime, onCheckedChange = { includeTime = it })
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    colorPairs.forEachIndexed { idx, (swatchBg, swatchFg) ->
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(swatchBg)
                                .clickable { selectedColorIndex = idx },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("A", color = swatchFg, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (text.isNotBlank()) {
                        onSave(text.trim(), bg, fg, selectedShape, includeDate, includeTime)
                    }
                }
            ) {
                Text("ENREGISTRER")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ANNULER") }
        }
    )
}
