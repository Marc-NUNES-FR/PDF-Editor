package org.marc.documents.editor.thumbnails

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageThumbnailsScreen(
    viewModel: PageThumbnailsViewModel,
    onNavigateBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceDim,
        topBar = {
            TopAppBar(
                title = { Text("Vignettes des pages (${state.selectedCount} sél.)") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Retour")
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::rotateSelectedPages) {
                        Icon(Icons.Outlined.RotateRight, contentDescription = "Pivoter")
                    }
                    IconButton(onClick = viewModel::deleteSelectedPages) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Supprimer")
                    }
                }
            )
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 150.dp),
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.weight(2f).fillMaxHeight()
            ) {
                itemsIndexed(state.pages, key = { _, p -> p.pageIndex }) { index, page ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            width = if (page.isSelected) 2.dp else 1.dp,
                            color = if (page.isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .aspectRatio(0.75f)
                            .clickable { viewModel.togglePageSelection(page.pageIndex) }
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(8.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .graphicsLayer { rotationZ = page.rotationDegrees.toFloat() }
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            )
                            Text("Page ${index + 1}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            ViewModePanel(
                config = state.viewMode,
                onUpdate = viewModel::updateViewMode,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .padding(16.dp)
            )
        }
    }
}

@Composable
private fun ViewModePanel(
    config: ViewModeConfig,
    onUpdate: ((ViewModeConfig) -> ViewModeConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Mode de visualisation", style = MaterialTheme.typography.titleMedium)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = config.layoutMode == PageLayoutMode.SINGLE,
                onClick = { onUpdate { it.copy(layoutMode = PageLayoutMode.SINGLE) } },
                label = { Text("Page unique") }
            )
            FilterChip(
                selected = config.layoutMode == PageLayoutMode.DOUBLE,
                onClick = { onUpdate { it.copy(layoutMode = PageLayoutMode.DOUBLE) } },
                label = { Text("Double page") }
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = config.scrollDirection == ScrollDirectionMode.VERTICAL,
                onClick = { onUpdate { it.copy(scrollDirection = ScrollDirectionMode.VERTICAL) } },
                label = { Text("Vertical") }
            )
            FilterChip(
                selected = config.scrollDirection == ScrollDirectionMode.HORIZONTAL,
                onClick = { onUpdate { it.copy(scrollDirection = ScrollDirectionMode.HORIZONTAL) } },
                label = { Text("Horizontal") }
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReaderColorMode.entries.forEach { mode ->
                FilterChip(
                    selected = config.colorMode == mode,
                    onClick = { onUpdate { it.copy(colorMode = mode) } },
                    label = {
                        Text(
                            when (mode) {
                                ReaderColorMode.LIGHT -> "Clair"
                                ReaderColorMode.SEPIA -> "Sépia"
                                ReaderColorMode.NIGHT -> "Nuit"
                            }
                        )
                    }
                )
            }
        }
    }
}
