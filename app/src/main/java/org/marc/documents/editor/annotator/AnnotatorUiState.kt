package org.marc.documents.editor.annotator

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

enum class ReaderMode(val label: String) {
    VIEW("Afficher"),
    ANNOTATE("Annoter"),
    DRAW("Dessiner"),
    FILL_AND_SIGN("Remplir et signer"),
    CONVERT("Convertir")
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
    TEXT("Texte", Icons.Outlined.TextFields)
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

data class AnnotatorUiState(
    val mode: ReaderMode = ReaderMode.ANNOTATE,
    val selectedTool: AnnotationTool = AnnotationTool.HIGHLIGHTER,
    val toolStyle: ToolStyle = ToolStyle(),
    val showStylePopover: Boolean = false,
    val tabs: List<DocumentTab> = emptyList(),
    val activeTabId: String? = null,
    val showCustomizeDialog: Boolean = false
) {
    val activeTab: DocumentTab?
        get() = tabs.firstOrNull { it.id == activeTabId }
}

class AnnotatorViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(AnnotatorUiState())
    val uiState: StateFlow<AnnotatorUiState> = _uiState.asStateFlow()

    fun openDocument(context: Context, uri: Uri) {
        val existing = _uiState.value.tabs.firstOrNull { it.uri == uri }
        if (existing != null) {
            _uiState.update { it.copy(activeTabId = existing.id) }
            return
        }

        val name = resolveDisplayName(context, uri)
        val pageCount = countPdfPages(context, uri)
        val newTab = DocumentTab(
            uri = uri,
            displayName = name,
            currentPage = 0,
            pageCount = pageCount
        )

        _uiState.update { state ->
            state.copy(
                tabs = state.tabs + newTab,
                activeTabId = newTab.id
            )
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
            state.copy(tabs = remaining, activeTabId = nextActive)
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
