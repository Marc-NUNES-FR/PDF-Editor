package org.marc.documents.editor.fillandsign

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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

data class PlacedElement(
    val id: String = UUID.randomUUID().toString(),
    val tool: FillSignTool,
    val position: Offset, // fraction de la page (0..1)
    val text: String = "",
    val color: Color = Color.Black,
    val backgroundColor: Color = Color.Transparent,
    val signature: SavedSignature? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FillAndSignScreen(
    uri: Uri,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedTool by remember { mutableStateOf(FillSignTool.TEXT) }
    var elements by remember { mutableStateOf<List<PlacedElement>>(emptyList()) }
    var showTextDialog by remember { mutableStateOf(false) }
    var pendingPosition by remember { mutableStateOf<Offset?>(null) }
    var dialogText by remember { mutableStateOf("") }

    // Signatures manuscrites
    var savedSignatures by remember { mutableStateOf(loadSavedSignatures(context)) }
    var signaturePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var showSaveSignatureDialog by remember { mutableStateOf(false) }
    var signatureName by remember { mutableStateOf("") }
    var signatureColor by remember { mutableStateOf(signatureColors[3]) } // noir par défaut

    val stamps = remember { defaultStandardStamps() }

    LaunchedEffect(uri) {
        withContext(Dispatchers.IO) {
            var pfd: ParcelFileDescriptor? = null
            try {
                pfd = context.contentResolver.openFileDescriptor(uri, "r")
                if (pfd == null) { error = "Impossible d'ouvrir le fichier"; return@withContext }
                val renderer = PdfRenderer(pfd)
                try {
                    if (renderer.pageCount == 0) { error = "PDF vide"; return@withContext }
                    val page = renderer.openPage(0)
                    try {
                        val maxDim = 2048
                        val scale = minOf(1f, maxDim.toFloat() / page.width, maxDim.toFloat() / page.height)
                        val bmp = Bitmap.createBitmap(
                            (page.width * scale).toInt().coerceAtLeast(1),
                            (page.height * scale).toInt().coerceAtLeast(1),
                            Bitmap.Config.ARGB_8888
                        )
                        val matrix = android.graphics.Matrix().apply { postScale(scale, scale) }
                        page.render(bmp, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmap = bmp
                    } finally { page.close() }
                } finally { renderer.close() }
            } catch (e: Exception) {
                error = e.message
            } finally {
                try { pfd?.close() } catch (_: IOException) {}
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Remplir et signer") },
            navigationIcon = {
                IconButton(onClick = onNavigateBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                }
            }
        )

        // Barre d'outils
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item {
                FillSignToolButton(FillSignTool.TEXT, Icons.Outlined.TextFields, selectedTool) {
                    selectedTool = it
                }
            }
            item {
                FillSignToolButton(FillSignTool.SIGNATURE, Icons.Outlined.Draw, selectedTool) {
                    selectedTool = it
                    signaturePoints = emptyList()
                }
            }
            item {
                FillSignToolButton(FillSignTool.DATE, Icons.Outlined.DateRange, selectedTool) {
                    selectedTool = it
                }
            }
            item {
                FillSignToolButton(FillSignTool.CHECK, Icons.Outlined.CheckBox, selectedTool) {
                    selectedTool = it
                }
            }
            item {
                FillSignToolButton(FillSignTool.CROSS, Icons.Outlined.Close, selectedTool) {
                    selectedTool = it
                }
            }
            item {
                FillSignToolButton(FillSignTool.STAMP, Icons.Outlined.Create, selectedTool) {
                    selectedTool = it
                }
            }
        }

        // Zone de dessin de signature
        if (selectedTool == FillSignTool.SIGNATURE) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                Text("Dessine ta signature ci-dessous", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .background(Color.White, RoundedCornerShape(8.dp))
                        .border(1.dp, Color.LightGray, RoundedCornerShape(8.dp))
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    signaturePoints = listOf(offset)
                                },
                                onDrag = { change, _ ->
                                    signaturePoints = signaturePoints + change.position
                                },
                                onDragEnd = {},
                                onDragCancel = {}
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (signaturePoints.size >= 2) {
                            val path = Path().apply {
                                moveTo(signaturePoints.first().x, signaturePoints.first().y)
                                signaturePoints.drop(1).forEach { lineTo(it.x, it.y) }
                            }
                            drawPath(
                                path = path,
                                color = signatureColor,
                                style = Stroke(width = 3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Palette de couleurs
                    signatureColors.forEach { color ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .background(color, RoundedCornerShape(50))
                                .then(
                                    if (signatureColor == color) Modifier.border(2.dp, Color.Black, RoundedCornerShape(50))
                                    else Modifier.border(1.dp, Color.LightGray, RoundedCornerShape(50))
                                )
                                .clickable { signatureColor = color }
                        )
                    }
                    androidx.compose.material3.TextButton(onClick = { signaturePoints = emptyList() }) {
                        Text("Effacer")
                    }
                    androidx.compose.material3.TextButton(
                        onClick = { if (signaturePoints.size >= 2) showSaveSignatureDialog = true },
                        enabled = signaturePoints.size >= 2
                    ) {
                        Text("Enregistrer")
                    }
                }

                // Signatures enregistrées
                if (savedSignatures.isNotEmpty()) {
                    Text("Signatures enregistrées — tape pour placer", fontSize = 12.sp, modifier = Modifier.padding(vertical = 4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(savedSignatures.size) { index ->
                            val sig = savedSignatures[index]
                            Surface(
                                modifier = Modifier
                                    .width(100.dp)
                                    .height(50.dp)
                                    .clickable {
                                        // Place la signature au centre de la page
                                        elements = elements + PlacedElement(
                                            tool = FillSignTool.SIGNATURE,
                                            position = Offset(0.5f, 0.5f),
                                            signature = sig
                                        )
                                    },
                                shape = RoundedCornerShape(6.dp),
                                color = Color.White,
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color.LightGray)
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
                                    if (sig.points.size >= 2) {
                                        val path = Path().apply {
                                            moveTo(sig.points.first().x * size.width, sig.points.first().y * size.height)
                                            sig.points.drop(1).forEach {
                                                lineTo(it.x * size.width, it.y * size.height)
                                            }
                                        }
                                        drawPath(path = path, color = sig.color, style = Stroke(width = 2.dp.toPx()))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sélecteur de timbres
        if (selectedTool == FillSignTool.STAMP) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(stamps.size) { index ->
                    val stamp = stamps[index]
                    Surface(
                        modifier = Modifier.clickable {
                            dialogText = stamp.text
                            showTextDialog = true
                            pendingPosition = null
                        },
                        shape = RoundedCornerShape(6.dp),
                        color = stamp.backgroundColor,
                        border = androidx.compose.foundation.BorderStroke(1.dp, stamp.contentColor)
                    ) {
                        Text(
                            text = stamp.text,
                            fontSize = 10.sp,
                            color = stamp.contentColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Page PDF
        BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            if (bitmap == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(if (error != null) "Erreur : $error" else "Chargement...")
                }
                return@BoxWithConstraints
            }
            val cw = maxWidth
            val ch = maxHeight
            val fitScale = minOf(cw.value / bitmap!!.width, ch.value / bitmap!!.height)
            val pageW = (bitmap!!.width * fitScale).dp
            val pageH = (bitmap!!.height * fitScale).dp

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(pageW)
                    .height(pageH)
                    .background(Color.White)
                    .pointerInput(selectedTool) {
                        detectTapGestures { offset ->
                            if (selectedTool == FillSignTool.SIGNATURE) return@detectTapGestures
                            val fx = offset.x / pageW.toPx()
                            val fy = offset.y / pageH.toPx()
                            when (selectedTool) {
                                FillSignTool.TEXT, FillSignTool.FORM_TEXT -> {
                                    pendingPosition = Offset(fx, fy)
                                    dialogText = ""
                                    showTextDialog = true
                                }
                                FillSignTool.DATE -> {
                                    pendingPosition = Offset(fx, fy)
                                    dialogText = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.FRANCE).format(java.util.Date())
                                    showTextDialog = true
                                }
                                FillSignTool.CHECK -> {
                                    elements = elements + PlacedElement(
                                        tool = selectedTool, position = Offset(fx, fy), text = "☑"
                                    )
                                }
                                FillSignTool.CROSS -> {
                                    elements = elements + PlacedElement(
                                        tool = selectedTool, position = Offset(fx, fy), text = "✗"
                                    )
                                }
                                FillSignTool.STAMP -> {
                                    val stamp = stamps.first()
                                    elements = elements + PlacedElement(
                                        tool = selectedTool,
                                        position = Offset(fx, fy),
                                        text = stamp.text,
                                        color = stamp.contentColor,
                                        backgroundColor = stamp.backgroundColor
                                    )
                                }
                                else -> {}
                            }
                        }
                    }
            ) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = "Page PDF",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.FillBounds
                )

                // Éléments placés
                elements.forEach { el ->
                    if (el.signature != null) {
                        // Signature manuscrite placée
                        val sig = el.signature
                        val sigWidthPx = with(density) { pageW.toPx() * 0.3f }
                        val sigHeightPx = with(density) { pageH.toPx() * 0.1f }
                        Box(
                            modifier = Modifier
                                .offset {
                                    intOffset(
                                        el.position.x * pageW.toPx() - sigWidthPx / 2,
                                        el.position.y * pageH.toPx() - sigHeightPx / 2
                                    )
                                }
                                .width(with(density) { sigWidthPx.toDp() })
                                .height(with(density) { sigHeightPx.toDp() })
                                .clickable { elements = elements.filterNot { it.id == el.id } }
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                if (sig.points.size >= 2) {
                                    val path = Path().apply {
                                        moveTo(sig.points.first().x * size.width, sig.points.first().y * size.height)
                                        sig.points.drop(1).forEach {
                                            lineTo(it.x * size.width, it.y * size.height)
                                        }
                                    }
                                    drawPath(path = path, color = sig.color, style = Stroke(width = 2.dp.toPx()))
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .offset { intOffset(el.position.x * pageW.toPx(), el.position.y * pageH.toPx()) }
                                .then(
                                    if (el.backgroundColor != Color.Transparent) Modifier.background(el.backgroundColor, RoundedCornerShape(4.dp))
                                    else Modifier
                                )
                                .border(1.dp, Color(0xFF2563EB).copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                                .clickable { elements = elements.filterNot { it.id == el.id } }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text(text = el.text, fontSize = 14.sp, color = el.color)
                        }
                    }
                }
            }
        }
    }

    // Dialogue de texte
    if (showTextDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text(if (selectedTool == FillSignTool.DATE) "Date" else "Texte") },
            text = {
                OutlinedTextField(
                    value = dialogText,
                    onValueChange = { dialogText = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    pendingPosition?.let { pos ->
                        val stamp = if (selectedTool == FillSignTool.STAMP) stamps.firstOrNull() else null
                        elements = elements + PlacedElement(
                            tool = selectedTool,
                            position = pos,
                            text = dialogText,
                            color = stamp?.contentColor ?: Color.Black,
                            backgroundColor = stamp?.backgroundColor ?: Color.Transparent
                        )
                    }
                    showTextDialog = false
                    pendingPosition = null
                }) { Text("OK") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = {
                    showTextDialog = false
                    pendingPosition = null
                }) { Text("Annuler") }
            }
        )
    }

    // Dialogue d'enregistrement de signature
    if (showSaveSignatureDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showSaveSignatureDialog = false },
            title = { Text("Enregistrer la signature") },
            text = {
                OutlinedTextField(
                    value = signatureName,
                    onValueChange = { signatureName = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Nom de la signature") }
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    if (signatureName.isNotBlank() && signaturePoints.size >= 2 && bitmap != null) {
                        // Normaliser les points par rapport à la zone de dessin
                        // On utilise les coords brutes divisées par une taille de référence
                        val normalized = signaturePoints.map { Offset(it.x / 300f, it.y / 120f) }
                        val newSig = SavedSignature(
                            name = signatureName.trim(),
                            color = signatureColor,
                            points = normalized
                        )
                        savedSignatures = savedSignatures + newSig
                        saveSavedSignatures(context, savedSignatures)
                        signaturePoints = emptyList()
                        signatureName = ""
                        showSaveSignatureDialog = false
                    }
                }) { Text("Enregistrer") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showSaveSignatureDialog = false }) {
                    Text("Annuler")
                }
            }
        )
    }
}

@Composable
private fun FillSignToolButton(
    tool: FillSignTool,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: FillSignTool,
    onSelect: (FillSignTool) -> Unit
) {
    IconButton(
        onClick = { onSelect(tool) },
        modifier = Modifier
            .size(40.dp)
            .background(
                if (selected == tool) MaterialTheme.colorScheme.secondaryContainer
                else Color.Transparent,
                RoundedCornerShape(8.dp)
            )
    ) {
        Icon(
            imageVector = icon,
            contentDescription = tool.label,
            tint = if (selected == tool) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp)
        )
    }
}

private fun intOffset(x: Float, y: Float): androidx.compose.ui.unit.IntOffset =
    androidx.compose.ui.unit.IntOffset(x.toInt(), y.toInt())
