package org.marc.documents.editor.files

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Raccourci d'outil affiché en haut de l'écran Fichiers (style Xodo). */
data class ToolShortcut(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val onClick: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileManagerScreen(
    viewModel: FileManagerViewModel,
    onOpenDocument: (ManagedDocumentItem) -> Unit,
    onOpenToolbox: () -> Unit = {},
    onOpenScanner: () -> Unit = {},
    onOpenSign: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            val displayName = resolveDisplayName(context, it)
            val mimeType = context.contentResolver.getType(it)
            if (!isSupportedFile(displayName, mimeType)) {
                android.widget.Toast.makeText(
                    context,
                    "Format non supporté : $displayName",
                    android.widget.Toast.LENGTH_LONG
                ).show()
                return@let
            }
            try {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) { }
            viewModel.importPdf(
                uri = it,
                displayName = displayName,
                sizeBytes = resolveSizeBytes(context, it)
            )
        }
    }

    val shortcuts = listOf(
        ToolShortcut("Afficher &\nAnnoter", Icons.Outlined.Edit) {
            pdfPickerLauncher.launch(supportedMimeTypes)
        },
        ToolShortcut("Signer un\nPDF", Icons.Outlined.Draw) { onOpenSign() },
        ToolShortcut("Convertir\nen PDF", Icons.Outlined.SwapHoriz) { onOpenToolbox() },
        ToolShortcut("Fusionner\nles pages", Icons.Outlined.CallMerge) { onOpenToolbox() },
        ToolShortcut("Compresser\nPDF", Icons.Outlined.Compress) { onOpenToolbox() },
        ToolShortcut("Rogner le\nPDF", Icons.Outlined.Crop) { onOpenToolbox() },
        ToolShortcut("Importer", Icons.Outlined.Add) {
            pdfPickerLauncher.launch(supportedMimeTypes)
        }
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("Fichiers", style = MaterialTheme.typography.headlineMedium) },
                    actions = {
                        IconButton(onClick = { pdfPickerLauncher.launch(supportedMimeTypes) }) {
                            Icon(Icons.Outlined.Search, contentDescription = "Rechercher")
                        }
                        IconButton(onClick = { /* Settings */ }) {
                            Icon(Icons.Outlined.Settings, contentDescription = "Paramètres")
                        }
                    }
                )
                // Bandeau promo
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Importe tes documents pour les annoter",
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(vertical = 6.dp).fillMaxWidth(),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
                // Raccourcis d'outils
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(shortcuts) { shortcut ->
                        ShortcutCard(shortcut)
                    }
                }
                // Onglets de filtre
                ScrollableTabRow(
                    selectedTabIndex = FileSourceFilter.entries.indexOf(state.sourceFilter),
                    edgePadding = 0.dp,
                    divider = {}
                ) {
                    FileSourceFilter.entries.forEach { filter ->
                        Tab(
                            selected = state.sourceFilter == filter,
                            onClick = { viewModel.setSourceFilter(filter) },
                            text = { Text(filter.label) }
                        )
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = true,
                    onClick = { },
                    icon = { Icon(Icons.Outlined.Description, contentDescription = "Fichiers") },
                    label = { Text("Fichiers") }
                )
                NavigationBarItem(
                    selected = false,
                    onClick = onOpenToolbox,
                    icon = { Icon(Icons.Outlined.Build, contentDescription = "Boîte à outils") },
                    label = { Text("Boîte à outils") }
                )
                NavigationBarItem(
                    selected = false,
                    onClick = onOpenSign,
                    icon = { Icon(Icons.Outlined.Draw, contentDescription = "Signer") },
                    label = { Text("Signer") }
                )
                NavigationBarItem(
                    selected = false,
                    onClick = onOpenScanner,
                    icon = { Icon(Icons.Outlined.DocumentScanner, contentDescription = "Scanner") },
                    label = { Text("Scanner") }
                )
            }
        }
    ) { innerPadding ->
        val items = state.visibleItems
        if (items.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Outlined.FolderOff,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text("Aucun fichier", style = MaterialTheme.typography.headlineSmall)
                    Button(onClick = { pdfPickerLauncher.launch(supportedMimeTypes) }) {
                        Text("Importer un document")
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 160.dp),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize().padding(innerPadding)
            ) {
                items(items, key = { it.id }) { item ->
                    FileGridCard(
                        item = item,
                        onClick = { onOpenDocument(item) },
                        onToggleFavorite = { viewModel.toggleFavorite(item.id) },
                        onDelete = { viewModel.removeItem(item.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ShortcutCard(shortcut: ToolShortcut) {
    Column(
        modifier = Modifier
            .width(100.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable { shortcut.onClick() }
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = shortcut.icon,
            contentDescription = shortcut.label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp)
        )
        Text(
            text = shortcut.label,
            style = MaterialTheme.typography.labelSmall,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FileGridCard(
    item: ManagedDocumentItem,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Vignette / icône
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = when (resolveFileKind(item.name, null)) {
                    FileKind.PDF -> Icons.Outlined.PictureAsPdf
                    FileKind.IMAGE -> Icons.Outlined.Image
                    FileKind.TEXT -> Icons.Outlined.Description
                    FileKind.WORD -> Icons.Outlined.Description
                    FileKind.EXCEL -> Icons.Outlined.TableChart
                    else -> Icons.Outlined.InsertDriveFile
                },
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
        Text(
            text = item.name,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = item.modifiedLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (!item.isFolder) {
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = if (item.isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = "Favori",
                        modifier = Modifier.size(16.dp),
                        tint = if (item.isFavorite) Color(0xFFEAB308) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(24.dp)
            ) {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = "Supprimer",
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
