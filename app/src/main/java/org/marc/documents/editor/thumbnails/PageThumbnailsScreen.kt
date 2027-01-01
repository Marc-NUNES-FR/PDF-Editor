package org.marc.documents.editor.thumbnails

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Cache en mémoire des miniatures rendues. */
private val thumbnailCache = mutableMapOf<String, Bitmap?>()

@Composable
private fun PageThumbnailImage(
    uri: Uri,
    pageIndex: Int,
    rotationDegrees: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val cacheKey = "$uri#$pageIndex"
    var bitmap by remember(cacheKey) { mutableStateOf(thumbnailCache[cacheKey]) }

    LaunchedEffect(cacheKey) {
        if (bitmap == null && !thumbnailCache.containsKey(cacheKey)) {
            bitmap = withContext(Dispatchers.IO) {
                var pfd: ParcelFileDescriptor? = null
                try {
                    pfd = context.contentResolver.openFileDescriptor(uri, "r")
                    if (pfd == null) { thumbnailCache[cacheKey] = null; return@withContext null }
                    val renderer = PdfRenderer(pfd)
                    try {
                        if (pageIndex >= renderer.pageCount) { thumbnailCache[cacheKey] = null; return@withContext null }
                        val page = renderer.openPage(pageIndex)
                        try {
                            val maxDim = 400
                            val scale = minOf(1f, maxDim.toFloat() / page.width, maxDim.toFloat() / page.height)
                            val bmp = Bitmap.createBitmap(
                                (page.width * scale).toInt().coerceAtLeast(1),
                                (page.height * scale).toInt().coerceAtLeast(1),
                                Bitmap.Config.ARGB_8888
                            )
                            val matrix = android.graphics.Matrix().apply { postScale(scale, scale) }
                            page.render(bmp, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            thumbnailCache[cacheKey] = bmp
                            bmp
                        } finally { page.close() }
                    } finally { renderer.close() }
                } catch (_: Exception) {
                    thumbnailCache[cacheKey] = null
                    null
                } finally {
                    try { pfd?.close() } catch (_: IOException) {}
                }
            }
        }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = "Page ${pageIndex + 1}",
            modifier = modifier.graphicsLayer { rotationZ = rotationDegrees.toFloat() },
            contentScale = ContentScale.Fit
        )
    } else {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerLow),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        }
    }
}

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
                            val uri = state.documentUri
                            if (uri != null) {
                                PageThumbnailImage(
                                    uri = uri,
                                    pageIndex = page.pageIndex,
                                    rotationDegrees = page.rotationDegrees,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                )
                            }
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
