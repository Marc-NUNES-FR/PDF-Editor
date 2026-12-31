package org.marc.documents.editor.annotator

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
    onStrokeComplete: (Path) -> Unit,
    onTextRequest: (Offset) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    var currentPath by remember { mutableStateOf<Path?>(null) }

    val backgroundColor = when (backgroundMode) {
        PageBackgroundMode.WHITE -> Color.White
        PageBackgroundMode.SEPIA -> Color(0xFFF5F0E1)
    }

    LaunchedEffect(uri, pageIndex) {
        bitmap = null
        error = null
        var pfd: ParcelFileDescriptor? = null
        try {
            pfd = context.contentResolver.openFileDescriptor(uri, "r")
            if (pfd == null) {
                error = "Impossible d'ouvrir le fichier"
                return@LaunchedEffect
            }
            val renderer = PdfRenderer(pfd)
            try {
                if (renderer.pageCount == 0) {
                    error = "PDF vide"
                    return@LaunchedEffect
                }
                val safeIndex = pageIndex.coerceIn(0, renderer.pageCount - 1)
                val page = renderer.openPage(safeIndex)
                try {
                    val bmp = withContext(Dispatchers.Default) {
                        Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888).also { b ->
                            page.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                    }
                    bitmap = bmp
                } finally {
                    page.close()
                }
            } finally {
                renderer.close()
            }
        } catch (e: Exception) {
            error = e.message ?: "Erreur inconnue"
        } finally {
            try { pfd?.close() } catch (_: IOException) {}
        }
    }

    val isDrawingTool = currentTool != AnnotationTool.TEXT && currentTool != AnnotationTool.LASSO
    val strokeWidthPx = with(density) { toolStyle.strokeWidthDp.dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        when {
            bitmap != null ->
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = "Page PDF",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            error != null ->
                Text("Erreur : $error", modifier = Modifier.align(Alignment.Center))
            else ->
                Text("Chargement...", modifier = Modifier.align(Alignment.Center))
        }

        // Annotations texte existantes : overlay de Text composables
        annotations.texts.forEach { textAnn ->
            Text(
                text = textAnn.text,
                color = textAnn.color,
                fontSize = textAnn.textSizeSp.sp,
                modifier = Modifier.offset { intOffset(textAnn.position.x, textAnn.position.y) }
            )
        }

        // Calque de dessin
        Canvas(
            modifier = Modifier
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
                val color = if (stroke.isEraser) backgroundColor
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
                    AnnotationTool.ERASER -> backgroundColor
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

private fun intOffset(x: Float, y: Float): androidx.compose.ui.unit.IntOffset =
    androidx.compose.ui.unit.IntOffset(x.toInt(), y.toInt())
