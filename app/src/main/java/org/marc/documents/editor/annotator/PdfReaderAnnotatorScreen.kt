package org.marc.documents.editor.annotator

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.window.Popup
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun TooltipIconButton(
    tooltip: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    IconButton(
        onClick = onClick,
        modifier = modifier.then(
            Modifier.pointerInput(tooltip) {
                detectTapGestures(
                    onLongPress = {
                        android.widget.Toast.makeText(context, tooltip, android.widget.Toast.LENGTH_SHORT).show()
                    }
                )
            }
        ),
        enabled = enabled
    ) {
        content()
    }
}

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
    val density = androidx.compose.ui.platform.LocalDensity.current
    val state by viewModel.uiState.collectAsState()

    // Édition de texte inline (pas de popup) : position + contenu en cours
    var inlineTextPosition by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    var inlineTextContent by remember { mutableStateOf("") }
    // Dialogue d'édition du contenu texte (icône ✏️)
    var editingContentTextId by remember { mutableStateOf<String?>(null) }
    // Panneau de style complet (icône 🎨)
    var showStylePanel by remember { mutableStateOf(false) }
    var showModeMenu by remember { mutableStateOf(false) }
    var showNoteDialog by remember { mutableStateOf(false) }
    var noteDialogPosition by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    var showToolControls by remember { mutableStateOf(false) }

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
                    title = {
                        Box {
                            TextButton(onClick = { showModeMenu = true }) {
                                Text(state.mode.label)
                                Icon(
                                    imageVector = Icons.Outlined.ExpandMore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showModeMenu,
                                onDismissRequest = { showModeMenu = false }
                            ) {
                                ReaderMode.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = { Text(mode.label) },
                                        onClick = {
                                            viewModel.setMode(mode)
                                            showModeMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    },
                    navigationIcon = {
                        TooltipIconButton(tooltip = "Retour aux fichiers", onClick = onBackToFiles) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Retour")
                        }
                    },
                    actions = {
                        TooltipIconButton(tooltip = "Rechercher dans le PDF", onClick = onOpenSearch) {
                            Icon(Icons.Outlined.Search, contentDescription = "Rechercher")
                        }
                        TooltipIconButton(tooltip = "Vignettes des pages", onClick = { onOpenThumbnails(state.activeTab?.pageCount ?: 0) }) {
                            Icon(Icons.Outlined.GridView, contentDescription = "Vignettes")
                        }
                        TooltipIconButton(tooltip = "Boîte à outils", onClick = onOpenToolbox) {
                            Icon(Icons.Outlined.Build, contentDescription = "Boîte à outils")
                        }
                        TooltipIconButton(tooltip = "Paramètres", onClick = onOpenSettings) {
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
                // Barre d'outils d'annotation (compacte)
                if (state.mode == ReaderMode.ANNOTATE || state.mode == ReaderMode.DRAW) {
                    AnnotationToolbar(
                        tools = state.activeToolsFor(state.mode),
                        selectedTool = state.selectedTool,
                        toolStyle = state.toolStyle,
                        backgroundMode = state.backgroundMode,
                        showControls = showToolControls,
                        onToolSelected = viewModel::selectTool,
                        onToggleControls = { showToolControls = !showToolControls },
                        onColorSelected = { viewModel.updateStyle(color = it) },
                        onStrokeWidthChanged = { viewModel.updateStyle(strokeWidthDp = it) },
                        onBackgroundModeChanged = viewModel::setBackgroundMode,
                        onCustomize = { viewModel.setShowCustomizeDialog(true) },
                        onUndo = {
                            state.activeTabId?.let { tabId ->
                                viewModel.undoLastStroke(tabId, state.activeTab?.currentPage ?: 0)
                            }
                        },
                        onClearPage = {
                            state.activeTabId?.let { tabId ->
                                viewModel.clearPageAnnotations(tabId, state.activeTab?.currentPage ?: 0)
                            }
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.surfaceDim)
        ) {
            val activeTab = state.activeTab
            // Pill de numéro de page avec navigation (style Xodo)
            if (activeTab != null && activeTab.pageCount > 0) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                viewModel.jumpToPage((activeTab.currentPage - 1).coerceAtLeast(0))
                            },
                            enabled = activeTab.currentPage > 0,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Page précédente",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = "${activeTab.currentPage + 1} / ${activeTab.pageCount}",
                            modifier = Modifier.padding(horizontal = 4.dp),
                            style = MaterialTheme.typography.labelMedium
                        )
                        IconButton(
                            onClick = {
                                viewModel.jumpToPage(
                                    (activeTab.currentPage + 1).coerceAtMost(activeTab.pageCount - 1)
                                )
                            },
                            enabled = activeTab.currentPage < activeTab.pageCount - 1,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Page suivante",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            if (activeTab == null) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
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
                    val pageAnns = state.annotationsFor(activeTab.id, activeTab.currentPage)
                    AnnotatablePdfPage(
                        uri = uri,
                        pageIndex = activeTab.currentPage,
                        backgroundMode = state.backgroundMode,
                        annotations = pageAnns,
                        currentTool = state.selectedTool,
                        toolStyle = state.toolStyle,
                        selectedTextId = state.selectedTextAnnotationId,
                        onStrokeComplete = { path, points ->
                            val isEraser = state.selectedTool == AnnotationTool.ERASER
                            val isHighlighter = state.selectedTool == AnnotationTool.HIGHLIGHTER
                            viewModel.addStroke(
                                tabId = activeTab.id,
                                stroke = StrokeAnnotation(
                                    pageIndex = activeTab.currentPage,
                                    path = path,
                                    color = state.toolStyle.color,
                                    strokeWidth = with(density) { state.toolStyle.strokeWidthDp.dp.toPx() },
                                    isHighlighter = isHighlighter,
                                    isEraser = isEraser,
                                    points = points
                                )
                            )
                        },
                        onTextRequest = { offset ->
                            inlineTextPosition = offset
                            inlineTextContent = ""
                        },
                        onNoteRequest = { offset ->
                            noteDialogPosition = offset
                            showNoteDialog = true
                        },
                        onTextSelected = { id ->
                            viewModel.selectTextAnnotation(activeTab.id, activeTab.currentPage, id)
                        },
                        onTextMoved = { id, newPos ->
                            viewModel.updateTextAnnotation(
                                tabId = activeTab.id,
                                pageIndex = activeTab.currentPage,
                                id = id
                            ) { it.copy(position = newPos) }
                        },
                        onEditContent = { id ->
                            editingContentTextId = id
                            // Ouvrir le champ inline à la position du texte pour édition in-place
                            state.textAnnotationById(activeTab.id, activeTab.currentPage, id)?.let { ann ->
                                inlineTextPosition = ann.position
                                inlineTextContent = ann.text
                            }
                        },
                        onOpenStylePanel = { id ->
                            viewModel.selectTextAnnotation(activeTab.id, activeTab.currentPage, id)
                            showStylePanel = true
                        },
                        onDuplicateText = { id ->
                            viewModel.duplicateTextAnnotation(activeTab.id, activeTab.currentPage, id)
                        },
                        onDeleteText = { id ->
                            viewModel.deleteTextAnnotation(activeTab.id, activeTab.currentPage, id)
                        },
                        onTextResize = { id, newSizeSp ->
                            viewModel.updateTextAnnotation(
                                tabId = activeTab.id,
                                pageIndex = activeTab.currentPage,
                                id = id
                            ) { it.copy(textSizeSp = newSizeSp) }
                        },
                        onTextRotateTo = { id, degrees ->
                            viewModel.updateTextAnnotation(
                                tabId = activeTab.id,
                                pageIndex = activeTab.currentPage,
                                id = id
                            ) { it.copy(rotationDegrees = degrees) }
                        },
                        onLassoComplete = { points ->
                            viewModel.addLasso(
                                tabId = activeTab.id,
                                lasso = LassoAnnotation(
                                    pageIndex = activeTab.currentPage,
                                    points = points,
                                    color = state.toolStyle.color
                                )
                            )
                        },
                        selectedLassoId = state.selectedLassoId,
                        onLassoSelected = { viewModel.selectLasso(it) },
                        onLassoRedact = { id ->
                            viewModel.redactLasso(activeTab.id, activeTab.currentPage, id)
                        },
                        onLassoDelete = { id ->
                            viewModel.deleteLasso(activeTab.id, activeTab.currentPage, id)
                        },
                        onLassoMoved = { id, newPoints ->
                            viewModel.updateLassoPoints(activeTab.id, activeTab.currentPage, id, newPoints)
                        },
                        onLassoResized = { id, newPoints ->
                            viewModel.updateLassoPoints(activeTab.id, activeTab.currentPage, id, newPoints)
                        },
                        inlineTextPosition = inlineTextPosition,
                        inlineTextContent = inlineTextContent,
                        onInlineTextChange = { inlineTextContent = it },
                        onInlineTextSave = { text ->
                            val editingId = editingContentTextId
                            state.activeTabId?.let { tabId ->
                                if (editingId != null) {
                                    // Mode édition : mettre à jour le texte existant
                                    viewModel.updateTextAnnotation(
                                        tabId = tabId,
                                        pageIndex = state.activeTab?.currentPage ?: 0,
                                        id = editingId,
                                        transform = { it.copy(text = text) }
                                    )
                                    editingContentTextId = null
                                } else {
                                    // Mode création : ajouter une nouvelle annotation
                                    inlineTextPosition?.let { pos ->
                                        viewModel.addText(
                                            tabId = tabId,
                                            annotation = TextAnnotation(
                                                pageIndex = state.activeTab?.currentPage ?: 0,
                                                text = text,
                                                position = pos,
                                                color = state.toolStyle.color,
                                                textSizeSp = 16f
                                            )
                                        )
                                    }
                                }
                            }
                            inlineTextPosition = null
                            inlineTextContent = ""
                        },
                        onInlineTextCancel = {
                            inlineTextPosition = null
                            inlineTextContent = ""
                            editingContentTextId = null
                        },
                        editingTextId = editingContentTextId,
                        interactionsEnabled = state.mode != ReaderMode.VIEW,
                        modifier = Modifier.fillMaxSize()
                    )
                    // Message d'aide selon l'outil actif
                    val helpText = when (state.selectedTool) {
                        AnnotationTool.TEXT -> "Tape sur la page pour ajouter du texte"
                        AnnotationTool.NOTE, AnnotationTool.CALLOUT -> "Tape sur la page pour placer une note"
                        else -> null
                    }
                    if (helpText != null) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(16.dp),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = helpText,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                } ?: Text("${activeTab.displayName} — Page ${activeTab.currentPage + 1} / ${activeTab.pageCount}")
            }
        }
    }

    if (showNoteDialog && state.activeTabId != null && noteDialogPosition != null) {
        var noteText by remember { mutableStateOf("") }
        val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
        LaunchedEffect(Unit) { focusRequester.requestFocus() }
        Popup(
            offset = androidx.compose.ui.unit.IntOffset(
                noteDialogPosition!!.x.toInt(),
                noteDialogPosition!!.y.toInt()
            )
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                shadowElevation = 4.dp,
                color = MaterialTheme.colorScheme.surfaceContainerLowest
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        placeholder = { Text("Note...") },
                        modifier = Modifier
                            .width(240.dp)
                            .focusRequester(focusRequester),
                        singleLine = false,
                        maxLines = 4
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = {
                            showNoteDialog = false
                            noteDialogPosition = null
                        }) { Text("Annuler") }
                        TextButton(onClick = {
                            if (noteText.isNotBlank()) {
                                state.activeTabId?.let { tabId ->
                                    viewModel.addNote(
                                        tabId = tabId,
                                        note = NoteAnnotation(
                                            pageIndex = state.activeTab?.currentPage ?: 0,
                                            position = noteDialogPosition!!,
                                            note = noteText.trim(),
                                            color = state.toolStyle.color
                                        )
                                    )
                                }
                            }
                            showNoteDialog = false
                            noteDialogPosition = null
                        }) { Text("OK") }
                    }
                }
            }
        }
    }

    if (state.showCustomizeDialog) {
        CustomizeToolbarDialog(
            mode = state.mode,
            visibleTools = state.activeToolsFor(state.mode).toSet(),
            onToggleTool = { tool -> viewModel.toggleToolForMode(state.mode, tool) },
            onDismiss = { viewModel.setShowCustomizeDialog(false) }
        )
    }

    // Dialogue d'édition du texte sélectionné
    val activeTabForText = state.activeTab
    val selectedTextAnn = activeTabForText?.let { tab ->
        state.selectedTextAnnotationId?.let { id ->
            state.textAnnotationById(tab.id, tab.currentPage, id)
        }
    }

    // Édition du contenu texte : utilise le champ inline dans AnnotatablePdfPage
    // (in-place editing, pas de AlertDialog — voir spec UX)

    // Panneau de style complet (icône 🎨) — panneau flottant non bloquant
    // en bas de l'écran, ne masque pas le document comme un modal.
    if (showStylePanel && selectedTextAnn != null && activeTabForText != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                tonalElevation = 6.dp,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                TextStylePanel(
                    annotation = selectedTextAnn,
                    onDismiss = { showStylePanel = false },
                    onUpdate = { updated ->
                        viewModel.updateTextAnnotation(
                            tabId = activeTabForText.id,
                            pageIndex = activeTabForText.currentPage,
                            id = updated.id
                        ) { updated }
                    }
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
fun AnnotationToolbar(
    tools: List<AnnotationTool>,
    selectedTool: AnnotationTool,
    toolStyle: ToolStyle,
    backgroundMode: PageBackgroundMode,
    showControls: Boolean,
    onToolSelected: (AnnotationTool) -> Unit,
    onToggleControls: () -> Unit,
    onColorSelected: (Color) -> Unit,
    onStrokeWidthChanged: (Float) -> Unit,
    onBackgroundModeChanged: (PageBackgroundMode) -> Unit,
    onCustomize: () -> Unit,
    onUndo: () -> Unit,
    onClearPage: () -> Unit,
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

    val strokeStyle = selectedTool.strokeStyle()
    val showColor = strokeStyle !in setOf(StrokeStyle.ERASER, StrokeStyle.REDACT)
    val showStrokeWidth = strokeStyle in setOf(
        StrokeStyle.SOLID, StrokeStyle.HIGHLIGHT, StrokeStyle.ERASER, StrokeStyle.REDACT
    )
    val showEraserType = strokeStyle == StrokeStyle.ERASER

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        // Rangée d'outils
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(tools) { tool ->
                val isSelected = tool == selectedTool
                TooltipIconButton(
                    tooltip = tool.label,
                    onClick = { onToolSelected(tool) },
                    modifier = Modifier
                        .size(40.dp)
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                            else Color.Transparent,
                            RoundedCornerShape(8.dp)
                        )
                ) {
                    Icon(
                        imageVector = tool.icon,
                        contentDescription = tool.label,
                        tint = if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            item {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(24.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
            }
            item {
                TooltipIconButton(
                    tooltip = if (showControls) "Masquer les options" else "Options de l'outil",
                    onClick = onToggleControls
                ) {
                    Icon(
                        imageVector = if (showControls) Icons.Outlined.ExpandLess else Icons.Outlined.Tune,
                        contentDescription = if (showControls) "Masquer les options" else "Options de l'outil"
                    )
                }
            }
            item {
                TooltipIconButton(tooltip = "Personnaliser la barre", onClick = onCustomize) {
                    Icon(Icons.Outlined.Tune, contentDescription = "Modifier la barre d'outils")
                }
            }
            item {
                TooltipIconButton(tooltip = "Annuler", onClick = onUndo) {
                    Icon(Icons.Outlined.Undo, contentDescription = "Annuler")
                }
            }
            item {
                TooltipIconButton(tooltip = "Effacer la page", onClick = onClearPage) {
                    Icon(Icons.Outlined.DeleteSweep, contentDescription = "Effacer la page")
                }
            }
        }

        // Contrôles contextuels selon l'outil (visibles seulement si showControls)
        if (showControls && (showColor || showStrokeWidth || showEraserType)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Palette couleur (cachée pour la gomme)
                if (showColor) {
                    palette.forEach { color ->
                        val selected = color == toolStyle.color
                        Surface(
                            shape = CircleShape,
                            border = BorderStroke(
                                width = 2.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .size(24.dp)
                                .clickable { onColorSelected(color) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(3.dp)
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(color)
                            )
                        }
                    }
                }

                // Type de gomme
                if (showEraserType) {
                    FilterChip(
                        selected = false,
                        onClick = { /* TODO: toggle eraser type */ },
                        label = { Text("Gomme : trait") },
                        modifier = Modifier.height(32.dp)
                    )
                }

                Spacer(Modifier.weight(1f))

                // Sélecteur de fond (toujours visible)
                FilterChip(
                    selected = backgroundMode == PageBackgroundMode.SEPIA,
                    onClick = {
                        onBackgroundModeChanged(
                            if (backgroundMode == PageBackgroundMode.SEPIA) PageBackgroundMode.WHITE
                            else PageBackgroundMode.SEPIA
                        )
                    },
                    label = { Text(if (backgroundMode == PageBackgroundMode.SEPIA) "Sépia" else "Blanc") },
                    modifier = Modifier.height(32.dp)
                )
            }
        }

        // Slider épaisseur (caché pour texte/note, visible seulement si showControls)
        if (showControls && showStrokeWidth) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Épaisseur : ${toolStyle.strokeWidthDp.toInt()} dp",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.width(120.dp)
                )
                Slider(
                    value = toolStyle.strokeWidthDp,
                    onValueChange = onStrokeWidthChanged,
                    valueRange = 1f..24f,
                    modifier = Modifier.weight(1f)
                )
            }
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

private fun androidx.compose.ui.graphics.Color.toArgbCompat(): Int {
    return (alpha * 255).toInt() shl 24 and 0xFF000000.toInt() or
            ((red * 255).toInt() shl 16 and 0x00FF0000) or
            ((green * 255).toInt() shl 8 and 0x0000FF00) or
            ((blue * 255).toInt() and 0x000000FF)
}
