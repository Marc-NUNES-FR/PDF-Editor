package org.marc.documents.editor.annotator

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CopyAll
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

@Composable
fun AnnotatablePdfPage(
    uri: Uri,
    pageIndex: Int,
    backgroundMode: PageBackgroundMode,
    annotations: PageAnnotations,
    currentTool: AnnotationTool,
    toolStyle: ToolStyle,
    selectedTextId: String? = null,
    pdfPageText: org.marc.documents.editor.pdf.PdfPageText? = null,
    onStrokeComplete: (Path) -> Unit,
    onTextRequest: (Offset) -> Unit,
    onTextSelected: (String?) -> Unit = {},
    onTextMoved: (String, Offset) -> Unit = { _, _ -> },
    onEditText: (String) -> Unit = {},
    onDuplicateText: (String) -> Unit = {},
    onRotateText: (String) -> Unit = {},
    onDeleteText: (String) -> Unit = {},
    onTextRegionMark: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    // Recycler l'ancien bitmap quand il change ou à la destruction
    DisposableEffect(bitmap) {
        onDispose {
            bitmap?.recycle()
        }
    }

    var currentPath by remember { mutableStateOf<Path?>(null) }

    // Fond de la PAGE uniquement (pas de tout l'écran)
    val pageBackgroundColor = when (backgroundMode) {
        PageBackgroundMode.WHITE -> Color.White
        PageBackgroundMode.SEPIA -> Color(0xFFF5F0E1)
    }

    LaunchedEffect(uri, pageIndex) {
        bitmap = null
        error = null
        withContext(Dispatchers.IO) {
            var pfd: ParcelFileDescriptor? = null
            try {
                pfd = context.contentResolver.openFileDescriptor(uri, "r")
                if (pfd == null) {
                    error = "Impossible d'ouvrir le fichier"
                    return@withContext
                }
                val renderer = PdfRenderer(pfd)
                try {
                    if (renderer.pageCount == 0) {
                        error = "PDF vide"
                        return@withContext
                    }
                    val safeIndex = pageIndex.coerceIn(0, renderer.pageCount - 1)
                    val page = renderer.openPage(safeIndex)
                    try {
                        // Limiter la taille du bitmap pour éviter OutOfMemoryError
                        val maxDimension = 2048
                        val scale = minOf(
                            1f,
                            maxDimension.toFloat() / page.width,
                            maxDimension.toFloat() / page.height
                        )
                        val renderWidth = (page.width * scale).toInt().coerceAtLeast(1)
                        val renderHeight = (page.height * scale).toInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(renderWidth, renderHeight, Bitmap.Config.ARGB_8888)
                        val matrix = android.graphics.Matrix().apply { postScale(scale, scale) }
                        page.render(bmp, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmap = bmp
                    } finally {
                        page.close()
                    }
                } finally {
                    renderer.close()
                }
            } catch (e: Exception) {
                error = e.message ?: "Erreur inconnue"
            } catch (e: OutOfMemoryError) {
                error = "Mémoire insuffisante pour afficher cette page"
            } finally {
                try { pfd?.close() } catch (_: IOException) {}
            }
        }
    }

    val isDrawingTool = currentTool != AnnotationTool.TEXT && currentTool != AnnotationTool.LASSO
    val strokeWidthPx = with(density) { toolStyle.strokeWidthDp.dp.toPx() }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val constraintWidth = maxWidth
        val constraintHeight = maxHeight

        when {
            bitmap == null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(if (error != null) "Erreur : $error" else "Chargement...")
                }
                return@BoxWithConstraints
            }
        }

        // Calculer la taille de la page en respectant le ratio du PDF,
        // en l'ajustant dans les contraintes disponibles.
        val pdfWidth = bitmap!!.width.toFloat()
        val pdfHeight = bitmap!!.height.toFloat()
        val scale = minOf(
            constraintWidth.value / pdfWidth,
            constraintHeight.value / pdfHeight
        )
        val pageWidthDp = (pdfWidth * scale).dp
        val pageHeightDp = (pdfHeight * scale).dp

        // La page elle-même : fond blanc ou sépia, ratio exact du PDF.
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .width(pageWidthDp)
                .height(pageHeightDp)
                .background(pageBackgroundColor)
        ) {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = "Page PDF",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds
            )

            // Annotations texte existantes : sélectionnables et déplaçables
            annotations.texts.forEach { textAnn ->
                val isSelected = textAnn.id == selectedTextId
                Text(
                    text = textAnn.text,
                    color = textAnn.color,
                    fontSize = textAnn.textSizeSp.sp,
                    fontFamily = when (textAnn.fontFamily) {
                        "Serif" -> androidx.compose.ui.text.font.FontFamily.Serif
                        "Monospace" -> androidx.compose.ui.text.font.FontFamily.Monospace
                        else -> androidx.compose.ui.text.font.FontFamily.Default
                    },
                    fontWeight = if (textAnn.bold) androidx.compose.ui.text.font.FontWeight.Bold
                    else androidx.compose.ui.text.font.FontWeight.Normal,
                    fontStyle = if (textAnn.italic) androidx.compose.ui.text.font.FontStyle.Italic
                    else androidx.compose.ui.text.font.FontStyle.Normal,
                    modifier = Modifier
                        .offset { intOffset(textAnn.position.x, textAnn.position.y) }
                        .graphicsLayer { rotationZ = textAnn.rotationDegrees }
                        .then(
                            if (isSelected) Modifier
                                .background(Color(0x220030AC))
                                .border(
                                    width = 1.dp,
                                    color = Color(0xFF2563EB),
                                    shape = RoundedCornerShape(2.dp)
                                )
                                .pointerInput(textAnn.id) {
                                    var startPos = textAnn.position
                                    var totalDrag = Offset.Zero
                                    detectDragGestures(
                                        onDragStart = {
                                            startPos = textAnn.position
                                            totalDrag = Offset.Zero
                                        },
                                        onDrag = { _, dragAmount ->
                                            totalDrag += dragAmount
                                            onTextMoved(textAnn.id, startPos + totalDrag)
                                        },
                                        onDragEnd = {},
                                        onDragCancel = {}
                                    )
                                }
                            else Modifier.clickable { onTextSelected(textAnn.id) }
                        )
                )

                // Barre d'outils flottante au-dessus du texte sélectionné
                if (isSelected) {
                    Row(
                        modifier = Modifier
                            .offset {
                                intOffset(
                                    textAnn.position.x,
                                    (textAnn.position.y - 48.dp.toPx()).coerceAtLeast(0f)
                                )
                            }
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        FloatingToolButton(Icons.Outlined.Edit, "Modifier") { onEditText(textAnn.id) }
                        FloatingToolButton(Icons.Outlined.CopyAll, "Dupliquer") { onDuplicateText(textAnn.id) }
                        FloatingToolButton(Icons.Outlined.RotateRight, "Pivoter") { onRotateText(textAnn.id) }
                        FloatingToolButton(Icons.Outlined.DeleteOutline, "Supprimer") { onDeleteText(textAnn.id) }
                    }
                }
            }

            // Marquages de texte PDF (surlignage/soulignement/barré) +
            // detection de tap sur une ligne de texte quand l'outil de marquage est actif
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(currentTool, pdfPageText) {
                        val markType = when (currentTool) {
                            AnnotationTool.HIGHLIGHTER -> TextMarkType.HIGHLIGHT
                            AnnotationTool.STRIKE -> TextMarkType.STRIKE
                            AnnotationTool.SQUIGGLY -> TextMarkType.UNDERLINE
                            else -> null
                        }
                        val pageText = pdfPageText
                        if (markType == null || pageText == null) return@pointerInput
                        detectTapGestures { offset ->
                            val lines = pageText.lines
                            val hitIndex = lines.indexOfFirst { line ->
                                val left = line.left * this.size.width
                                val top = line.top * this.size.height
                                val right = line.right * this.size.width
                                val bottom = line.bottom * this.size.height
                                offset.x in left..right && offset.y in top..bottom
                            }
                            if (hitIndex >= 0) onTextRegionMark(hitIndex)
                        }
                    }
            ) {
                annotations.textRegions.forEach { region ->
                    val line = pdfPageText?.lines?.getOrNull(region.lineIndex) ?: return@forEach
                    val left = line.left * size.width
                    val top = line.top * size.height
                    val right = line.right * size.width
                    val bottom = line.bottom * size.height
                    when (region.type) {
                        TextMarkType.HIGHLIGHT -> drawRect(
                            color = region.color.copy(alpha = 0.4f),
                            topLeft = Offset(left, top),
                            size = androidx.compose.ui.geometry.Size(right - left, bottom - top)
                        )
                        TextMarkType.UNDERLINE -> drawLine(
                            color = region.color,
                            start = Offset(left, bottom),
                            end = Offset(right, bottom),
                            strokeWidth = 2.dp.toPx()
                        )
                        TextMarkType.STRIKE -> drawLine(
                            color = region.color,
                            start = Offset(left, (top + bottom) / 2f),
                            end = Offset(right, (top + bottom) / 2f),
                            strokeWidth = 2.dp.toPx()
                        )
                    }
                }
            }

            // Calque de dessin par-dessus la page
            Canvas(                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(currentTool, isDrawingTool) {
                        if (!isDrawingTool) return@pointerInput
                        detectDragGestures(
                            onDragStart = { offset ->
                                currentPath = Path().apply { moveTo(offset.x, offset.y) }
                            },
                            onDrag = { change, _ ->
                                currentPath?.lineTo(change.position.x, change.position.y)
                            },
                            onDragEnd = {
                                currentPath?.let { onStrokeComplete(it) }
                                currentPath = null
                            },
                            onDragCancel = {
                                currentPath = null
                            }
                        )
                    }
            ) {
                // Annotations de traits existantes
                annotations.strokes.forEach { stroke ->
                    val color = if (stroke.isEraser) pageBackgroundColor
                    else if (stroke.isHighlighter) stroke.color.copy(alpha = 0.4f)
                    else stroke.color
                    drawPath(
                        path = stroke.path,
                        color = color,
                        style = Stroke(
                            width = stroke.strokeWidth,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                // Chemin en cours de dessin
                currentPath?.let { path ->
                    val tool = currentTool
                    val color = when (tool) {
                        AnnotationTool.ERASER -> pageBackgroundColor
                        AnnotationTool.HIGHLIGHTER -> toolStyle.color.copy(alpha = 0.4f)
                        else -> toolStyle.color
                    }
                    val width = when (tool) {
                        AnnotationTool.ERASER -> strokeWidthPx * 4
                        AnnotationTool.HIGHLIGHTER -> strokeWidthPx * 3
                        else -> strokeWidthPx
                    }
                    drawPath(
                        path = path,
                        color = color,
                        style = Stroke(
                            width = width,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }

            // Zone de clic pour l'outil texte
            if (currentTool == AnnotationTool.TEXT) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset -> onTextRequest(offset) },
                                onDrag = { _, _ -> },
                                onDragEnd = {},
                                onDragCancel = {}
                            )
                        }
                )
            }
        }
    }
}

private fun intOffset(x: Float, y: Float): androidx.compose.ui.unit.IntOffset =
    androidx.compose.ui.unit.IntOffset(x.toInt(), y.toInt())

@Composable
private fun FloatingToolButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick, modifier = Modifier.size(32.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurface
        )
    }
}
