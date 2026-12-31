package org.marc.documents.editor.search

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SearchMatch(
    val pageIndex: Int,
    val snippet: String,
    val matchStart: Int,
    val matchEnd: Int
)

data class PdfSearchUiState(
    val query: String = "",
    val matchCase: Boolean = false,
    val wholeWord: Boolean = false,
    val matches: List<SearchMatch> = emptyList(),
    val activeMatchIndex: Int = 0
) {
    val activeMatch: SearchMatch?
        get() = matches.getOrNull(activeMatchIndex)
}

class PdfSearchViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(PdfSearchUiState())
    val uiState: StateFlow<PdfSearchUiState> = _uiState.asStateFlow()

    // Pages indexées extraites du PDF ouvert (via PdfBox / PDFium)
    private var indexedPages: List<String> = emptyList()

    fun setDocumentPages(pagesText: List<String>) {
        indexedPages = pagesText
        recomputeMatches()
    }

    fun updateQuery(query: String) {
        _uiState.update { it.copy(query = query, activeMatchIndex = 0) }
        recomputeMatches()
    }

    fun toggleMatchCase() {
        _uiState.update { it.copy(matchCase = !it.matchCase, activeMatchIndex = 0) }
        recomputeMatches()
    }

    fun toggleWholeWord() {
        _uiState.update { it.copy(wholeWord = !it.wholeWord, activeMatchIndex = 0) }
        recomputeMatches()
    }

    fun nextMatch() {
        _uiState.update { state ->
            if (state.matches.isEmpty()) state
            else state.copy(activeMatchIndex = (state.activeMatchIndex + 1) % state.matches.size)
        }
    }

    fun previousMatch() {
        _uiState.update { state ->
            if (state.matches.isEmpty()) state
            else state.copy(
                activeMatchIndex = (state.activeMatchIndex - 1 + state.matches.size) % state.matches.size
            )
        }
    }

    fun selectMatch(index: Int) {
        _uiState.update { it.copy(activeMatchIndex = index) }
    }

    private fun recomputeMatches() {
        val state = _uiState.value
        if (state.query.isBlank()) {
            _uiState.update { it.copy(matches = emptyList(), activeMatchIndex = 0) }
            return
        }
        val escaped = Regex.escape(state.query)
        val pattern = if (state.wholeWord) "\\b$escaped\\b" else escaped
        val options = if (state.matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE)
        val regex = Regex(pattern, options)

        val found = mutableListOf<SearchMatch>()
        indexedPages.forEachIndexed { pageIndex, text ->
            regex.findAll(text).forEach { result ->
                val start = (result.range.first - 40).coerceAtLeast(0)
                val end = (result.range.last + 40).coerceAtMost(text.length)
                found += SearchMatch(
                    pageIndex = pageIndex,
                    snippet = text.substring(start, end),
                    matchStart = result.range.first - start,
                    matchEnd = result.range.last + 1 - start
                )
            }
        }
        _uiState.update { it.copy(matches = found, activeMatchIndex = 0) }
    }
}
