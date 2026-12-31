package org.marc.documents.editor.annotator

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

@Composable
fun PdfPageViewer(
    uri: Uri,
    pageIndex: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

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

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when {
            bitmap != null ->
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = "Page PDF",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            error != null ->
                Text("Erreur : $error")
            else ->
                Text("Chargement...")
        }
    }
}
