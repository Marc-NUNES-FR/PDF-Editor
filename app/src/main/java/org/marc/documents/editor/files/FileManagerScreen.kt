package org.marc.documents.editor.files

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileManagerScreen(
    viewModel: FileManagerViewModel,
    onOpenDocument: (ManagedDocumentItem) -> Unit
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
            // Prendre la permission persistable pour rouvrir le fichier après redémarrage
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

    Row(modifier = Modifier.fillMaxSize()) {
        NavigationRail(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.width(220.dp).fillMaxHeight()
        ) {
            Spacer(Modifier.height(12.dp))
            FileSourceFilter.entries.forEach { filter ->
                NavigationRailItem(
                    selected = state.sourceFilter == filter,
                    onClick = { viewModel.setSourceFilter(filter) },
                    icon = {
                        val icon = when (filter) {
                            FileSourceFilter.ALL -> Icons.Outlined.Folder
                            FileSourceFilter.RECENT -> Icons.Outlined.Schedule
                            FileSourceFilter.FAVORITES -> Icons.Outlined.StarOutline
                            FileSourceFilter.FOLDERS -> Icons.Outlined.FolderOpen
                        }
                        Icon(icon, contentDescription = filter.label)
                    },
                    label = { Text(filter.label) }
                )
            }
        }

        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Scaffold(
            modifier = Modifier.weight(1f),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            topBar = {
                TopAppBar(
                    title = { Text(state.sourceFilter.label) },
                    actions = {
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = viewModel::updateSearch,
                            placeholder = { Text("Rechercher...") },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                            modifier = Modifier.width(260.dp).padding(end = 8.dp)
                        )
                        IconButton(onClick = viewModel::toggleGridView) {
                            Icon(
                                imageVector = if (state.isGridView) Icons.Outlined.ViewList
                                else Icons.Outlined.GridView,
                                contentDescription = "Changer d'affichage"
                            )
                        }
                        Button(
                            onClick = { pdfPickerLauncher.launch(supportedMimeTypes) },
                            modifier = Modifier.padding(end = 12.dp)
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                    }
                )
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
                            Text("Importer un PDF")
                        }
                    }
                }
            } else if (state.isGridView) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 220.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize().padding(innerPadding)
                ) {
                    items(items, key = { it.id }) { item ->
                        FileRowCard(
                            item = item,
                            onClick = { onOpenDocument(item) },
                            onToggleFavorite = { viewModel.toggleFavorite(item.id) },
                            onDelete = { viewModel.removeItem(item.id) }
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxSize().padding(innerPadding)
                ) {
                    items(items, key = { it.id }) { item ->
                        FileRowCard(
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
}

@Composable
private fun FileRowCard(
    item: ManagedDocumentItem,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = if (item.isFolder) Icons.Outlined.Folder
            else when (resolveFileKind(item.name, null)) {
                FileKind.PDF -> Icons.Outlined.PictureAsPdf
                FileKind.IMAGE -> Icons.Outlined.Image
                FileKind.TEXT -> Icons.Outlined.Description
                FileKind.WORD -> Icons.Outlined.Description
                FileKind.EXCEL -> Icons.Outlined.TableChart
                FileKind.POWERPOINT -> Icons.Outlined.Slideshow
                FileKind.ARCHIVE -> Icons.Outlined.Archive
                FileKind.OTHER -> Icons.Outlined.InsertDriveFile
            },
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.modifiedLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!item.isFolder) {
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (item.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarOutline,
                    contentDescription = "Favori"
                )
            }
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Supprimer")
        }
    }
}
