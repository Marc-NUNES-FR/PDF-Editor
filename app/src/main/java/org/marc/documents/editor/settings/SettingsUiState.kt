package org.marc.documents.editor.settings

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class SettingsCategory(val label: String) {
    GENERAL("Général"),
    DISPLAY("Affichage"),
    TABS("Onglets"),
    ANNOTATION("Annotation"),
    STYLUS("Stylet"),
    SCANNER("Numériseur")
}

enum class AppThemeMode(val label: String) {
    LIGHT("Clair (Système)"),
    DARK("Sombre"),
    SEPIA("Sépia")
}

enum class PageDisplayMode(val label: String) {
    FIT_WIDTH("Ajuster à la largeur"),
    FIT_HEIGHT("Ajuster à la hauteur"),
    FIT_PAGE("Page entière")
}

enum class ScannerEngine(val label: String) {
    SMART_SCANNER("Scanner intelligent"),
    ANDROID_DEFAULT("Scanner par défaut Android")
}

data class SettingsUiState(
    val selectedCategory: SettingsCategory = SettingsCategory.GENERAL,
    // Général
    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
    val singleLineToolbar: Boolean = false,
    val fullscreenMode: Boolean = true,
    val keepScreenAwake: Boolean = true,
    val rememberLastPage: Boolean = true,
    val autoSaveWarning: Boolean = false,
    val rtlSupport: Boolean = true,
    val enableJavaScript: Boolean = true,
    val featureTips: Boolean = true,
    // Affichage
    val verticalScrollSnap: Boolean = false,
    val showScrollGuide: Boolean = true,
    val pageDisplayMode: PageDisplayMode = PageDisplayMode.FIT_WIDTH,
    val maintainZoom: Boolean = true,
    val navListSideSheet: Boolean = true,
    val showSystemStatusBar: Boolean = true,
    val showSystemNavBar: Boolean = true,
    val quickBookmark: Boolean = false,
    val tapToTurnPage: Boolean = true,
    val animatePageTurn: Boolean = true,
    val imageSmoothing: Boolean = false,
    val colorManagement: Boolean = true,
    val showCommentIndicator: Boolean = false,
    // Onglets
    val enableTabs: Boolean = true,
    val maxOpenTabsLabel: String = "Illimité",
    val reopenTabsOnLaunch: Boolean = true,
    // Annotation
    val continuousAnnotationEdit: Boolean = true,
    val autoSelectAnnotation: Boolean = true,
    val copyAnnotatedTextToNote: Boolean = true,
    val inkSmoothing: Boolean = true,
    val freeHighlighterSmoothing: Boolean = true,
    val autoDrawSuggestions: Boolean = true,
    val showAuthorInList: Boolean = false,
    val annotationAuthor: String = "Utilisateur",
    // Stylet
    val stylusAsPen: Boolean = true,
    val drawWithFinger: Boolean = false,
    // Numériseur
    val defaultScanner: ScannerEngine = ScannerEngine.ANDROID_DEFAULT
)

class SettingsViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    fun selectCategory(category: SettingsCategory) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun updateState(transform: (SettingsUiState) -> SettingsUiState) {
        _uiState.update(transform)
    }
}
