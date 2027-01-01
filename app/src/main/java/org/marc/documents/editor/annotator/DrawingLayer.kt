package org.marc.documents.editor.annotator

import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.hypot

/**
 * Calque de dessin en DEUX Canvas pour une latence minimale :
 * - Canvas statique : strokes existants + lassos (redessiné uniquement quand
 *   les annotations changent, pas à chaque frame de dessin)
 * - Canvas dynamique : trait en cours UNIQUEMENT (redessiné à chaque frame,
 *   mais ne contient qu'un seul path → très léger)
 *
 * Optimisations :
 * - Path incrémental : lineTo() à chaque frame, pas de reconstruction O(n²)
 * - drawTrigger (Int) : trigger de redessin sans allocation de liste
 * - Filtre d'outil : NOTE/TEXT ne capturent pas les drags (laissent passer les taps)
 * - Multi-touch : un 2e doigt annule le tracé (laisse le zoom au parent)
 */
@Composable
fun DrawingLayer(
    annotations: PageAnnotations,
    currentTool: AnnotationTool,
    toolStyle: ToolStyle,
    selectedLassoId: String? = null,
    onStrokeComplete: (Path, List<Offset>) -> Unit = { _, _ -> },
    onLassoComplete: (List<Offset>) -> Unit = {},
    onTextSelected: (String?) -> Unit = {},
    onLassoSelected: (String?) -> Unit = {},
    // Manipulation du lasso sélectionné (drag / resize avec état local)
    draggingLassoId: String? = null,
    localLassoDragOffset: Offset = Offset.Zero,
    resizingLassoId: String? = null,
    localLassoResizeScale: Float = 1f,
    lassoResizeCenter: Offset = Offset.Zero,
    // Rects des zones de texte pour le snapping du surligneur
    textRects: List<androidx.compose.ui.geometry.Rect> = emptyList(),
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current

    // Path incrémental : mis à jour via lineTo(), jamais reconstruit
    val currentPath = remember { Path() }
    // Trigger de redessin : incrémente à chaque frame, évite d'allouer des listes
    var drawTrigger by remember { mutableIntStateOf(0) }
    // Points clés pour SELECT_RECT et MEASURE (pas de liste complète)
    var startPoint by remember { mutableStateOf(Offset.Zero) }
    var currentPoint by remember { mutableStateOf(Offset.Zero) }
    var pointCount by remember { mutableIntStateOf(0) }
    // Buffer des points pour la callback finale (alloué une seule fois en fin de tracé)
    val pointsBuffer = remember { mutableListOf<Offset>() }
    // Rects de texte touchés pendant le surlignage snappé (HIGHLIGHTER)
    var currentHighlightRects by remember { mutableStateOf<List<androidx.compose.ui.geometry.Rect>>(emptyList()) }

    val strokeStyle = currentTool.strokeStyle()
    val strokeWidthPx = with(density) { toolStyle.strokeWidthDp.dp.toPx() }

    // Paths mémosés pour les lassos existants — évite de les reconstruire à chaque redessin
    val lassoPaths = remember(annotations.lassos) {
        annotations.lassos.map { lasso ->
            lasso.id to Path().apply {
                if (lasso.points.size >= 3) {
                    moveTo(lasso.points.first().x, lasso.points.first().y)
                    lasso.points.drop(1).forEach { lineTo(it.x, it.y) }
                    close()
                }
            }
        }
    }

    // ===== Canvas statique : strokes existants + lassos =====
    Canvas(modifier = modifier.fillMaxSize()) {
        drawLassos(
            annotations.lassos, lassoPaths, selectedLassoId, density,
            draggingLassoId, localLassoDragOffset,
            resizingLassoId, localLassoResizeScale, lassoResizeCenter
        )
        drawStrokes(annotations.strokes, density)
    }

    // ===== Canvas dynamique : trait en cours UNIQUEMENT =====
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(currentTool) {
                val ss = currentTool.strokeStyle()
                // Outils d'interaction (tap pour texte/note) : ne pas capturer les drags,
                // laisser passer les événements à la zone de tap en dessous.
                if (ss == StrokeStyle.NOTE || ss == StrokeStyle.TEXT) return@pointerInput

                awaitEachGesture {
                    // Attendre le premier event avec un pointer pressé
                    var firstDown: androidx.compose.ui.input.pointer.PointerInputChange? = null
                    while (firstDown == null) {
                        val event = awaitPointerEvent()
                        firstDown = event.changes.firstOrNull { it.pressed }
                        if (firstDown == null) continue
                        // Multi-touch dès le départ → laisser le zoom au parent
                        if (event.changes.count { it.pressed } > 1) return@awaitEachGesture
                    }

                    val down = firstDown!!
                    val activeId = down.id
                    var totalDist = 0f
                    val isRect = currentTool == AnnotationTool.SELECT_RECT
                    val isHighlighter = currentTool == AnnotationTool.HIGHLIGHTER

                    // Démarrer le tracé
                    if (isHighlighter) {
                        currentHighlightRects = emptyList()
                    } else if (!isRect) {
                        currentPath.reset()
                        currentPath.moveTo(down.position.x, down.position.y)
                        pointsBuffer.clear()
                        pointsBuffer.add(down.position)
                    }
                    startPoint = down.position
                    currentPoint = down.position
                    pointCount = 1
                    drawTrigger++
                    onTextSelected(null)
                    onLassoSelected(null)
                    down.consume()

                    var cancelled = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressedChanges = event.changes.filter { it.pressed }

                        // Un 2e doigt arrive en cours de tracé → annuler (zoom)
                        if (pressedChanges.size > 1) {
                            cancelled = true
                            break
                        }

                        val change = event.changes.firstOrNull { it.id == activeId }
                        if (change == null) break

                        if (change.pressed) {
                            val dragAmount = change.position - change.previousPosition
                            if (isHighlighter) {
                                // Snapping : fingerRect autour du doigt, test overlaps
                                val fingerRadius = 20f
                                val fingerRect = androidx.compose.ui.geometry.Rect(
                                    left = change.position.x - fingerRadius,
                                    top = change.position.y - fingerRadius,
                                    right = change.position.x + fingerRadius,
                                    bottom = change.position.y + fingerRadius
                                )
                                val touched = textRects.filter { fingerRect.overlaps(it) }
                                if (touched.isNotEmpty()) {
                                    val merged = (currentHighlightRects + touched)
                                        .distinctBy { "${it.left},${it.top},${it.right},${it.bottom}" }
                                    if (merged != currentHighlightRects) {
                                        currentHighlightRects = merged
                                        drawTrigger++
                                    }
                                }
                            } else if (!isRect) {
                                currentPath.lineTo(change.position.x, change.position.y)
                                pointsBuffer.add(change.position)
                            }
                            currentPoint = change.position
                            pointCount++
                            totalDist += hypot(dragAmount.x, dragAmount.y)
                            drawTrigger++
                            change.consume()
                        } else {
                            // Pointer relâché → finir le tracé
                            break
                        }
                    }

                    if (!cancelled && ((isHighlighter && currentHighlightRects.isNotEmpty()) || (pointCount >= 2 && totalDist >= 10f))) {
                        when (currentTool) {
                            AnnotationTool.SELECT_RECT -> {
                                val end = currentPoint
                                val rect = listOf(
                                    startPoint,
                                    Offset(end.x, startPoint.y),
                                    end,
                                    Offset(startPoint.x, end.y)
                                )
                                onLassoComplete(rect)
                            }
                            AnnotationTool.LASSO -> {
                                if (pointCount >= 3) onLassoComplete(pointsBuffer.toList())
                            }
                            AnnotationTool.HIGHLIGHTER -> {
                                // Construire un Path union des Rects touchés
                                if (currentHighlightRects.isNotEmpty()) {
                                    val hlPath = Path().apply {
                                        currentHighlightRects.forEach { r ->
                                            addRect(r)
                                        }
                                    }
                                    onStrokeComplete(hlPath, currentHighlightRects.map { Offset(it.center.x, it.center.y) })
                                }
                            }
                            else -> {
                                onStrokeComplete(currentPath, pointsBuffer.toList())
                            }
                        }
                    } else if (!cancelled && totalDist < 10f) {
                        onTextSelected(null)
                        onLassoSelected(null)
                    }

                    // Reset
                    currentPath.reset()
                    pointCount = 0
                    pointsBuffer.clear()
                    currentHighlightRects = emptyList()
                    drawTrigger++
                }
            }
    ) {
        // Lire drawTrigger pour que Compose track ce state et redessine à chaque frame
        val trigger = drawTrigger

        // Surlignage snappé : Rects de texte touchés, dessinés avec Multiply
        // pour foncer le texte en dessous au lieu de le masquer
        if (currentHighlightRects.isNotEmpty()) {
            currentHighlightRects.forEach { rect ->
                drawRect(
                    color = toolStyle.color.copy(alpha = 0.4f),
                    topLeft = Offset(rect.left, rect.top),
                    size = androidx.compose.ui.geometry.Size(rect.width, rect.height),
                    blendMode = androidx.compose.ui.graphics.BlendMode.Multiply
                )
            }
        }

        // Lasso / sélection en cours
        if (strokeStyle == StrokeStyle.LASSO && pointCount >= 2) {
            if (currentTool == AnnotationTool.SELECT_RECT) {
                val start = startPoint
                val end = currentPoint
                val left = minOf(start.x, end.x)
                val top = minOf(start.y, end.y)
                val rectWidth = kotlin.math.abs(end.x - start.x)
                val rectHeight = kotlin.math.abs(end.y - start.y)
                // Fond semi-transparent
                drawRect(
                    color = Color(0xFF2563EB).copy(alpha = 0.1f),
                    topLeft = Offset(left, top),
                    size = androidx.compose.ui.geometry.Size(rectWidth, rectHeight)
                )
                // Contour en pointillés "marching ants"
                drawRect(
                    color = Color(0xFF2563EB),
                    topLeft = Offset(left, top),
                    size = androidx.compose.ui.geometry.Size(rectWidth, rectHeight),
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                            floatArrayOf(15f, 15f), 0f
                        )
                    )
                )
            } else {
                // Fond semi-transparent pour le lasso libre
                drawPath(
                    path = currentPath,
                    color = Color(0xFF2563EB).copy(alpha = 0.1f)
                )
                drawPath(
                    path = currentPath,
                    color = Color(0xFF2563EB),
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                            floatArrayOf(15f, 15f), 0f
                        )
                    )
                )
            }
            return@Canvas
        }

        // Trait en cours UNIQUEMENT — pas de strokes existants ici
        if (pointCount >= 2) {
            drawInProgressStroke(currentPath, startPoint, currentPoint, strokeStyle, toolStyle, strokeWidthPx, density)
        }
    }
}

/** Dessine les lassos existants (canvas statique) avec Paths pré-construits.
 *  Applique le drag offset / resize scale aux lassos en cours de manipulation. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLassos(
    lassos: List<LassoAnnotation>,
    lassoPaths: List<Pair<String, Path>>,
    selectedLassoId: String?,
    density: androidx.compose.ui.unit.Density,
    draggingLassoId: String? = null,
    dragOffset: Offset = Offset.Zero,
    resizingLassoId: String? = null,
    resizeScale: Float = 1f,
    resizeCenter: Offset = Offset.Zero
) {
    with(density) {
        lassos.forEach { lasso ->
            if (lasso.points.size >= 3) {
                val isBeingDragged = lasso.id == draggingLassoId
                val isBeingResized = lasso.id == resizingLassoId

                // Reconstruire le path avec transformation si en cours de manipulation
                val path = if (isBeingDragged || isBeingResized) {
                    Path().apply {
                        lasso.points.forEachIndexed { i, p ->
                            val transformed = when {
                                isBeingDragged -> Offset(p.x + dragOffset.x, p.y + dragOffset.y)
                                isBeingResized -> Offset(
                                    resizeCenter.x + (p.x - resizeCenter.x) * resizeScale,
                                    resizeCenter.y + (p.y - resizeCenter.y) * resizeScale
                                )
                                else -> p
                            }
                            if (i == 0) moveTo(transformed.x, transformed.y)
                            else lineTo(transformed.x, transformed.y)
                        }
                        close()
                    }
                } else {
                    lassoPaths.find { it.first == lasso.id }?.second
                }
                if (path == null) return@forEach

                if (lasso.redacted) {
                    drawPath(path = path, color = Color.Black)
                } else {
                    val isSel = lasso.id == selectedLassoId
                    // Fond semi-transparent bleu (toujours visible)
                    drawPath(path = path, color = Color(0xFF2563EB).copy(alpha = if (isSel) 0.12f else 0.1f))
                    // Contour pointillé "marching ants" : MASQUÉ quand sélectionné
                    // (la Bounding Box solide dans AnnotatablePdfPage le remplace)
                    if (!isSel) {
                        drawPath(
                            path = path,
                            color = Color(0xFF2563EB),
                            style = Stroke(
                                width = 1.5.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                                    floatArrayOf(15f, 15f), 0f
                                )
                            )
                        )
                    }
                }
            }
        }
    }
}

/** Dessine les strokes existants (canvas statique) avec vraie gomme. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawStrokes(
    strokes: List<StrokeAnnotation>,
    density: androidx.compose.ui.unit.Density
) {
    drawIntoCanvas { composeCanvas ->
        val c = composeCanvas.nativeCanvas
        c.saveLayer(null, null, android.graphics.Canvas.ALL_SAVE_FLAG)

        fun androidColor(color: Color): Int = android.graphics.Color.argb(
            (color.alpha * 255).toInt(),
            (color.red * 255).toInt(),
            (color.green * 255).toInt(),
            (color.blue * 255).toInt()
        )

        strokes.filter { !it.isEraser }.forEach { stroke ->
            val paint = android.graphics.Paint().apply {
                isAntiAlias = true
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = stroke.strokeWidth
                strokeCap = android.graphics.Paint.Cap.ROUND
                strokeJoin = android.graphics.Paint.Join.ROUND
                color = androidColor(if (stroke.isHighlighter) stroke.color.copy(alpha = 0.4f) else stroke.color)
                // Highlighter : mode Multiply pour foncer le texte en dessous
                if (stroke.isHighlighter) {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
                }
            }
            c.drawPath(stroke.path.asAndroidPath(), paint)
        }
        strokes.filter { it.isEraser }.forEach { stroke ->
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
        c.restore()
    }
}

/** Dessine le trait en cours avec le style de l'outil actif. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawInProgressStroke(
    path: Path,
    startPoint: Offset,
    currentPoint: Offset,
    strokeStyle: StrokeStyle,
    toolStyle: ToolStyle,
    strokeWidthPx: Float,
    density: androidx.compose.ui.unit.Density
) {
    drawIntoCanvas { composeCanvas ->
        val c = composeCanvas.nativeCanvas
        c.saveLayer(null, null, android.graphics.Canvas.ALL_SAVE_FLAG)

        fun androidColor(color: Color): Int = android.graphics.Color.argb(
            (color.alpha * 255).toInt(),
            (color.red * 255).toInt(),
            (color.green * 255).toInt(),
            (color.blue * 255).toInt()
        )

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
                val paint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    style = android.graphics.Paint.Style.STROKE
                    strokeWidth = 2.dp.toPx()
                    strokeCap = android.graphics.Paint.Cap.ROUND
                    color = androidColor(toolStyle.color)
                }
                c.drawLine(startPoint.x, startPoint.y, currentPoint.x, currentPoint.y, paint)
                val dotPaint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    color = androidColor(toolStyle.color)
                }
                c.drawCircle(startPoint.x, startPoint.y, 6.dp.toPx(), dotPaint)
                c.drawCircle(currentPoint.x, currentPoint.y, 6.dp.toPx(), dotPaint)
                val distancePx = hypot(currentPoint.x - startPoint.x, currentPoint.y - startPoint.y)
                val distanceDp = with(density) { distancePx.toDp() }
                val textPaint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    color = androidColor(toolStyle.color)
                    textSize = with(density) { 14.sp.toPx() }
                }
                c.drawText(
                    "${distanceDp.value.toInt()} dp",
                    (startPoint.x + currentPoint.x) / 2f,
                    (startPoint.y + currentPoint.y) / 2f - 10.dp.toPx(),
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
        c.restore()
    }
}
