package org.marc.documents.editor.files

import android.net.Uri
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class FileSourceFilter(val label: String) {
    ALL("Tous les fichiers"),
    RECENT("Récents"),
    FAVORITES("Favoris"),
    FOLDERS("Dossiers locaux")
}

enum class FileSortOrder(val label: String) {
    DATE("Date de modification"),
    NAME("Nom (A-Z)"),
    SIZE("Taille")
}

data class ManagedDocumentItem(
    val id: String,
    val name: String,
    val uri: Uri? = null,
    val isFolder: Boolean = false,
    val sizeBytes: Long = 0L,
    val modifiedLabel: String = "",
    val isFavorite: Boolean = false,
    val isRecent: Boolean = false
)

data class FileManagerUiState(
    val sourceFilter: FileSourceFilter = FileSourceFilter.ALL,
    val searchQuery: String = "",
    val sortOrder: FileSortOrder = FileSortOrder.DATE,
    val isGridView: Boolean = false,
    val items: List<ManagedDocumentItem> = emptyList()
) {
    val visibleItems: List<ManagedDocumentItem>
        get() = items
            .filter { item ->
                val matchesSource = when (sourceFilter) {
                    FileSourceFilter.ALL -> true
                    FileSourceFilter.RECENT -> item.isRecent
                    FileSourceFilter.FAVORITES -> item.isFavorite
                    FileSourceFilter.FOLDERS -> item.isFolder
                }
                val matchesQuery = searchQuery.isBlank() ||
                    item.name.contains(searchQuery, ignoreCase = true)
                matchesSource && matchesQuery
            }
            .sortedWith(
                compareByDescending<ManagedDocumentItem> { it.isFolder }
                    .thenBy { if (sortOrder == FileSortOrder.NAME) it.name.lowercase() else "" }
            )
}

class FileManagerViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(FileManagerUiState())
    val uiState: StateFlow<FileManagerUiState> = _uiState.asStateFlow()

    fun setSourceFilter(filter: FileSourceFilter) {
        _uiState.update { it.copy(sourceFilter = filter) }
    }

    fun updateSearch(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun toggleGridView() {
        _uiState.update { it.copy(isGridView = !it.isGridView) }
    }

    fun importPdf(uri: Uri, displayName: String, sizeBytes: Long) {
        val newItem = ManagedDocumentItem(
            id = uri.toString(),
            name = displayName,
            uri = uri,
            sizeBytes = sizeBytes,
            modifiedLabel = "À l'instant",
            isRecent = true
        )
        _uiState.update { state ->
            state.copy(items = listOf(newItem) + state.items.filterNot { it.id == newItem.id })
        }
    }

    fun toggleFavorite(id: String) {
        _uiState.update { state ->
            state.copy(
                items = state.items.map {
                    if (it.id == id) it.copy(isFavorite = !it.isFavorite) else it
                }
            )
        }
    }

    fun removeItem(id: String) {
        _uiState.update { state ->
            state.copy(items = state.items.filterNot { it.id == id })
        }
    }
}
