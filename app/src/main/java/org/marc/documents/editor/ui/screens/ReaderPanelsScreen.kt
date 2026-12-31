package org.marc.documents.editor.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

enum class ReaderNavTab { SIGNETS, PLAN, ANNOTATIONS }

data class OutlineEntry(val id: String, val title: String, val page: Int)
data class BookmarkEntry(val id: String, val title: String, val page: Int)
data class AnnotationEntry(val id: String, val type: String, val text: String, val page: Int)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderNavigationSideSheet(
    outline: List<OutlineEntry>,
    bookmarks: List<BookmarkEntry>,
    annotations: List<AnnotationEntry>,
    onNavigateToPage: (Int) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(ReaderNavTab.PLAN) }
    var searchVisible by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var editMode by remember { mutableStateOf(false) }

    ModalDrawerSheet(modifier = Modifier.width(360.dp)) {
        // Barre supérieure du panneau
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row {
                IconButton(onClick = { searchVisible = !searchVisible }) {
                    Icon(Icons.Outlined.Search, contentDescription = "Rechercher")
                }
                IconButton(onClick = { /* Tout réduire / développer */ }) {
                    Icon(Icons.Outlined.UnfoldLess, contentDescription = "Tout réduire")
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { editMode = !editMode }) {
                    Text(if (editMode) "TERMINÉ" else "MODIFIER")
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Fermer")
                }
            }
        }

        if (searchVisible) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Filtrer...") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }

        // Onglets Signets / Plan / Annotations
        TabRow(selectedTabIndex = selectedTab.ordinal) {
            Tab(
                selected = selectedTab == ReaderNavTab.SIGNETS,
                onClick = { selectedTab = ReaderNavTab.SIGNETS },
                icon = { Icon(Icons.Outlined.BookmarkBorder, contentDescription = "Signets") }
            )
            Tab(
                selected = selectedTab == ReaderNavTab.PLAN,
                onClick = { selectedTab = ReaderNavTab.PLAN },
                icon = { Icon(Icons.Outlined.FormatListBulleted, contentDescription = "Plan") }
            )
            Tab(
                selected = selectedTab == ReaderNavTab.ANNOTATIONS,
                onClick = { selectedTab = ReaderNavTab.ANNOTATIONS },
                icon = { Icon(Icons.Outlined.Comment, contentDescription = "Annotations") }
            )
        }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            when (selectedTab) {
                ReaderNavTab.PLAN -> {
                    val filtered = outline.filter { it.title.contains(query, ignoreCase = true) }
                    items(filtered, key = { it.id }) { entry ->
                        ListItem(
                            headlineContent = { Text(entry.title) },
                            trailingContent = { Text(entry.page.toString()) },
                            modifier = Modifier.clickable { onNavigateToPage(entry.page) }
                        )
                        HorizontalDivider()
                    }
                }
                ReaderNavTab.SIGNETS -> {
                    val filtered = bookmarks.filter { it.title.contains(query, ignoreCase = true) }
                    items(filtered, key = { it.id }) { bm ->
                        ListItem(
                            leadingContent = {
                                Icon(Icons.Outlined.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            },
                            headlineContent = { Text(bm.title) },
                            trailingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(bm.page.toString())
                                    if (editMode) {
                                        IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Supprimer", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.clickable { onNavigateToPage(bm.page) }
                        )
                        HorizontalDivider()
                    }
                }
                ReaderNavTab.ANNOTATIONS -> {
                    val filtered = annotations.filter {
                        it.text.contains(query, ignoreCase = true) || it.type.contains(query, ignoreCase = true)
                    }
                    items(filtered, key = { it.id }) { ann ->
                        ListItem(
                            overlineContent = { Text(ann.type, color = MaterialTheme.colorScheme.primary) },
                            headlineContent = { Text(ann.text) },
                            trailingContent = { Text("p.${ann.page}") },
                            modifier = Modifier.clickable { onNavigateToPage(ann.page) }
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
fun MoreOptionsDrawerContent(
    documentTitle: String,
    isFavorite: Boolean,
    isReadingMode: Boolean,
    onToggleFavorite: () -> Unit,
    onToggleReadingMode: (Boolean) -> Unit,
    onOpenAllTools: () -> Unit,
    onActionSelected: (String) -> Unit
) {
    val quickTools = listOf(
        "Aplatir le PDF" to Icons.Outlined.LayersClear,
        "Signer un PDF" to Icons.Outlined.Draw,
        "Extraire des pages" to Icons.Outlined.ContentCut,
        "Compresser PDF" to Icons.Outlined.Compress
    )

    val menuActions = listOf(
        "Partager" to Icons.Outlined.Share,
        "Exporter au format Office" to Icons.Outlined.Description,
        "Exporter les pages annotées" to Icons.Outlined.IosShare,
        "Exporter" to Icons.Outlined.FileUpload,
        "Imprimer" to Icons.Outlined.Print,
        "Modifier les pages" to Icons.Outlined.EditDocument,
        "Onglets" to Icons.Outlined.Tab,
        "Ajouter à l'écran d'accueil" to Icons.Outlined.AddToHomeScreen,
        "Paramètres de l'application" to Icons.Outlined.Settings,
        "Changer le thème" to Icons.Outlined.Contrast
    )

    ModalDrawerSheet(modifier = Modifier.width(360.dp)) {
        // En-tête du document + favori
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = documentTitle,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (isFavorite) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Favori",
                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        HorizontalDivider()

        // Section Choisi pour vous
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Choisi pour vous", style = MaterialTheme.typography.labelLarge)
                TextButton(onClick = onOpenAllTools) {
                    Text("Afficher tous les outils")
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                quickTools.forEach { (label, icon) ->
                    Surface(
                        onClick = { onActionSelected(label) },
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 2)
                        }
                    }
                }
            }
        }
        HorizontalDivider()

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(menuActions) { (label, icon) ->
                ListItem(
                    leadingContent = { Icon(icon, contentDescription = null) },
                    headlineContent = { Text(label) },
                    trailingContent = if (label == "Exporter" || label == "Modifier les pages") {
                        { Icon(Icons.Outlined.ChevronRight, contentDescription = null) }
                    } else null,
                    modifier = Modifier.clickable { onActionSelected(label) }
                )
                if (label == "Onglets") {
                    ListItem(
                        leadingContent = { Icon(Icons.Outlined.ChromeReaderMode, contentDescription = null) },
                        headlineContent = { Text("Mode Lecture") },
                        trailingContent = {
                            Checkbox(checked = isReadingMode, onCheckedChange = onToggleReadingMode)
                        },
                        modifier = Modifier.clickable { onToggleReadingMode(!isReadingMode) }
                    )
                }
            }
        }
    }
}
