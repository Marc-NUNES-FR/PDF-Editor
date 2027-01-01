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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
    onStrokeComplete: (Path, List<Offset>) -> Unit,
    onTextRequest: (Offset) -> Unit,
    onNoteRequest: (Offset) -> Unit = {},
    onTextSelected: (String?) -> Unit = {},
    onTextMoved: (String, Offset) -> Unit = { _, _ -> },
    onEditContent: (String) -> Unit = {},
    onOpenStylePanel: (String) -> Unit = {},
    onDuplicateText: (String) -> Unit = {},
    onDeleteText: (String) -> Unit = {},
    onTextResize: (String, Float) -> Unit = { _, _ -> },
    onTextRotateTo: (String, Float) -> Unit = { _, _ -> },
    onLassoComplete: (List<Offset>) -> Unit = {},
    selectedLassoId: String? = null,
    onLassoSelected: (String?) -> Unit = {},
    onLassoRedact: (String) -> Unit = {},
    onLassoDelete: (String) -> Unit = {},
    onLassoMoved: (String, List<Offset>) -> Unit = { _, _ -> },
    onLassoResized: (String, List<Offset>) -> Unit = { _, _ -> },
    inlineTextPosition: Offset? = null,
    inlineTextContent: String = "",
    onInlineTextChange: (String) -> Unit = {},
    onInlineTextSave: (String) -> Unit = {},
    onInlineTextCancel: () -> Unit = {},
    editingTextId: String? = null,
    interactionsEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    // Zoom / pan
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    // Dimensions de la page à l'écran (en px) pour limiter le pan
    var pageWidthPx by remember { mutableFloatStateOf(0f) }
    var pageHeightPx by remember { mutableFloatStateOf(0f) }
    // Bucket de qualité : 1 = normal, 2 = zoomé, 4 = zoomé fort (cap pour éviter OOM)
    var qualityBucket by remember { mutableIntStateOf(1) }
    // État local pour le drag de texte : évite de passer par le ViewModel à chaque frame
    var draggingTextId by remember { mutableStateOf<String?>(null) }
    var localDragOffset by remember { mutableStateOf(Offset.Zero) }
    // État local pour le redimensionnement de texte : scale visuel via graphicsLayer
    var resizingTextId by remember { mutableStateOf<String?>(null) }
    var localResizeScale by remember { mutableFloatStateOf(1f) }
    // État local pour le drag/redimensionnement de lasso
    var draggingLassoId by remember { mutableStateOf<String?>(null) }
    var localLassoDragOffset by remember { mutableStateOf(Offset.Zero) }
    var resizingLassoId by remember { mutableStateOf<String?>(null) }
    var localLassoResizeScale by remember { mutableFloatStateOf(1f) }
    val transformableState = rememberTransformableState { zoom, pan, _ ->
        scale = (zoom * scale).coerceIn(0.5f, 5f)
        // Limiter le pan pour que la page reste toujours visible à l'écran
        val maxOffsetX = pageWidthPx * scale / 2f
        val maxOffsetY = pageHeightPx * scale / 2f
        offsetX = (offsetX + pan.x).coerceIn(-maxOffsetX, maxOffsetX)
        offsetY = (offsetY + pan.y).coerceIn(-maxOffsetY, maxOffsetY)
    }

    // Mettre à jour le bucket de qualité selon le niveau de zoom.
    // Debounce de 300ms : le LaunchedEffect est annulé à chaque changement de
    // scale, donc le delay ne completions que quand le zoom est stable.
    // Pendant le pinch, le bitmap existant est étiré par graphicsLayer (fluide),
    // puis re-rendu en HD une fois le geste terminé.
    LaunchedEffect(scale) {
        delay(300)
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
                val focusManager = LocalFocusManager.current
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(strokeStyle, inlineTextPosition) {
                            detectTapGestures { tapOffset ->
                                if (inlineTextPosition != null) {
                                    // Champ inline déjà ouvert : le tap ailleurs
                                    // doit uniquement retirer le focus (click-away),
                                    // pas créer une nouvelle zone de texte.
                                    focusManager.clearFocus()
                                } else if (strokeStyle == StrokeStyle.TEXT) {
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
                // Masquer le texte en cours d'édition inline (affiché par le BasicTextField)
                if (textAnn.id == editingTextId) return@forEach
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
                        .offset {
                            val dragOffset = if (draggingTextId == textAnn.id) localDragOffset else Offset.Zero
                            intOffset(textAnn.position.x + dragOffset.x, textAnn.position.y + dragOffset.y)
                        }
                        .graphicsLayer {
                            rotationZ = textAnn.rotationDegrees
                            alpha = textAnn.opacity
                            if (resizingTextId == textAnn.id) {
                                scaleX = localResizeScale
                                scaleY = localResizeScale
                            }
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
                                    detectDragGestures(
                                        onDragStart = {
                                            startPos = textAnn.position
                                            draggingTextId = textAnn.id
                                            localDragOffset = Offset.Zero
                                        },
                                        onDrag = { _, dragAmount ->
                                            localDragOffset += dragAmount
                                        },
                                        onDragEnd = {
                                            onTextMoved(textAnn.id, startPos + localDragOffset)
                                            draggingTextId = null
                                            localDragOffset = Offset.Zero
                                        },
                                        onDragCancel = {
                                            draggingTextId = null
                                            localDragOffset = Offset.Zero
                                        }
                                    )
                                }
                            else Modifier.clickable { onTextSelected(textAnn.id) }
                        )
                )

                if (isSelected && interactionsEnabled) {
                    // Mesurer le texte pour connaître ses dimensions (mémisé pour éviter
                    // les recalculs à chaque frame pendant le drag/redimensionnement)
                    val textLayout = remember(
                        textAnn.text, textAnn.textSizeSp, textAnn.fontFamily,
                        textAnn.bold, textAnn.italic
                    ) {
                        textMeasurer.measure(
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
                    }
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
                                            resizingTextId = textAnn.id
                                            localResizeScale = 1f
                                        },
                                        onDrag = { change, _ ->
                                            val currentDist = kotlin.math.hypot(
                                                change.position.x - center.x,
                                                change.position.y - center.y
                                            )
                                            val ratio = (currentDist / startDist).coerceIn(0.3f, 3f)
                                            localResizeScale = ratio
                                        },
                                        onDragEnd = {
                                            val finalSize = (startSize * localResizeScale).coerceIn(8f, 72f)
                                            onTextResize(textAnn.id, finalSize)
                                            resizingTextId = null
                                            localResizeScale = 1f
                                        },
                                        onDragCancel = {
                                            resizingTextId = null
                                            localResizeScale = 1f
                                        }
                                    )
                                }
                        )
                    }
                }
            }

            // Notes : tap pour lire le contenu dans un popup ancré
            val selectedNote = remember { mutableStateOf<NoteAnnotation?>(null) }
            annotations.notes.forEach { note ->
                Box(
                    modifier = Modifier
                        .offset { intOffset(note.position.x, note.position.y) }
                        .size(28.dp)
                        .background(note.color, RoundedCornerShape(50))
                        .border(1.dp, Color.Black.copy(alpha = 0.3f), RoundedCornerShape(50))
                        .clickable {
                            selectedNote.value = if (selectedNote.value?.id == note.id) null else note
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "💬", fontSize = 14.sp)
                }
                // Popup de lecture ancré à la note sélectionnée (dans le Box transformé)
                if (selectedNote.value?.id == note.id) {
                    Surface(
                        modifier = Modifier
                            .offset { intOffset(note.position.x + 32.dp.toPx(), note.position.y) }
                            .widthIn(max = 240.dp),
                        shape = RoundedCornerShape(8.dp),
                        shadowElevation = 4.dp,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        Text(
                            text = note.note,
                            modifier = Modifier.padding(8.dp),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            // Rects des zones de texte pour le snapping du surligneur
            // (mesure de chaque TextAnnotation avec TextMeasurer)
            val textRects = remember(annotations.texts) {
                annotations.texts.map { ann ->
                    val layout = textMeasurer.measure(
                        text = ann.text,
                        style = androidx.compose.ui.text.TextStyle(
                            fontSize = ann.textSizeSp.sp,
                            fontFamily = when (ann.fontFamily) {
                                "Serif" -> androidx.compose.ui.text.font.FontFamily.Serif
                                "Monospace" -> androidx.compose.ui.text.font.FontFamily.Monospace
                                else -> androidx.compose.ui.text.font.FontFamily.Default
                            },
                            fontWeight = if (ann.bold) androidx.compose.ui.text.font.FontWeight.Bold
                            else androidx.compose.ui.text.font.FontWeight.Normal,
                            fontStyle = if (ann.italic) androidx.compose.ui.text.font.FontStyle.Italic
                            else androidx.compose.ui.text.font.FontStyle.Normal
                        )
                    )
                    androidx.compose.ui.geometry.Rect(
                        left = ann.position.x,
                        top = ann.position.y,
                        right = ann.position.x + layout.size.width,
                        bottom = ann.position.y + layout.size.height
                    )
                }
            }

            // Calque de dessin isolé (DrawingLayer) — état local pour la fluidité
            if (isDrawingTool || annotations.strokes.isNotEmpty() || annotations.lassos.isNotEmpty()) {
                // Centre de redimensionnement du lasso en cours (centre de son bbox)
                val resizingLassoCenter = annotations.lassos
                    .firstOrNull { it.id == resizingLassoId }
                    ?.let { l ->
                        val xs = l.points.map { it.x }
                        val ys = l.points.map { it.y }
                        Offset(
                            ((xs.minOrNull() ?: 0f) + (xs.maxOrNull() ?: 0f)) / 2f,
                            ((ys.minOrNull() ?: 0f) + (ys.maxOrNull() ?: 0f)) / 2f
                        )
                    } ?: Offset.Zero
                DrawingLayer(
                    annotations = annotations,
                    currentTool = currentTool,
                    toolStyle = toolStyle,
                    selectedLassoId = selectedLassoId,
                    onStrokeComplete = onStrokeComplete,
                    onLassoComplete = onLassoComplete,
                    onTextSelected = onTextSelected,
                    onLassoSelected = onLassoSelected,
                    draggingLassoId = draggingLassoId,
                    localLassoDragOffset = localLassoDragOffset,
                    resizingLassoId = resizingLassoId,
                    localLassoResizeScale = localLassoResizeScale,
                    lassoResizeCenter = resizingLassoCenter,
                    textRects = textRects
                )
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
                            .focusRequester(focusRequester)
                            .onFocusChanged { focusState ->
                                if (!focusState.isFocused) {
                                    // Click-away : valider ou purger selon le contenu
                                    if (inlineTextContent.isBlank()) {
                                        onInlineTextCancel()
                                    } else {
                                        onInlineTextSave(inlineTextContent)
                                    }
                                }
                            },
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

            // Zones interactives pour les lassos : sélection, Bounding Box avec poignées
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
                        // Appliquer le drag offset local à l'affichage de la bbox
                        val dragDx = if (draggingLassoId == lasso.id) localLassoDragOffset.x else 0f
                        val dragDy = if (draggingLassoId == lasso.id) localLassoDragOffset.y else 0f
                        val dispLeft = left + dragDx
                        val dispTop = top + dragDy
                        val dispRight = right + dragDx
                        val dispBottom = bottom + dragDy
                        val bboxWidth = (dispRight - dispLeft).coerceAtLeast(1f)
                        val bboxHeight = (dispBottom - dispTop).coerceAtLeast(1f)
                        val bboxCenter = Offset((dispLeft + dispRight) / 2f, (dispTop + dispBottom) / 2f)

                        if (isSel) {
                            // ===== Bounding Box : cadre bleu continu + 4 poignées =====
                            // Cadre bleu continu (pas de pointillés pour la bbox active)
                            Box(
                                modifier = Modifier
                                    .offset { intOffset(dispLeft, dispTop) }
                                    .width(with(density) { bboxWidth.toDp() })
                                    .height(with(density) { bboxHeight.toDp() })
                                    .border(1.5.dp, Color(0xFF2563EB))
                            )
                            // Zone de déplacement : drag à l'intérieur du cadre
                            Box(
                                modifier = Modifier
                                    .offset { intOffset(dispLeft, dispTop) }
                                    .width(with(density) { bboxWidth.toDp() })
                                    .height(with(density) { bboxHeight.toDp() })
                                    .pointerInput(lasso.id) {
                                        var startOffset = Offset.Zero
                                        detectDragGestures(
                                            onDragStart = {
                                                draggingLassoId = lasso.id
                                                localLassoDragOffset = Offset.Zero
                                            },
                                            onDrag = { _, dragAmount ->
                                                localLassoDragOffset += dragAmount
                                            },
                                            onDragEnd = {
                                                val newPoints = lasso.points.map {
                                                    Offset(it.x + localLassoDragOffset.x, it.y + localLassoDragOffset.y)
                                                }
                                                onLassoMoved(lasso.id, newPoints)
                                                draggingLassoId = null
                                                localLassoDragOffset = Offset.Zero
                                            },
                                            onDragCancel = {
                                                draggingLassoId = null
                                                localLassoDragOffset = Offset.Zero
                                            }
                                        )
                                    }
                            )
                            // 4 poignées de redimensionnement aux coins
                            val handleRadius = with(density) { 10.dp.toPx() }
                            val corners = listOf(
                                Offset(dispLeft, dispTop),     // haut-gauche
                                Offset(dispRight, dispTop),    // haut-droit
                                Offset(dispRight, dispBottom), // bas-droit
                                Offset(dispLeft, dispBottom)   // bas-gauche
                            )
                            corners.forEach { corner ->
                                // Cercle blanc avec bordure bleue
                                Box(
                                    modifier = Modifier
                                        .offset { intOffset(corner.x - handleRadius, corner.y - handleRadius) }
                                        .size(with(density) { (handleRadius * 2).toDp() })
                                        .background(Color.White, RoundedCornerShape(50))
                                        .border(1.5.dp, Color(0xFF2563EB), RoundedCornerShape(50))
                                        .pointerInput(lasso.id, corner) {
                                            val startDist = kotlin.math.hypot(
                                                corner.x - bboxCenter.x,
                                                corner.y - bboxCenter.y
                                            ).coerceAtLeast(1f)
                                            detectDragGestures(
                                                onDragStart = {
                                                    resizingLassoId = lasso.id
                                                    localLassoResizeScale = 1f
                                                },
                                                onDrag = { change, _ ->
                                                    val currentDist = kotlin.math.hypot(
                                                        change.position.x - bboxCenter.x,
                                                        change.position.y - bboxCenter.y
                                                    )
                                                    localLassoResizeScale =
                                                        (currentDist / startDist).coerceIn(0.2f, 5f)
                                                },
                                                onDragEnd = {
                                                    val s = localLassoResizeScale
                                                    val newPoints = lasso.points.map {
                                                        Offset(
                                                            bboxCenter.x + (it.x - bboxCenter.x) * s,
                                                            bboxCenter.y + (it.y - bboxCenter.y) * s
                                                        )
                                                    }
                                                    onLassoResized(lasso.id, newPoints)
                                                    resizingLassoId = null
                                                    localLassoResizeScale = 1f
                                                },
                                                onDragCancel = {
                                                    resizingLassoId = null
                                                    localLassoResizeScale = 1f
                                                }
                                            )
                                        }
                                )
                            }
                            // Menu contextuel au-dessus de la sélection
                            Row(
                                modifier = Modifier
                                    .offset { intOffset(dispLeft, (dispTop - 48.dp.toPx()).coerceAtLeast(0f)) }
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
                        } else {
                            // Zone de tap pour sélectionner (quand non sélectionné)
                            Box(
                                modifier = Modifier
                                    .offset { intOffset(left, top) }
                                    .width(with(density) { (right - left).coerceAtLeast(1f).toDp() })
                                    .height(with(density) { (bottom - top).coerceAtLeast(1f).toDp() })
                                    .clickable { onLassoSelected(lasso.id) }
                            )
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
