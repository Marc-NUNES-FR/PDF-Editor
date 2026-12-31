package org.marc.documents.editor.toolbox

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class ToolCategory(val label: String) {
    ALL("Tous"),
    CONVERT("Convertir"),
    ORGANIZE("Organiser"),
    SIGN("Signer & Protéger"),
    OCR("Texte & OCR")
}

data class PdfToolAction(
    val id: String,
    val title: String,
    val description: String,
    val category: ToolCategory,
    val icon: ImageVector,
    val isFeatured: Boolean = false
)

data class ToolboxUiState(
    val searchQuery: String = "",
    val selectedCategory: ToolCategory = ToolCategory.ALL,
    val tools: List<PdfToolAction> = defaultPdfTools()
) {
    val featuredTools: List<PdfToolAction>
        get() = tools.filter { it.isFeatured }

    val filteredTools: List<PdfToolAction>
        get() = tools.filter { tool ->
            val matchesCategory = selectedCategory == ToolCategory.ALL || tool.category == selectedCategory
            val matchesQuery = searchQuery.isBlank() ||
                tool.title.contains(searchQuery, ignoreCase = true) ||
                tool.description.contains(searchQuery, ignoreCase = true)
            matchesCategory && matchesQuery
        }
}

fun defaultPdfTools(): List<PdfToolAction> = listOf(
    PdfToolAction("sign", "Signer un PDF", "Ajoutez votre signature manuscrite.", ToolCategory.SIGN, Icons.Outlined.Draw, true),
    PdfToolAction("ocr", "Reconnaissance de texte (OCR)", "Convertissez un PDF scanné en texte.", ToolCategory.OCR, Icons.Outlined.DocumentScanner, true),
    PdfToolAction("to_word", "PDF vers Word", "Exportez au format DOCX modifiable.", ToolCategory.CONVERT, Icons.Outlined.Description, true),
    PdfToolAction("to_jpg", "PDF en JPG", "Enregistrez les pages en images JPEG.", ToolCategory.CONVERT, Icons.Outlined.Image, true),
    PdfToolAction("extract", "Extraire des pages", "Créez un PDF avec les pages choisies.", ToolCategory.ORGANIZE, Icons.Outlined.ContentCut, true),
    PdfToolAction("flatten", "Aplatir le PDF", "Fusionnez annotations et formulaires.", ToolCategory.ORGANIZE, Icons.Outlined.Layers, true),
    PdfToolAction("merge", "Fusionner les pages", "Combinez plusieurs PDF en un seul.", ToolCategory.ORGANIZE, Icons.Outlined.CallMerge),
    PdfToolAction("compress", "Compresser PDF", "Réduisez la taille du document.", ToolCategory.ORGANIZE, Icons.Outlined.Compress),
    PdfToolAction("protect", "Protéger le PDF", "Ajoutez un mot de passe.", ToolCategory.SIGN, Icons.Outlined.Lock),
    PdfToolAction("translate", "Traduire le document", "Traduisez le texte du PDF.", ToolCategory.OCR, Icons.Outlined.Translate)
)

class ToolboxViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(ToolboxUiState())
    val uiState: StateFlow<ToolboxUiState> = _uiState.asStateFlow()

    fun updateSearch(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectCategory(category: ToolCategory) {
        _uiState.update { it.copy(selectedCategory = category) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolboxScreen(
    viewModel: ToolboxViewModel,
    onNavigateBack: () -> Unit,
    onLaunchTool: (PdfToolAction) -> Unit
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            TopAppBar(
                title = { Text("Boîte à outils") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Retour")
                    }
                },
                actions = {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::updateSearch,
                        placeholder = { Text("Rechercher un outil...") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        modifier = Modifier.width(280.dp).padding(end = 12.dp)
                    )
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = "Choisi pour vous",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.featuredTools, key = { it.id }) { tool ->
                        Surface(
                            onClick = { onLaunchTool(tool) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.width(136.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(tool.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = tool.title,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ToolCategory.entries) { category ->
                        FilterChip(
                            selected = state.selectedCategory == category,
                            onClick = { viewModel.selectCategory(category) },
                            label = { Text(category.label) }
                        )
                    }
                }
            }

            items(state.filteredTools, key = { it.id }) { tool ->
                ListItem(
                    headlineContent = { Text(tool.title) },
                    supportingContent = { Text(tool.description) },
                    leadingContent = {
                        Icon(tool.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    },
                    trailingContent = {
                        Icon(Icons.Outlined.ChevronRight, contentDescription = null)
                    },
                    modifier = Modifier.clickable { onLaunchTool(tool) }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}
