package org.marc.documents.editor.conversion

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.CallMerge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import java.io.File
import java.io.FileOutputStream

enum class ConversionMode { PDF_TO_JPG, COMPRESS, MERGE }

data class ConversionTask(
    val mode: ConversionMode,
    val title: String,
    val description: String
)

val conversionTasks = listOf(
    ConversionTask(ConversionMode.PDF_TO_JPG, "PDF vers JPG", "Enregistre chaque page en image JPEG dans Downloads"),
    ConversionTask(ConversionMode.COMPRESS, "Compresser PDF", "Réduit la taille en ré-encodant les pages en JPEG"),
    ConversionTask(ConversionMode.MERGE, "Fusionner PDF", "Combine plusieurs PDF en un seul document")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversionScreen(
    initialMode: ConversionMode? = null,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedMode by remember { mutableStateOf(initialMode) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var status by remember { mutableStateOf<String?>(null) }

    val openPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && selectedMode != null) {
            scope.launch(Dispatchers.IO) {
                progress = 0f
                status = "Traitement..."
                try {
                    when (selectedMode) {
                        ConversionMode.PDF_TO_JPG -> convertToJpg(context, uri) { p -> progress = p }
                        ConversionMode.COMPRESS -> compressPdf(context, uri) { p -> progress = p }
                        ConversionMode.MERGE -> { /* géré séparément */ }
                        null -> {}
                    }
                    status = "Terminé ✓"
                } catch (e: Exception) {
                    status = "Erreur : ${e.message}"
                }
                progress = null
            }
        }
    }

    val openPdfs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch(Dispatchers.IO) {
                progress = 0f
                status = "Fusion..."
                try {
                    mergePdfs(context, uris.toList()) { p -> progress = p }
                    status = "Terminé ✓"
                } catch (e: Exception) {
                    status = "Erreur : ${e.message}"
                }
                progress = null
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Convertir") },
            navigationIcon = {
                IconButton(onClick = onNavigateBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(conversionTasks) { task ->
                val active = selectedMode == task.mode
                androidx.compose.material3.Card(
                    modifier = Modifier.fillMaxWidth().then(
                        if (active) Modifier else Modifier
                    ),
                    onClick = {
                        selectedMode = task.mode
                        when (task.mode) {
                            ConversionMode.MERGE -> openPdfs.launch(arrayOf("application/pdf"))
                            else -> openPdf.launch(arrayOf("application/pdf"))
                        }
                    }
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(task.title, style = MaterialTheme.typography.titleMedium)
                        Text(task.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        progress?.let { p ->
            LinearProgressIndicator(progress = p, modifier = Modifier.fillMaxWidth().padding(16.dp))
        }
        status?.let { s ->
            Text(s, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun saveToDownloads(context: Context, mimeType: String, displayName: String, data: ByteArray): Uri? {
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
    }
    val resolver = context.contentResolver
    val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
    } else {
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        android.net.Uri.fromFile(File(dir, displayName))
    } ?: return null
    resolver.openOutputStream(uri)?.use { it.write(data) }
    return uri
}

private fun convertToJpg(context: Context, uri: Uri, onProgress: (Float) -> Unit) {
    val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: error("Impossible d'ouvrir le PDF")
    pfd.use { fd ->
        val renderer = PdfRenderer(fd)
        renderer.use { r ->
            val baseName = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "document"
            for (i in 0 until r.pageCount) {
                val page = r.openPage(i)
                page.use { p ->
                    // Rendre à ~200 DPI pour des images de qualité
                    val scale = 200f / 72f
                    val bmp = Bitmap.createBitmap(
                        (p.width * scale).toInt().coerceAtLeast(1),
                        (p.height * scale).toInt().coerceAtLeast(1),
                        Bitmap.Config.ARGB_8888
                    )
                    val matrix = android.graphics.Matrix().apply { postScale(scale, scale) }
                    p.render(bmp, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    val stream = java.io.ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, 90, stream)
                    saveToDownloads(context, "image/jpeg", "${baseName}_page_${i + 1}.jpg", stream.toByteArray())
                    onProgress((i + 1).toFloat() / r.pageCount)
                }
            }
        }
    }
}

private fun compressPdf(context: Context, uri: Uri, onProgress: (Float) -> Unit) {
    val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: error("Impossible d'ouvrir le PDF")
    val outDoc = PdfDocument()
    pfd.use { fd ->
        val renderer = PdfRenderer(fd)
        renderer.use { r ->
            for (i in 0 until r.pageCount) {
                val page = r.openPage(i)
                page.use { p ->
                    val scale = minOf(1f, 1240f / p.width, 1754f / p.height)
                    val bmp = Bitmap.createBitmap(
                        (p.width * scale).toInt().coerceAtLeast(1),
                        (p.height * scale).toInt().coerceAtLeast(1),
                        Bitmap.Config.ARGB_8888
                    )
                    val matrix = android.graphics.Matrix().apply { postScale(scale, scale) }
                    p.render(bmp, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    val stream = java.io.ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, 60, stream)
                    val bmp2 = android.graphics.BitmapFactory.decodeByteArray(stream.toByteArray(), 0, stream.size())
                    val info = PdfDocument.PageInfo.Builder(bmp2.width, bmp2.height, i + 1).create()
                    val outPage = outDoc.startPage(info)
                    outPage.canvas.drawBitmap(bmp2, 0f, 0f, null)
                    outDoc.finishPage(outPage)
                    onProgress((i + 1).toFloat() / r.pageCount)
                }
            }
        }
    }
    val baos = java.io.ByteArrayOutputStream()
    outDoc.writeTo(baos)
    outDoc.close()
    val baseName = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "document"
    saveToDownloads(context, "application/pdf", "${baseName}_compressé.pdf", baos.toByteArray())
}

private fun mergePdfs(context: Context, uris: List<Uri>, onProgress: (Float) -> Unit) {
    val outDoc = PdfDocument()
    var pageNum = 1
    uris.forEachIndexed { uriIndex, uri ->
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return@forEachIndexed
        pfd.use { fd ->
            val renderer = PdfRenderer(fd)
            renderer.use { r ->
                for (i in 0 until r.pageCount) {
                    val page = r.openPage(i)
                    page.use { p ->
                        // Rendre à ~200 DPI pour une qualité correct au zoom
                        // (la taille native de PdfRenderer est ~72 DPI → trop basse)
                        val targetDpi = 200f
                        val scale = targetDpi / 72f
                        val bmp = Bitmap.createBitmap(
                            (p.width * scale).toInt().coerceAtLeast(1),
                            (p.height * scale).toInt().coerceAtLeast(1),
                            Bitmap.Config.ARGB_8888
                        )
                        val matrix = android.graphics.Matrix().apply { postScale(scale, scale) }
                        p.render(bmp, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val info = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, pageNum++).create()
                        val outPage = outDoc.startPage(info)
                        outPage.canvas.drawBitmap(bmp, 0f, 0f, null)
                        outDoc.finishPage(outPage)
                        onProgress((uriIndex + (i + 1).toFloat() / r.pageCount) / uris.size)
                    }
                }
            }
        }
    }
    val baos = java.io.ByteArrayOutputStream()
    outDoc.writeTo(baos)
    outDoc.close()
    saveToDownloads(context, "application/pdf", "fusionné.pdf", baos.toByteArray())
}
