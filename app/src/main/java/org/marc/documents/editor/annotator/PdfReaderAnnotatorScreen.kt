package org.marc.documents.editor.annotator

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfReaderAnnotatorRoute(
    viewModel: AnnotatorViewModel,
    onBackToFiles: () -> Unit,
    onOpenThumbnails: (Int) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenToolbox: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()

    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.openDocument(context, uri)
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(state.mode.label) },
                    navigationIcon = {
                        IconButton(onClick = onBackToFiles) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Retour")
                        }
                    },
                    actions = {
                        IconButton(onClick = onOpenSearch) {
                            Icon(Icons.Outlined.Search, contentDescription = "Rechercher")
                        }
                        IconButton(onClick = { onOpenThumbnails(state.activeTab?.pageCount ?: 0) }) {
                            Icon(Icons.Outlined.GridView, contentDescription = "Vignettes")
                        }
                        IconButton(onClick = onOpenToolbox) {
                            Icon(Icons.Outlined.Build, contentDescription = "Boîte à outils")
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Outlined.Settings, contentDescription = "Paramètres")
                        }
                    }
                )
                DocumentTabBar(
                    tabs = state.tabs,
                    activeTabId = state.activeTabId,
                    onTabSelected = viewModel::selectTab,
                    onTabClosed = viewModel::closeTab,
                    onAddTabClick = { openPdfLauncher.launch(arrayOf("application/pdf")) }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.surfaceDim),
            contentAlignment = Alignment.Center
        ) {
            val activeTab = state.activeTab
            if (activeTab == null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Aucun document ouvert")
                    Button(onClick = { openPdfLauncher.launch(arrayOf("application/pdf")) }) {
                        Text("Ouvrir un PDF")
                    }
                }
            } else {
                activeTab.uri?.let { uri ->
                    PdfPageViewer(
                        uri = uri,
                        pageIndex = activeTab.currentPage,
                        modifier = Modifier.fillMaxSize().padding(16.dp)
                    )
                } ?: Text("${activeTab.displayName} — Page ${activeTab.currentPage + 1} / ${activeTab.pageCount}")
            }

            if (state.showStylePopover) {
                ToolStylePopover(
                    style = state.toolStyle,
                    onColorSelected = { viewModel.updateStyle(color = it) },
                    onOpacityChanged = { viewModel.updateStyle(opacity = it) },
                    onStrokeWidthChanged = { viewModel.updateStyle(strokeWidthDp = it) },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentTabBar(
    tabs: List<DocumentTab>,
    activeTabId: String?,
    onTabSelected: (String) -> Unit,
    onTabClosed: (String) -> Unit,
    onAddTabClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (tabs.isNotEmpty()) {
            val activeIndex = tabs.indexOfFirst { it.id == activeTabId }.coerceAtLeast(0)
            SecondaryScrollableTabRow(
                selectedTabIndex = activeIndex,
                modifier = Modifier.weight(1f),
                edgePadding = 0.dp,
                divider = {}
            ) {
                tabs.forEach { tab ->
                    val selected = tab.id == activeTabId
                    Tab(
                        selected = selected,
                        onClick = { onTabSelected(tab.id) },
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IconButton(
                                    onClick = { onTabClosed(tab.id) },
                                    modifier = Modifier.size(18.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Fermer ${tab.displayName}",
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = tab.displayName,
                                    maxLines = 1,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    )
                }
            }
        } else {
            Spacer(Modifier.weight(1f))
        }

        TextButton(onClick = onAddTabClick) {
            Text("Ajouter un onglet")
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun ToolStylePopover(
    style: ToolStyle,
    onColorSelected: (Color) -> Unit,
    onOpacityChanged: (Float) -> Unit,
    onStrokeWidthChanged: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = listOf(
        Color(0xFF111827),
        Color(0xFF2563EB),
        Color(0xFFDC2626),
        Color(0xFFEAB308),
        Color(0xFF16A34A),
        Color(0xFF9333EA)
    )

    Surface(
        modifier = modifier.width(260.dp),
        shape = RoundedCornerShape(12.dp),
        shadowElevation = 6.dp,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Couleur", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                palette.forEach { color ->
                    val selected = color == style.color
                    Surface(
                        shape = CircleShape,
                        border = BorderStroke(
                            width = 2.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .size(28.dp)
                            .clickable { onColorSelected(color) }
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(4.dp)
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(color)
                        )
                    }
                }
            }

            Text(
                text = "Épaisseur : ${style.strokeWidthDp.toInt()} dp",
                style = MaterialTheme.typography.labelMedium
            )
            Slider(
                value = style.strokeWidthDp,
                onValueChange = onStrokeWidthChanged,
                valueRange = 1f..24f
            )

            Text(
                text = "Opacité : ${(style.opacity * 100).toInt()} %",
                style = MaterialTheme.typography.labelMedium
            )
            Slider(
                value = style.opacity,
                onValueChange = onOpacityChanged,
                valueRange = 0.1f..1f
            )
        }
    }
}
