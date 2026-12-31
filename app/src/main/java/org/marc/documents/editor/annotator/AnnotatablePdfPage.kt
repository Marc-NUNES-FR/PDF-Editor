package org.marc.documents.editor.annotator

import android.graphics.Bitmap
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CopyAll
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.HideSource
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.max

/** Style de dessin pour chaque outil. */
enum class StrokeStyle {
    SOLID, HIGHLIGHT, ERASER, UNDERLINE, STRIKE, NOTE, TEXT, MEASURE, REDACT, LASSO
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
    AnnotationTool.LASSO -> StrokeStyle.LASSO
    AnnotationTool.SELECT_RECT -> StrokeStyle.LASSO // même rendu, rectangle
}

@OptIn(ExperimentalTextApi::class)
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
    onEditContent: (String) -> Unit = {},
    onOpenStylePanel: (String) -> Unit = {},
    onDuplicateText: (String) -> Unit = {},
    onRotateText: (String) -> Unit = {},
    onDeleteText: (String) -> Unit = {},
    onTextResize: (String, Float) -> Unit = { _, _ -> },
    onTextRotateTo: (String, Float) -> Unit = { _, _ -> },
    onTextStyleUpdate: (String, TextAnnotation) -> Unit = { _, _ -> },
    onLassoComplete: (List<Offset>) -> Unit = {},
    selectedLassoId: String? = null,
    onLassoSelected: (String?) -> Unit = {},
    onLassoRedact: (String) -> Unit = {},
    onLassoDelete: (String) -> Unit = {},
    inlineTextPosition: Offset? = null,
    inlineTextContent: String = "",
    onInlineTextChange: (String) -> Unit = {},
    onInlineTextSave: (String) -> Unit = {},
    onInlineTextCancel: () -> Unit = {},
    interactionsEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var currentPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }

    // Zoom / pan
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    // Dimensions de la page à l'écran (en px) pour limiter le pan
    var pageWidthPx by remember { mutableFloatStateOf(0f) }
    var pageHeightPx by remember { mutableFloatStateOf(0f) }
    // Bucket de qualité : 1 = normal, 2 = zoomé, 4 = zoomé fort (cap pour éviter OOM)
    var qualityBucket by remember { mutableIntStateOf(1) }
    val transformableState = rememberTransformableState { zoom, pan, _ ->
        scale = (zoom * scale).coerceIn(0.5f, 5f)
        // Limiter le pan pour que la page reste toujours visible à l'écran
        val maxOffsetX = pageWidthPx * scale / 2f
        val maxOffsetY = pageHeightPx * scale / 2f
        offsetX = (offsetX + pan.x).coerceIn(-maxOffsetX, maxOffsetX)
        offsetY = (offsetY + pan.y).coerceIn(-maxOffsetY, maxOffsetY)
    }

    // Mettre à jour le bucket de qualité selon le niveau de zoom
    LaunchedEffect(scale) {
        val newBucket = when {
            scale >= 3f -> 4
            scale >= 1.5f -> 2
            else -> 1
        }
        if (newBucket != qualityBucket) qualityBucket = newBucket
    }

    val pageBackgroundColor = when (backgroundMode) {
        PageBackgroundMode.WHITE -> Color.White
        PageBackgroundMode.SEPIA -> Color(0xFFF5F0E1)
    }

    // Reset quand on change de document ou de page
    LaunchedEffect(uri, pageIndex) {
        scale = 1f
        offsetX = 0f
        offsetY = 0f
        qualityBucket = 1
        bitmap = null
        error = null
    }

    // Rendre la page à la résolution adaptée au bucket de qualité
    LaunchedEffect(uri, pageIndex, qualityBucket) {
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
                        // QualitéAdaptative : plus on zoome, plus on rend en haute résolution
                        val maxDimension = (2048 * qualityBucket).coerceAtMost(4096)
                        val renderScale = minOf(1f, maxDimension.toFloat() / page.width, maxDimension.toFloat() / page.height)
                        val renderWidth = (page.width * renderScale).toInt().coerceAtLeast(1)
                        val renderHeight = (page.height * renderScale).toInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(renderWidth, renderHeight, Bitmap.Config.ARGB_8888)
                        val matrix = android.graphics.Matrix().apply { postScale(renderScale, renderScale) }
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
    val isDrawingTool = interactionsEnabled && strokeStyle !in setOf(StrokeStyle.TEXT, StrokeStyle.NOTE)
    val tapEnabled = interactionsEnabled && strokeStyle in setOf(StrokeStyle.TEXT, StrokeStyle.NOTE)
    val zoomEnabled = interactionsEnabled && (strokeStyle == StrokeStyle.TEXT || strokeStyle == StrokeStyle.NOTE)
    val strokeWidthPx = with(density) { toolStyle.strokeWidthDp.dp.toPx() }

    // Vider le trait en cours au changement d'outil
    LaunchedEffect(currentTool) {
        currentPoints = emptyList()
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        if (bitmap == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (error != null) "Erreur : $error" else "Chargement...")
            }
            return@BoxWithConstraints
        }

        val constraintWidth = maxWidth
        val constraintHeight = maxHeight
        val pdfWidth = bitmap!!.width.toFloat()
        val pdfHeight = bitmap!!.height.toFloat()
        val fitScale = minOf(constraintWidth.value / pdfWidth, constraintHeight.value / pdfHeight)
        val pageWidthDp = (pdfWidth * fitScale).dp
        val pageHeightDp = (pdfHeight * fitScale).dp
        // Mettre à jour les dimensions en px pour le clamp du pan
        LaunchedEffect(pageWidthDp, pageHeightDp) {
            pageWidthPx = with(density) { pageWidthDp.toPx() }
            pageHeightPx = with(density) { pageHeightDp.toPx() }
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .then(
                    if (zoomEnabled) Modifier.transformable(transformableState) else Modifier
                )
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offsetX
                    translationY = offsetY
                }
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

            // Zone de désélection — en dessous de tout, reçoit les taps sur du vide
            if (interactionsEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures {
                                onTextSelected(null)
                                onLassoSelected(null)
                            }
                        }
                )
            }

            // Zone de tap pour créer un nouveau texte/note — EN DESSOUS des textes
            // existants pour qu'ils puissent être cliqués en priorité.
            if (tapEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(strokeStyle) {
                            detectTapGestures { tapOffset ->
                                if (strokeStyle == StrokeStyle.TEXT) {
                                    onTextRequest(tapOffset)
                                } else {
                                    onNoteRequest(tapOffset)
                                }
                            }
                        }
                )
            }

            // Annotations texte existantes : tap pour sélectionner, drag pour déplacer
            annotations.texts.forEach { textAnn ->
                val isSelected = textAnn.id == selectedTextId
                Text(
                    text = textAnn.text,
                    color = textAnn.color.copy(alpha = textAnn.opacity),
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
                    textAlign = when (textAnn.horizontalAlign) {
                        1 -> androidx.compose.ui.text.style.TextAlign.Center
                        2 -> androidx.compose.ui.text.style.TextAlign.Right
                        else -> androidx.compose.ui.text.style.TextAlign.Left
                    },
                    modifier = Modifier
                        .offset { intOffset(textAnn.position.x, textAnn.position.y) }
                        .graphicsLayer {
                            rotationZ = textAnn.rotationDegrees
                            alpha = textAnn.opacity
                        }
                        .then(
                            Modifier
                                .then(
                                    if (textAnn.fillColor != null) Modifier.background(textAnn.fillColor)
                                    else Modifier
                                )
                                .then(
                                    if (textAnn.borderColor != null) Modifier.border(
                                        width = textAnn.borderWidthDp.dp,
                                        color = textAnn.borderColor
                                    )
                                    else Modifier
                                )
                        )
                        .then(
                            if (!interactionsEnabled) Modifier
                            else if (isSelected) Modifier
                                .then(
                                    if (textAnn.borderColor == null) Modifier.border(1.dp, Color(0xFF2563EB), RoundedCornerShape(2.dp))
                                    else Modifier
                                )
                                // Consomme le tap (ne fait rien) pour ne pas descendre
                                // à la zone de création de texte en dessous.
                                .clickable { }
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

                if (isSelected && interactionsEnabled) {
                    // Mesurer le texte pour connaître ses dimensions
                    val textLayout = textMeasurer.measure(
                        text = textAnn.text,
                        style = androidx.compose.ui.text.TextStyle(
                            fontSize = textAnn.textSizeSp.sp,
                            fontFamily = when (textAnn.fontFamily) {
                                "Serif" -> androidx.compose.ui.text.font.FontFamily.Serif
                                "Monospace" -> androidx.compose.ui.text.font.FontFamily.Monospace
                                else -> androidx.compose.ui.text.font.FontFamily.Default
                            },
                            fontWeight = if (textAnn.bold) androidx.compose.ui.text.font.FontWeight.Bold
                            else androidx.compose.ui.text.font.FontWeight.Normal,
                            fontStyle = if (textAnn.italic) androidx.compose.ui.text.font.FontStyle.Italic
                            else androidx.compose.ui.text.font.FontStyle.Normal
                        )
                    )
                    val textWidth = textLayout.size.width.toFloat()
                    val textHeight = textLayout.size.height.toFloat()

                    // Barre d'outils flottante au-dessus du texte (icônes → popup au clic)
                    var showTextMenu by remember(textAnn.id) { mutableStateOf(false) }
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
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        FloatingToolButton(Icons.Outlined.Palette, "Style") { onOpenStylePanel(textAnn.id) }
                        FloatingToolButton(Icons.Outlined.Edit, "Modifier le texte") { onEditContent(textAnn.id) }
                        FloatingToolButton(Icons.Outlined.CopyAll, "Dupliquer") { onDuplicateText(textAnn.id) }
                        FloatingToolButton(Icons.Outlined.DeleteOutline, "Supprimer") { onDeleteText(textAnn.id) }
                        Box {
                            FloatingToolButton(Icons.Outlined.MoreVert, "Plus") {
                                showTextMenu = true
                            }
                            androidx.compose.material3.DropdownMenu(
                                expanded = showTextMenu,
                                onDismissRequest = { showTextMenu = false }
                            ) {
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text("Dupliquer") },
                                    onClick = {
                                        showTextMenu = false
                                        onDuplicateText(textAnn.id)
                                    }
                                )
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text("Aplatir") },
                                    enabled = false,
                                    onClick = { showTextMenu = false }
                                )
                            }
                        }
                    }

                    // Poignée de rotation — drag pour tourner en live autour du centre
                    val rotateCx = textAnn.position.x + textWidth / 2f
                    val rotateCy = textAnn.position.y + textHeight / 2f
                    val rotateHandleDist = with(density) { 32.dp.toPx() }
                    val rotateHandlePos = Offset(rotateCx, textAnn.position.y + textHeight + rotateHandleDist)
                    Box(
                        modifier = Modifier
                            .offset { intOffset(rotateHandlePos.x - 16.dp.toPx(), rotateHandlePos.y - 16.dp.toPx()) }
                            .size(32.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                            .border(1.dp, Color(0xFF2563EB), RoundedCornerShape(50))
                            .pointerInput(textAnn.id) {
                                val center = Offset(rotateCx, rotateCy)
                                detectDragGestures(
                                    onDragStart = {},
                                    onDrag = { change, _ ->
                                        val angleRad = kotlin.math.atan2(
                                            change.position.y - center.y,
                                            change.position.x - center.x
                                        )
                                        val angleDeg = Math.toDegrees(angleRad.toDouble()).toFloat() + 90f
                                        onTextRotateTo(textAnn.id, angleDeg)
                                    },
                                    onDragEnd = {},
                                    onDragCancel = {}
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.RotateRight,
                            contentDescription = "Tourner",
                            modifier = Modifier.size(18.dp),
                            tint = Color(0xFF2563EB)
                        )
                    }

                    // Poignées de redimensionnement : 4 coins + 4 milieux des côtés
                    val handleSize = with(density) { 12.dp.toPx() }
                    val cx = textAnn.position.x + textWidth / 2f
                    val cy = textAnn.position.y + textHeight / 2f
                    val center = Offset(cx, cy)
                    val handles = listOf(
                        Offset(textAnn.position.x, textAnn.position.y), // coin haut-gauche
                        Offset(cx, textAnn.position.y), // milieu haut
                        Offset(textAnn.position.x + textWidth, textAnn.position.y), // coin haut-droit
                        Offset(textAnn.position.x + textWidth, cy), // milieu droit
                        Offset(textAnn.position.x + textWidth, textAnn.position.y + textHeight), // coin bas-droit
                        Offset(cx, textAnn.position.y + textHeight), // milieu bas
                        Offset(textAnn.position.x, textAnn.position.y + textHeight), // coin bas-gauche
                        Offset(textAnn.position.x, cy) // milieu gauche
                    )
                    handles.forEachIndexed { index, handlePos ->
                        Box(
                            modifier = Modifier
                                .offset { intOffset(handlePos.x - handleSize / 2, handlePos.y - handleSize / 2) }
                                .size(12.dp)
                                .background(Color.White, RoundedCornerShape(50))
                                .border(2.dp, Color(0xFF2563EB), RoundedCornerShape(50))
                                .pointerInput(textAnn.id, index) {
                                    val startSize = textAnn.textSizeSp
                                    var startDist = 1f
                                    detectDragGestures(
                                        onDragStart = {
                                            startDist = kotlin.math.hypot(
                                                handlePos.x - center.x,
                                                handlePos.y - center.y
                                            ).coerceAtLeast(1f)
                                        },
                                        onDrag = { change, _ ->
                                            val currentDist = kotlin.math.hypot(
                                                change.position.x - center.x,
                                                change.position.y - center.y
                                            )
                                            val ratio = (currentDist / startDist).coerceIn(0.3f, 3f)
                                            onTextResize(textAnn.id, (startSize * ratio).coerceIn(8f, 72f))
                                        },
                                        onDragEnd = {},
                                        onDragCancel = {}
                                    )
                                }
                        )
                    }
                }
            }

            // Notes
            annotations.notes.forEach { note ->
                Box(
                    modifier = Modifier
                        .offset { intOffset(note.position.x, note.position.y) }
                        .size(28.dp)
                        .background(note.color, RoundedCornerShape(50))
                        .border(1.dp, Color.Black.copy(alpha = 0.3f), RoundedCornerShape(50)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "💬", fontSize = 14.sp)
                }
            }

            // Calque de dessin avec vraie gomme (saveLayer + PorterDuff CLEAR)
            if (isDrawingTool) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(currentTool) {
                            var totalDragDist = 0f
                            detectDragGestures(
                                onDragStart = { offset ->
                                    currentPoints = listOf(offset)
                                    totalDragDist = 0f
                                },
                                onDrag = { change, dragAmount ->
                                    currentPoints = currentPoints + change.position
                                    totalDragDist += kotlin.math.hypot(dragAmount.x, dragAmount.y)
                                },
                                onDragEnd = {
                                    // Drag négligeable = tap → désélectionner texte/lasso
                                    if (totalDragDist < 10f) {
                                        onTextSelected(null)
                                        onLassoSelected(null)
                                    } else if (currentPoints.size >= 2) {
                                        when (currentTool) {
                                            AnnotationTool.SELECT_RECT -> {
                                                // Rectangle à partir du point de départ et du point final
                                                val start = currentPoints.first()
                                                val end = currentPoints.last()
                                                val rect = listOf(
                                                    start,
                                                    Offset(end.x, start.y),
                                                    end,
                                                    Offset(start.x, end.y)
                                                )
                                                onLassoComplete(rect)
                                            }
                                            AnnotationTool.LASSO -> {
                                                if (currentPoints.size >= 3) onLassoComplete(currentPoints)
                                            }
                                            else -> {
                                                val path = Path().apply {
                                                    moveTo(currentPoints.first().x, currentPoints.first().y)
                                                    currentPoints.drop(1).forEach { lineTo(it.x, it.y) }
                                                }
                                                onStrokeComplete(path)
                                            }
                                        }
                                    }
                                    currentPoints = emptyList()
                                },
                                onDragCancel = { currentPoints = emptyList() }
                            )
                        }
                ) {
                    // Lassos existants
                    annotations.lassos.forEach { lasso ->
                        if (lasso.points.size >= 3) {
                            val path = Path().apply {
                                moveTo(lasso.points.first().x, lasso.points.first().y)
                                lasso.points.drop(1).forEach { lineTo(it.x, it.y) }
                                close()
                            }
                            if (lasso.redacted) {
                                // Rédigé : rempli de noir opaque
                                drawPath(path = path, color = Color.Black)
                            } else {
                                val isSel = lasso.id == selectedLassoId
                                drawPath(
                                    path = path,
                                    color = lasso.color.copy(alpha = if (isSel) 1f else 0.7f),
                                    style = Stroke(
                                        width = if (isSel) 3.dp.toPx() else 2.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round,
                                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                                            floatArrayOf(8f, 4f), 0f
                                        )
                                    )
                                )
                                // Fond semi-transparent
                                drawPath(
                                    path = path,
                                    color = lasso.color.copy(alpha = if (isSel) 0.15f else 0.08f)
                                )
                            }
                        }
                    }

                    // Lasso / sélection en cours
                    if ((strokeStyle == StrokeStyle.LASSO) && currentPoints.size >= 2) {
                        val path = Path().apply {
                            if (currentTool == AnnotationTool.SELECT_RECT) {
                                // Rectangle depuis le point de départ au point actuel
                                val start = currentPoints.first()
                                val end = currentPoints.last()
                                addRect(
                                    androidx.compose.ui.geometry.Rect(
                                        offset = Offset(minOf(start.x, end.x), minOf(start.y, end.y)),
                                        size = androidx.compose.ui.geometry.Size(
                                            kotlin.math.abs(end.x - start.x),
                                            kotlin.math.abs(end.y - start.y)
                                        )
                                    )
                                )
                            } else {
                                moveTo(currentPoints.first().x, currentPoints.first().y)
                                currentPoints.drop(1).forEach { lineTo(it.x, it.y) }
                            }
                        }
                        drawPath(
                            path = path,
                            color = toolStyle.color,
                            style = Stroke(
                                width = 2.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                                    floatArrayOf(8f, 4f), 0f
                                )
                            )
                        )
                    }

                    drawIntoCanvas { composeCanvas ->
                        val c = composeCanvas.nativeCanvas
                        c.saveLayer(null, null, android.graphics.Canvas.ALL_SAVE_FLAG)

                        fun androidColor(color: Color): Int = android.graphics.Color.argb(
                            (color.alpha * 255).toInt(),
                            (color.red * 255).toInt(),
                            (color.green * 255).toInt(),
                            (color.blue * 255).toInt()
                        )

                        // Strokes normaux
                        annotations.strokes.filter { !it.isEraser }.forEach { stroke ->
                            val paint = android.graphics.Paint().apply {
                                isAntiAlias = true
                                style = android.graphics.Paint.Style.STROKE
                                strokeWidth = stroke.strokeWidth
                                strokeCap = android.graphics.Paint.Cap.ROUND
                                strokeJoin = android.graphics.Paint.Join.ROUND
                                color = androidColor(if (stroke.isHighlighter) stroke.color.copy(alpha = 0.4f) else stroke.color)
                            }
                            c.drawPath(stroke.path.asAndroidPath(), paint)
                        }

                        // Gommes : CLEAR dans le layer → révèle le PDF
                        annotations.strokes.filter { it.isEraser }.forEach { stroke ->
                            val paint = android.graphics.Paint().apply {
                                isAntiAlias = true
                                style = android.graphics.Paint.Style.STROKE
                                strokeWidth = stroke.strokeWidth * 4
                                strokeCap = android.graphics.Paint.Cap.ROUND
                                strokeJoin = android.graphics.Paint.Join.ROUND
                                xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                            }
                            c.drawPath(stroke.path.asAndroidPath(), paint)
                        }

                        // Trait en cours
                        if (currentPoints.size >= 2) {
                            val path = Path().apply {
                                moveTo(currentPoints.first().x, currentPoints.first().y)
                                currentPoints.drop(1).forEach { lineTo(it.x, it.y) }
                            }
                            when (strokeStyle) {
                                StrokeStyle.ERASER -> {
                                    val paint = android.graphics.Paint().apply {
                                        isAntiAlias = true
                                        style = android.graphics.Paint.Style.STROKE
                                        strokeWidth = strokeWidthPx * 4
                                        strokeCap = android.graphics.Paint.Cap.ROUND
                                        strokeJoin = android.graphics.Paint.Join.ROUND
                                        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                                    }
                                    c.drawPath(path.asAndroidPath(), paint)
                                }
                                StrokeStyle.HIGHLIGHT -> {
                                    val paint = android.graphics.Paint().apply {
                                        isAntiAlias = true
                                        style = android.graphics.Paint.Style.STROKE
                                        strokeWidth = strokeWidthPx * 3
                                        strokeCap = android.graphics.Paint.Cap.ROUND
                                        strokeJoin = android.graphics.Paint.Join.ROUND
                                        color = androidColor(toolStyle.color.copy(alpha = 0.4f))
                                    }
                                    c.drawPath(path.asAndroidPath(), paint)
                                }
                                StrokeStyle.REDACT -> {
                                    val paint = android.graphics.Paint().apply {
                                        isAntiAlias = true
                                        style = android.graphics.Paint.Style.STROKE
                                        strokeWidth = strokeWidthPx * 6
                                        strokeCap = android.graphics.Paint.Cap.SQUARE
                                        strokeJoin = android.graphics.Paint.Join.MITER
                                        color = android.graphics.Color.BLACK
                                    }
                                    c.drawPath(path.asAndroidPath(), paint)
                                }
                                StrokeStyle.MEASURE -> {
                                    val start = currentPoints.first()
                                    val end = currentPoints.last()
                                    val paint = android.graphics.Paint().apply {
                                        isAntiAlias = true
                                        style = android.graphics.Paint.Style.STROKE
                                        strokeWidth = 2.dp.toPx()
                                        strokeCap = android.graphics.Paint.Cap.ROUND
                                        color = androidColor(toolStyle.color)
                                    }
                                    c.drawLine(start.x, start.y, end.x, end.y, paint)
                                    val dotPaint = android.graphics.Paint().apply {
                                        isAntiAlias = true
                                        color = androidColor(toolStyle.color)
                                    }
                                    c.drawCircle(start.x, start.y, 6.dp.toPx(), dotPaint)
                                    c.drawCircle(end.x, end.y, 6.dp.toPx(), dotPaint)
                                    val distancePx = kotlin.math.hypot(end.x - start.x, end.y - start.y)
                                    val distanceDp = with(density) { distancePx.toDp() }
                                    val textPaint = android.graphics.Paint().apply {
                                        isAntiAlias = true
                                        color = androidColor(toolStyle.color)
                                        textSize = with(density) { 14.sp.toPx() }
                                    }
                                    c.drawText(
                                        "${distanceDp.value.toInt()} dp",
                                        (start.x + end.x) / 2f,
                                        (start.y + end.y) / 2f - 10.dp.toPx(),
                                        textPaint
                                    )
                                }
                                else -> {
                                    val paint = android.graphics.Paint().apply {
                                        isAntiAlias = true
                                        style = android.graphics.Paint.Style.STROKE
                                        strokeWidth = if (strokeStyle == StrokeStyle.UNDERLINE || strokeStyle == StrokeStyle.STRIKE) 2.dp.toPx() else strokeWidthPx
                                        strokeCap = android.graphics.Paint.Cap.ROUND
                                        strokeJoin = android.graphics.Paint.Join.ROUND
                                        color = androidColor(toolStyle.color)
                                    }
                                    c.drawPath(path.asAndroidPath(), paint)
                                }
                            }
                        }

                        c.restore()
                    }
                }
            }

            // Champ de texte inline (création sans popup)
            if (inlineTextPosition != null && interactionsEnabled) {
                val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
                LaunchedEffect(inlineTextPosition) {
                    focusRequester.requestFocus()
                }
                Row(
                    modifier = Modifier
                        .offset { intOffset(inlineTextPosition!!.x, inlineTextPosition!!.y) }
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = 0.95f))
                        .border(1.dp, Color(0xFF2563EB), RoundedCornerShape(4.dp))
                        .padding(4.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    androidx.compose.material3.OutlinedTextField(
                        value = inlineTextContent,
                        onValueChange = onInlineTextChange,
                        modifier = Modifier
                            .width(200.dp)
                            .focusRequester(focusRequester),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium,
                        colors = androidx.compose.material3.TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        placeholder = { Text("Texte...", fontSize = 12.sp) }
                    )
                    IconButton(
                        onClick = { onInlineTextSave(inlineTextContent) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Valider",
                            tint = Color(0xFF2E7D32),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onInlineTextCancel,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Annuler",
                            tint = Color(0xFFC62828),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Zones interactives pour les lassos (tap pour sélectionner)
            if (interactionsEnabled) {
                annotations.lassos.forEach { lasso ->
                    if (lasso.points.size >= 3 && !lasso.redacted) {
                        val xs = lasso.points.map { it.x }
                        val ys = lasso.points.map { it.y }
                        val left = xs.minOrNull() ?: 0f
                        val top = ys.minOrNull() ?: 0f
                        val right = xs.maxOrNull() ?: 0f
                        val bottom = ys.maxOrNull() ?: 0f
                        val isSel = lasso.id == selectedLassoId
                        Box(
                            modifier = Modifier
                                .offset { intOffset(left, top) }
                                .width(with(density) { (right - left).coerceAtLeast(1f).toDp() })
                                .height(with(density) { (bottom - top).coerceAtLeast(1f).toDp() })
                                .clickable { onLassoSelected(if (isSel) null else lasso.id) }
                        )
                        if (isSel) {
                            // Menu contextuel au-dessus de la sélection
                            Row(
                                modifier = Modifier
                                    .offset { intOffset(left, (top - 48.dp.toPx()).coerceAtLeast(0f)) }
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                FloatingToolButton(Icons.Outlined.HideSource, "Rédiger") {
                                    onLassoRedact(lasso.id)
                                    onLassoSelected(null)
                                }
                                FloatingToolButton(Icons.Outlined.DeleteOutline, "Supprimer") {
                                    onLassoDelete(lasso.id)
                                    onLassoSelected(null)
                                }
                            }
                        }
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
