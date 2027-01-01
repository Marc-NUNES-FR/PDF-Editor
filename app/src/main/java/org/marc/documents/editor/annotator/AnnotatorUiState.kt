package org.marc.documents.editor.annotator

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FormatUnderlined
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.HideSource
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.StrikethroughS
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class ReaderMode(val label: String) {
    VIEW("Afficher"),
    ANNOTATE("Annoter"),
    DRAW("Dessiner"),
    INSERT("Insérer"),
    MEASURE("Mesurer"),
    STYLES("Stylos"),
    FILL_AND_SIGN("Remplir et signer"),
    FORM_PREPARE("Préparer le formulaire"),
    CONVERT("Convertir"),
    REDACT("Rédiger")
}

enum class AnnotationTool(val label: String, val icon: ImageVector) {
    PEN("Stylet intelligent", Icons.Outlined.Edit),
    MAGIC_DRAW("Dessin automatique", Icons.Outlined.AutoFixHigh),
    NOTE("Note", Icons.Outlined.ChatBubbleOutline),
    CALLOUT("Annotation", Icons.Outlined.RateReview),
    SQUIGGLY("Soulignement ondulé", Icons.Outlined.FormatUnderlined),
    STRIKE("Barré", Icons.Outlined.StrikethroughS),
    HIGHLIGHTER("Surligneur", Icons.Outlined.BorderColor),
    ERASER("Gomme", Icons.Outlined.CleaningServices),
    LASSO("Sélection lasso", Icons.Outlined.Gesture),
    SELECT_RECT("Sélection carré", Icons.Outlined.Crop),
    TEXT("Texte", Icons.Outlined.TextFields),
    MEASURE("Mesurer", Icons.Outlined.Straighten),
    REDACT("Rédiger", Icons.Outlined.HideSource)
}

enum class PageBackgroundMode(val label: String) {
    WHITE("Blanc"),
    SEPIA("Sépia")
}

data class ToolStyle(
    val color: Color = Color(0xFF2563EB),
    val opacity: Float = 1f,
    val strokeWidthDp: Float = 6f
)

data class DocumentTab(
    val id: String = UUID.randomUUID().toString(),
    val uri: Uri?,
    val displayName: String,
    val currentPage: Int = 0,
    val pageCount: Int = 0
)

/** Une annotation dessinée à main levée sur une page. */
data class StrokeAnnotation(
    val id: String = UUID.randomUUID().toString(),
    val pageIndex: Int,
    val path: Path,
    val color: Color,
    val strokeWidth: Float,
    val isHighlighter: Boolean = false,
    val isEraser: Boolean = false,
    /** Points du trait en coordonnées page — pour la persistance JSON */
    val points: List<Offset> = emptyList()
)

/** Une annotation texte placée sur une page. */
data class TextAnnotation(
    val id: String = UUID.randomUUID().toString(),
    val pageIndex: Int,
    val text: String,
    val position: Offset,
    val color: Color,
    val textSizeSp: Float = 16f,
    val fontFamily: String = "Default",
    val bold: Boolean = false,
    val italic: Boolean = false,
    val rotationDegrees: Float = 0f,
    val borderColor: Color? = null,
    val fillColor: Color? = null,
    val borderWidthDp: Float = 1f,
    val opacity: Float = 1f,
    val horizontalAlign: Int = 0, // 0=gauche, 1=centre, 2=droite
    val verticalAlign: Int = 0 // 0=haut, 1=centre, 2=bas
)

/** Une note (icône + texte court) placée sur une page. */
data class NoteAnnotation(
    val id: String = UUID.randomUUID().toString(),
    val pageIndex: Int,
    val position: Offset,
    val note: String = "",
    val color: Color = Color(0xFFEAB308)
)

/** Une sélection lasso (polygone libre) sur une page. */
data class LassoAnnotation(
    val id: String = UUID.randomUUID().toString(),
    val pageIndex: Int,
    val points: List<Offset>,
    val color: Color = Color(0xFF2563EB),
    val redacted: Boolean = false
)

data class PageAnnotations(
    val strokes: List<StrokeAnnotation> = emptyList(),
    val texts: List<TextAnnotation> = emptyList(),
    val notes: List<NoteAnnotation> = emptyList(),
    val lassos: List<LassoAnnotation> = emptyList()
)

data class AnnotatorUiState(
    val mode: ReaderMode = ReaderMode.ANNOTATE,
    val selectedTool: AnnotationTool = AnnotationTool.HIGHLIGHTER,
    val toolStyle: ToolStyle = ToolStyle(),
    val showStylePopover: Boolean = false,
    val tabs: List<DocumentTab> = emptyList(),
    val activeTabId: String? = null,
    val showCustomizeDialog: Boolean = false,
    val backgroundMode: PageBackgroundMode = PageBackgroundMode.WHITE,
    /** Outils masqués par mode (personnalisation de la barre d'outils) */
    val hiddenToolsByMode: Map<ReaderMode, Set<AnnotationTool>> = emptyMap(),
    /** Outils explicitement visibles par mode (null = utiliser les defaults) */
    val customToolsByMode: Map<ReaderMode, Set<AnnotationTool>> = emptyMap(),
    /** Annotation texte actuellement sélectionnée (pour édition/déplacement) */
    val selectedTextAnnotationId: String? = null,
    /** Sélection lasso actuellement sélectionnée */
    val selectedLassoId: String? = null,
    /** Annotations par onglet : tabId -> pageIndex -> annotations */
    val annotationsByTab: Map<String, Map<Int, PageAnnotations>> = emptyMap()
) {
    val activeTab: DocumentTab?
        get() = tabs.firstOrNull { it.id == activeTabId }

    fun annotationsFor(tabId: String, pageIndex: Int): PageAnnotations =
        annotationsByTab[tabId]?.get(pageIndex) ?: PageAnnotations()

    fun textAnnotationById(tabId: String, pageIndex: Int, id: String): TextAnnotation? =
        annotationsFor(tabId, pageIndex).texts.firstOrNull { it.id == id }

    /** Outils par défaut pour chaque mode de lecture. */
    fun defaultToolsFor(mode: ReaderMode): List<AnnotationTool> = when (mode) {
        ReaderMode.VIEW -> emptyList()
        ReaderMode.ANNOTATE -> listOf(
            AnnotationTool.TEXT,
            AnnotationTool.NOTE,
            AnnotationTool.CALLOUT,
            AnnotationTool.LASSO,
            AnnotationTool.SELECT_RECT,
            AnnotationTool.HIGHLIGHTER,
            AnnotationTool.STRIKE,
            AnnotationTool.SQUIGGLY
        )
        ReaderMode.DRAW -> listOf(
            AnnotationTool.PEN,
            AnnotationTool.MAGIC_DRAW,
            AnnotationTool.ERASER
        )
        ReaderMode.INSERT -> listOf(
            AnnotationTool.TEXT,
            AnnotationTool.NOTE,
            AnnotationTool.CALLOUT
        )
        ReaderMode.MEASURE -> listOf(AnnotationTool.MEASURE)
        ReaderMode.STYLES -> listOf(
            AnnotationTool.PEN,
            AnnotationTool.HIGHLIGHTER,
            AnnotationTool.ERASER
        )
        ReaderMode.FILL_AND_SIGN -> listOf(
            AnnotationTool.TEXT,
            AnnotationTool.NOTE,
            AnnotationTool.PEN
        )
        ReaderMode.FORM_PREPARE -> listOf(
            AnnotationTool.TEXT,
            AnnotationTool.NOTE
        )
        ReaderMode.CONVERT -> listOf(AnnotationTool.TEXT)
        ReaderMode.REDACT -> listOf(
            AnnotationTool.REDACT,
            AnnotationTool.ERASER
        )
    }

    /** Outils visibles dans la barre pour le mode donné. */
    fun activeToolsFor(mode: ReaderMode): List<AnnotationTool> {
        val custom = customToolsByMode[mode]
        if (custom != null) return AnnotationTool.entries.filter { it in custom }
        val hidden = hiddenToolsByMode[mode] ?: emptySet()
        return defaultToolsFor(mode).filter { it !in hidden }
    }
}

class AnnotatorViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(AnnotatorUiState())
    val uiState: StateFlow<AnnotatorUiState> = _uiState.asStateFlow()

    private var appContext: Context? = null

    init {
        // Sauvegarde automatique des annotations — DÉBOUNCÉE de 500 ms :
        // pendant un drag/redimensionnement, pas d'écriture de fichier à chaque
        // frame. Une seule sauvegarde après stabilisation.
        viewModelScope.launch {
            uiState
                .map { it.annotationsByTab }
                .distinctUntilChanged()
                .debounce(500)
                .collect { annotations ->
                    val ctx = appContext ?: return@collect
                    val uri = _uiState.value.activeTab?.uri ?: return@collect
                    if (annotations.isNotEmpty()) {
                        withContext(Dispatchers.IO) {
                            saveAnnotations(ctx, uri, annotations)
                        }
                    }
                }
        }
    }

    fun openDocument(context: Context, uri: Uri) {
        appContext = context.applicationContext
        val existing = _uiState.value.tabs.firstOrNull { it.uri == uri }
        if (existing != null) {
            _uiState.update { it.copy(activeTabId = existing.id) }
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            val name = resolveDisplayName(context, uri)
            val pageCount = countPdfPages(context, uri)
            val savedAnnotations = loadAnnotations(context, uri)
            val newTab = DocumentTab(
                uri = uri,
                displayName = name,
                currentPage = 0,
                pageCount = pageCount
            )

            _uiState.update { state ->
                state.copy(
                    tabs = state.tabs + newTab,
                    activeTabId = newTab.id,
                    annotationsByTab = state.annotationsByTab + (newTab.id to savedAnnotations)
                )
            }
        }
    }

    fun selectTab(tabId: String) {
        _uiState.update { it.copy(activeTabId = tabId) }
    }

    fun closeTab(tabId: String) {
        _uiState.update { state ->
            val remaining = state.tabs.filterNot { it.id == tabId }
            val nextActive = if (state.activeTabId == tabId) {
                remaining.lastOrNull()?.id
            } else {
                state.activeTabId
            }
            state.copy(
                tabs = remaining,
                activeTabId = nextActive,
                annotationsByTab = state.annotationsByTab - tabId
            )
        }
    }

    fun jumpToPage(pageIndex: Int) {
        _uiState.update { state ->
            val activeId = state.activeTabId ?: return@update state
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == activeId) tab.copy(currentPage = pageIndex.coerceIn(0, (tab.pageCount - 1).coerceAtLeast(0)))
                    else tab
                }
            )
        }
    }

    fun setMode(mode: ReaderMode) {
        _uiState.update { it.copy(mode = mode) }
    }

    fun selectTool(tool: AnnotationTool) {
        _uiState.update { state ->
            val togglePopover = state.selectedTool == tool && !state.showStylePopover
            state.copy(
                selectedTool = tool,
                showStylePopover = togglePopover
            )
        }
    }

    fun updateStyle(color: Color? = null, opacity: Float? = null, strokeWidthDp: Float? = null) {
        _uiState.update { state ->
            state.copy(
                toolStyle = state.toolStyle.copy(
                    color = color ?: state.toolStyle.color,
                    opacity = opacity ?: state.toolStyle.opacity,
                    strokeWidthDp = strokeWidthDp ?: state.toolStyle.strokeWidthDp
                )
            )
        }
    }

    fun setBackgroundMode(mode: PageBackgroundMode) {
        _uiState.update { it.copy(backgroundMode = mode) }
    }

    fun setShowCustomizeDialog(show: Boolean) {
        _uiState.update { it.copy(showCustomizeDialog = show) }
    }

    /** Active/désactive la visibilité d'un outil dans la barre du mode donné. */
    fun toggleToolForMode(mode: ReaderMode, tool: AnnotationTool) {
        _uiState.update { state ->
            val current = state.activeToolsFor(mode).toSet()
            val newSet = if (tool in current) current - tool else current + tool
            state.copy(
                customToolsByMode = state.customToolsByMode + (mode to newSet)
            )
        }
    }

    fun selectTextAnnotation(tabId: String, pageIndex: Int, id: String?) {
        _uiState.update { it.copy(selectedTextAnnotationId = id) }
    }

    /** Met à jour une annotation texte (position, style, contenu). */
    fun updateTextAnnotation(
        tabId: String,
        pageIndex: Int,
        id: String,
        transform: (TextAnnotation) -> TextAnnotation
    ) {
        _uiState.update { state ->
            val pageAnns = state.annotationsFor(tabId, pageIndex)
            val newTexts = pageAnns.texts.map { ann ->
                if (ann.id == id) transform(ann) else ann
            }
            val newPageAnns = pageAnns.copy(texts = newTexts)
            state.copy(
                annotationsByTab = state.annotationsByTab
                    .toMutableMap()
                    .apply {
                        val tabMap = (get(tabId) ?: emptyMap()).toMutableMap()
                        tabMap[pageIndex] = newPageAnns
                        put(tabId, tabMap)
                    }
            )
        }
    }

    fun deleteTextAnnotation(tabId: String, pageIndex: Int, id: String) {
        _uiState.update { state ->
            val pageAnns = state.annotationsFor(tabId, pageIndex)
            val newPageAnns = pageAnns.copy(texts = pageAnns.texts.filterNot { it.id == id })
            state.copy(
                selectedTextAnnotationId = null,
                annotationsByTab = state.annotationsByTab
                    .toMutableMap()
                    .apply {
                        val tabMap = (get(tabId) ?: emptyMap()).toMutableMap()
                        tabMap[pageIndex] = newPageAnns
                        put(tabId, tabMap)
                    }
            )
        }
    }

    /** Duplique l'annotation texte avec un léger décalage. */
    fun duplicateTextAnnotation(tabId: String, pageIndex: Int, id: String) {
        _uiState.update { state ->
            val pageAnns = state.annotationsFor(tabId, pageIndex)
            val original = pageAnns.texts.firstOrNull { it.id == id } ?: return@update state
            val copy = original.copy(
                id = UUID.randomUUID().toString(),
                position = original.position + Offset(24f, 24f)
            )
            val newPageAnns = pageAnns.copy(texts = pageAnns.texts + copy)
            state.copy(
                selectedTextAnnotationId = copy.id,
                annotationsByTab = state.annotationsByTab
                    .toMutableMap()
                    .apply {
                        val tabMap = (get(tabId) ?: emptyMap()).toMutableMap()
                        tabMap[pageIndex] = newPageAnns
                        put(tabId, tabMap)
                    }
            )
        }
    }

    fun addStroke(tabId: String, stroke: StrokeAnnotation) {
        _uiState.update { state ->
            val pageAnns = state.annotationsFor(tabId, stroke.pageIndex)
            val newPageAnns = pageAnns.copy(strokes = pageAnns.strokes + stroke)
            state.copy(
                annotationsByTab = state.annotationsByTab
                    .toMutableMap()
                    .apply {
                        val tabMap = (get(tabId) ?: emptyMap()).toMutableMap()
                        tabMap[stroke.pageIndex] = newPageAnns
                        put(tabId, tabMap)
                    }
            )
        }
    }

    fun addText(tabId: String, annotation: TextAnnotation) {
        _uiState.update { state ->
            val pageAnns = state.annotationsFor(tabId, annotation.pageIndex)
            val newPageAnns = pageAnns.copy(texts = pageAnns.texts + annotation)
            state.copy(
                annotationsByTab = state.annotationsByTab
                    .toMutableMap()
                    .apply {
                        val tabMap = (get(tabId) ?: emptyMap()).toMutableMap()
                        tabMap[annotation.pageIndex] = newPageAnns
                        put(tabId, tabMap)
                    }
            )
        }
    }

    fun addLasso(tabId: String, lasso: LassoAnnotation) {
        _uiState.update { state ->
            val pageAnns = state.annotationsFor(tabId, lasso.pageIndex)
            val newPageAnns = pageAnns.copy(lassos = pageAnns.lassos + lasso)
            state.copy(
                annotationsByTab = state.annotationsByTab
                    .toMutableMap()
                    .apply {
                        val tabMap = (get(tabId) ?: emptyMap()).toMutableMap()
                        tabMap[lasso.pageIndex] = newPageAnns
                        put(tabId, tabMap)
                    }
            )
        }
    }

    fun deleteLasso(tabId: String, pageIndex: Int, id: String) {
        _uiState.update { state ->
            val pageAnns = state.annotationsFor(tabId, pageIndex)
            val newPageAnns = pageAnns.copy(lassos = pageAnns.lassos.filterNot { it.id == id })
            state.copy(
                annotationsByTab = state.annotationsByTab
                    .toMutableMap()
                    .apply {
                        val tabMap = (get(tabId) ?: emptyMap()).toMutableMap()
                        tabMap[pageIndex] = newPageAnns
                        put(tabId, tabMap)
                    },
                selectedLassoId = if (state.selectedLassoId == id) null else state.selectedLassoId
            )
        }
    }

    fun selectLasso(id: String?) {
        _uiState.update { it.copy(selectedLassoId = id) }
    }

    fun redactLasso(tabId: String, pageIndex: Int, id: String) {
        _uiState.update { state ->
            val pageAnns = state.annotationsFor(tabId, pageIndex)
            val newPageAnns = pageAnns.copy(
                lassos = pageAnns.lassos.map { if (it.id == id) it.copy(redacted = true) else it }
            )
            state.copy(
                annotationsByTab = state.annotationsByTab
                    .toMutableMap()
                    .apply {
                        val tabMap = (get(tabId) ?: emptyMap()).toMutableMap()
                        tabMap[pageIndex] = newPageAnns
                        put(tabId, tabMap)
                    }
            )
        }
    }

    fun updateLassoPoints(tabId: String, pageIndex: Int, id: String, newPoints: List<Offset>) {
        _uiState.update { state ->
            val pageAnns = state.annotationsFor(tabId, pageIndex)
            val newPageAnns = pageAnns.copy(
                lassos = pageAnns.lassos.map { if (it.id == id) it.copy(points = newPoints) else it }
            )
            state.copy(
                annotationsByTab = state.annotationsByTab
                    .toMutableMap()
                    .apply {
                        val tabMap = (get(tabId) ?: emptyMap()).toMutableMap()
                        tabMap[pageIndex] = newPageAnns
                        put(tabId, tabMap)
                    }
            )
        }
    }

    fun addNote(tabId: String, note: NoteAnnotation) {
        _uiState.update { state ->
            val pageAnns = state.annotationsFor(tabId, note.pageIndex)
            val newPageAnns = pageAnns.copy(notes = pageAnns.notes + note)
            state.copy(
                annotationsByTab = state.annotationsByTab
                    .toMutableMap()
                    .apply {
                        val tabMap = (get(tabId) ?: emptyMap()).toMutableMap()
                        tabMap[note.pageIndex] = newPageAnns
                        put(tabId, tabMap)
                    }
            )
        }
    }

    fun deleteNote(tabId: String, pageIndex: Int, id: String) {
        _uiState.update { state ->
            val pageAnns = state.annotationsFor(tabId, pageIndex)
            val newPageAnns = pageAnns.copy(notes = pageAnns.notes.filterNot { it.id == id })
            state.copy(
                annotationsByTab = state.annotationsByTab
                    .toMutableMap()
                    .apply {
                        val tabMap = (get(tabId) ?: emptyMap()).toMutableMap()
                        tabMap[pageIndex] = newPageAnns
                        put(tabId, tabMap)
                    }
            )
        }
    }

    fun undoLastStroke(tabId: String, pageIndex: Int) {
        _uiState.update { state ->
            val pageAnns = state.annotationsFor(tabId, pageIndex)
            if (pageAnns.strokes.isEmpty() && pageAnns.texts.isEmpty()) return@update state
            val newPageAnns = if (pageAnns.strokes.isNotEmpty()) {
                pageAnns.copy(strokes = pageAnns.strokes.dropLast(1))
            } else {
                pageAnns.copy(texts = pageAnns.texts.dropLast(1))
            }
            state.copy(
                annotationsByTab = state.annotationsByTab
                    .toMutableMap()
                    .apply {
                        val tabMap = (get(tabId) ?: emptyMap()).toMutableMap()
                        tabMap[pageIndex] = newPageAnns
                        put(tabId, tabMap)
                    }
            )
        }
    }

    fun clearPageAnnotations(tabId: String, pageIndex: Int) {
        _uiState.update { state ->
            state.copy(
                annotationsByTab = state.annotationsByTab
                    .toMutableMap()
                    .apply {
                        val tabMap = (get(tabId) ?: emptyMap()).toMutableMap()
                        tabMap.remove(pageIndex)
                        put(tabId, tabMap)
                    }
            )
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) return cursor.getString(idx)
        }
        return uri.lastPathSegment ?: "Document.pdf"
    }

    private fun countPdfPages(context: Context, uri: Uri): Int {
        return try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { it.pageCount }
            } ?: 0
        } catch (_: Exception) {
            0
        }
    }
}
