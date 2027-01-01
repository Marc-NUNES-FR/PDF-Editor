package org.marc.documents.editor.thumbnails

import android.net.Uri
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class PageLayoutMode { SINGLE, DOUBLE }
enum class ScrollDirectionMode { VERTICAL, HORIZONTAL }
enum class ReaderColorMode { LIGHT, SEPIA, NIGHT }

data class PageThumbnailItem(
    val pageIndex: Int,
    val isSelected: Boolean = false,
    val rotationDegrees: Int = 0
)

data class ViewModeConfig(
    val layoutMode: PageLayoutMode = PageLayoutMode.SINGLE,
    val scrollDirection: ScrollDirectionMode = ScrollDirectionMode.VERTICAL,
    val colorMode: ReaderColorMode = ReaderColorMode.LIGHT,
    val fitWidth: Boolean = true,
    val rtlEnabled: Boolean = false
)

data class PageThumbnailsUiState(
    val pages: List<PageThumbnailItem> = emptyList(),
    val viewMode: ViewModeConfig = ViewModeConfig(),
    val documentUri: Uri? = null
) {
    val selectedCount: Int get() = pages.count { it.isSelected }
}

class PageThumbnailsViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(PageThumbnailsUiState())
    val uiState: StateFlow<PageThumbnailsUiState> = _uiState.asStateFlow()

    fun loadPageCount(totalPages: Int) {
        _uiState.update {
            it.copy(pages = List(totalPages) { index -> PageThumbnailItem(pageIndex = index) })
        }
    }

    fun loadDocument(uri: Uri, totalPages: Int) {
        _uiState.update {
            it.copy(
                documentUri = uri,
                pages = List(totalPages) { index -> PageThumbnailItem(pageIndex = index) }
            )
        }
    }

    fun togglePageSelection(pageIndex: Int) {
        _uiState.update { state ->
            state.copy(
                pages = state.pages.map {
                    if (it.pageIndex == pageIndex) it.copy(isSelected = !it.isSelected) else it
                }
            )
        }
    }

    fun rotateSelectedPages() {
        _uiState.update { state ->
            state.copy(
                pages = state.pages.map {
                    if (it.isSelected) it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) else it
                }
            )
        }
    }

    fun deleteSelectedPages() {
        _uiState.update { state ->
            val remaining = state.pages.filterNot { it.isSelected }
            if (remaining.isEmpty()) state else state.copy(pages = remaining)
        }
    }

    fun updateViewMode(transform: (ViewModeConfig) -> ViewModeConfig) {
        _uiState.update { it.copy(viewMode = transform(it.viewMode)) }
    }
}
