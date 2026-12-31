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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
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

    // Chemin en cours de dessin
    var currentPath by remember { mutableStateOf<Path?>(null) }
    var currentPoints by remember { mutableStateOf(listOf<Offset>()) }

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

        // Calque d'annotation par-dessus le PDF
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(currentTool, isDrawingTool) {
                    if (!isDrawingTool) return@pointerInput
                    detectDragGestures(
                        onDragStart = { offset ->
                            val path = Path().apply { moveTo(offset.x, offset.y) }
                            currentPath = path
                            currentPoints = listOf(offset)
                        },
                        onDrag = { change, _ ->
                            val path = currentPath ?: return@detectDragGestures
                            path.lineTo(change.position.x, change.position.y)
                            currentPoints = currentPoints + change.position
                            currentPath = path
                        },
                        onDragEnd = {
                            currentPath?.let { onStrokeComplete(it) }
                            currentPath = null
                            currentPoints = emptyList()
                        },
                        onDragCancel = {
                            currentPath = null
                            currentPoints = emptyList()
                        }
                    )
                }
        ) {
            val strokeWidthPx = with(density) { toolStyle.strokeWidthDp.toPx() }

            // Annotations existantes
            annotations.strokes.forEach { stroke ->
                drawPath(
                    path = stroke.path,
                    color = if (stroke.isEraser) backgroundColor else stroke.color.copy(alpha = if (stroke.isHighlighter) 0.4f else 1f),
                    style = Stroke(width = stroke.strokeWidth, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
                )
            }

            // Annotations texte
            annotations.texts.forEach { textAnn ->
                val paint = android.graphics.Paint().apply {
                    color = androidx.core.graphics.ColorUtils.setAlphaComponent(
                        android.graphics.Color.argb(
                            (textAnn.color.alpha * 255).toInt(),
                            (textAnn.color.red * 255).toInt(),
                            (textAnn.color.green * 255).toInt(),
                            (textAnn.color.blue * 255).toInt()
                        ),
                        255
                    )
                    textSize = with(density) { textAnn.textSizeSp.toPx() }
                    isAntiAlias = true
                }
                drawContext.canvas.nativeCanvas.drawText(
                    textAnn.text,
                    textAnn.position.x,
                    textAnn.position.y,
                    paint
                )
            }

            // Chemin en cours
            currentPath?.let { path ->
                val tool = currentTool
                val color = when {
                    tool == AnnotationTool.ERASER -> backgroundColor
                    tool == AnnotationTool.HIGHLIGHTER -> toolStyle.color.copy(alpha = 0.4f)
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
                    style = Stroke(width = width, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
                )
            }
        }
    }
}
