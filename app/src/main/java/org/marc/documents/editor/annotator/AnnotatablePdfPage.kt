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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Style de dessin pour chaque outil. */
enum class StrokeStyle {
    SOLID,      // Stylo : trait opaque uniforme
    HIGHLIGHT,  // Surligneur : trait épais semi-transparent
    ERASER,     // Gomme : efface (couleur de fond)
    UNDERLINE,  // Soulignement : ligne fine
    STRIKE,     // Barré : ligne fine
    NOTE,       // Note : icône à l endroit du clic
    TEXT,       // Texte : ouverture du dialogue
    MEASURE,    // Mesure : ligne avec distance affichée
    REDACT      // Rédiger : rectangle noir opaque
}

fun AnnotationTool.strokeStyle(): StrokeStyle = when (this) {
    AnnotationTool.PEN, AnnotationTool.MAGIC_DRAW -> StrokeStyle.SOLID
    AnnotationTool.HIGHLIGHTER -> StrokeStyle.HIGHLIGHT
    AnnotationTool.ERASER -> StrokeStyle.ERASER
    AnnotationTool.SQUIGGLY -> StrokeStyle.UNDERLINE
    AnnotationTool.STRIKE -> StrokeStyle.STRIKE
    AnnotationTool.NOTE, AnnotationTool.CALLOUT -> StrokeStyle.NOTE
    AnnotationTool.TEXT -> StrokeStyle.TEXT
    AnnotationTool.MEASURE -> StrokeStyle.MEASURE
    AnnotationTool.REDACT -> StrokeStyle.REDACT
    AnnotationTool.LASSO -> StrokeStyle.SOLID
}

@Composable
fun AnnotatablePdfPage(
    uri: Uri,
    pageIndex: Int,
    backgroundMode: PageBackgroundMode,
    annotations: PageAnnotations,
    currentTool: AnnotationTool,
    toolStyle: ToolStyle,
    selectedTextId: String? = null,
    onStrokeComplete: (Path) -> Unit,
    onTextRequest: (Offset) -> Unit,
    onNoteRequest: (Offset) -> Unit = {},
    onTextSelected: (String?) -> Unit = {},
    onTextMoved: (String, Offset) -> Unit = { _, _ -> },
    onEditText: (String) -> Unit = {},
    onDuplicateText: (String) -> Unit = {},
    onRotateText: (String) -> Unit = {},
    onDeleteText: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    // Points du trait en cours — liste au lieu de Path mutable pour éviter
    // les recompositions coûteuses à chaque point (cause du délai de 1s).
    var currentPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }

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

    val strokeStyle = currentTool.strokeStyle()
    val isDrawingTool = strokeStyle != StrokeStyle.TEXT && strokeStyle != StrokeStyle.NOTE
    val strokeWidthPx = with(density) { toolStyle.strokeWidthDp.dp.toPx() }
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        when {
            bitmap == null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(if (error != null) "Erreur : $error" else "Chargement...")
                }
                return@BoxWithConstraints
            }
        }

        val constraintWidth = maxWidth
        val constraintHeight = maxHeight
        val pdfWidth = bitmap!!.width.toFloat()
        val pdfHeight = bitmap!!.height.toFloat()
        val scale = minOf(
            constraintWidth.value / pdfWidth,
            constraintHeight.value / pdfHeight
        )
        val pageWidthDp = (pdfWidth * scale).dp
        val pageHeightDp = (pdfHeight * scale).dp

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

            // Zone de clic pour l'outil texte (en dessous des textes existants)
            if (strokeStyle == StrokeStyle.TEXT) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures { offset -> onTextRequest(offset) }
                        }
                )
            }

            // Zone de clic pour les notes (tap place une note)
            if (strokeStyle == StrokeStyle.NOTE) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures { offset -> onNoteRequest(offset) }
                        }
                )
            }

            // Annotations texte existantes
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

            // Notes (icônes jaunes avec texte au survol/clic)
            annotations.notes.forEach { note ->
                Box(
                    modifier = Modifier
                        .offset { intOffset(note.position.x, note.position.y) }
                        .size(28.dp)
                        .background(note.color, RoundedCornerShape(50))
                        .border(1.dp, Color.Black.copy(alpha = 0.3f), RoundedCornerShape(50))
                        .clickable {
                            // Afficher le contenu de la note — pour l'instant on utilise un Toast
                            android.widget.Toast.makeText(
                                context,
                                note.note.ifBlank { "Note vide" },
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "💬",
                        fontSize = 14.sp
                    )
                }
            }

            // Calque de dessin
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(currentTool, isDrawingTool) {
                        if (!isDrawingTool) return@pointerInput
                        detectDragGestures(
                            onDragStart = { offset ->
                                currentPoints = listOf(offset)
                            },
                            onDrag = { change, _ ->
                                currentPoints = currentPoints + change.position
                            },
                            onDragEnd = {
                                if (currentPoints.size >= 2) {
                                    val path = Path().apply {
                                        moveTo(currentPoints.first().x, currentPoints.first().y)
                                        currentPoints.drop(1).forEach { lineTo(it.x, it.y) }
                                    }
                                    onStrokeComplete(path)
                                }
                                currentPoints = emptyList()
                            },
                            onDragCancel = {
                                currentPoints = emptyList()
                            }
                        )
                    }
            ) {
                // Annotations de traits existantes
                annotations.strokes.forEach { stroke ->
                    val color = when {
                        stroke.isEraser -> pageBackgroundColor
                        stroke.isHighlighter -> stroke.color.copy(alpha = 0.4f)
                        else -> stroke.color
                    }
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

                // Trait en cours — style adapté à l'outil
                if (currentPoints.size >= 2) {
                    val path = Path().apply {
                        moveTo(currentPoints.first().x, currentPoints.first().y)
                        currentPoints.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    when (strokeStyle) {
                        StrokeStyle.SOLID -> drawPath(
                            path = path,
                            color = toolStyle.color,
                            style = Stroke(
                                width = strokeWidthPx,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                        StrokeStyle.HIGHLIGHT -> drawPath(
                            path = path,
                            color = toolStyle.color.copy(alpha = 0.4f),
                            style = Stroke(
                                width = strokeWidthPx * 3,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                        StrokeStyle.ERASER -> drawPath(
                            path = path,
                            color = pageBackgroundColor,
                            style = Stroke(
                                width = strokeWidthPx * 4,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                        StrokeStyle.UNDERLINE -> {
                            // Ligne fine au "bas" du trait (offset vertical)
                            drawPath(
                                path = path,
                                color = toolStyle.color,
                                style = Stroke(
                                    width = 2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                        StrokeStyle.STRIKE -> drawPath(
                            path = path,
                            color = toolStyle.color,
                            style = Stroke(
                                width = 2.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                        StrokeStyle.MEASURE -> {
                            // Ligne de mesure avec extrémités
                            val start = currentPoints.first()
                            val end = currentPoints.last()
                            drawLine(
                                color = toolStyle.color,
                                start = start,
                                end = end,
                                strokeWidth = 2.dp.toPx()
                            )
                            // Points aux extrémités
                            drawCircle(toolStyle.color, 6.dp.toPx(), start)
                            drawCircle(toolStyle.color, 6.dp.toPx(), end)
                            // Distance au milieu
                            val distancePx = kotlin.math.hypot(end.x - start.x, end.y - start.y)
                            val distanceDp = with(density) { distancePx.toDp() }
                            val midX = (start.x + end.x) / 2f
                            val midY = (start.y + end.y) / 2f
                            val paint = android.graphics.Paint().apply {
                                color = android.graphics.Color.argb(
                                    (toolStyle.color.alpha * 255).toInt(),
                                    (toolStyle.color.red * 255).toInt(),
                                    (toolStyle.color.green * 255).toInt(),
                                    (toolStyle.color.blue * 255).toInt()
                                )
                                textSize = with(density) { 14.sp.toPx() }
                                isAntiAlias = true
                            }
                            drawContext.canvas.nativeCanvas.drawText(
                                "${distanceDp.value.toInt()} dp",
                                midX,
                                midY - 10.dp.toPx(),
                                paint
                            )
                        }
                        StrokeStyle.REDACT -> {
                            // Couverture noire opaque (rédaction)
                            drawPath(
                                path = path,
                                color = Color.Black,
                                style = Stroke(
                                    width = strokeWidthPx * 6,
                                    cap = StrokeCap.Square,
                                    join = StrokeJoin.Miter
                                )
                            )
                        }
                        else -> drawPath(
                            path = path,
                            color = toolStyle.color,
                            style = Stroke(width = strokeWidthPx)
                        )
                    }
                }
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
