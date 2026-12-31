package org.marc.documents.editor.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.marc.documents.editor.files.FileKind
import org.marc.documents.editor.files.resolveFileKind
import org.marc.documents.editor.office.OfficeTextExtractor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GenericFileViewerScreen(
    uri: Uri,
    fileName: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val kind = resolveFileKind(fileName, null)

    var textContent by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(uri, kind) {
        isLoading = true
        textContent = withContext(Dispatchers.IO) {
            when (kind) {
                FileKind.TEXT -> context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                FileKind.WORD, FileKind.EXCEL -> {
                    val result = OfficeTextExtractor.extract(context, uri, fileName)
                    result.content
                }
                else -> null
            }
        }
        isLoading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(fileName, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentAlignment = Alignment.Center
        ) {
            when (kind) {
                FileKind.IMAGE -> {
                    AsyncImage(
                        model = uri,
                        contentDescription = fileName,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }
                FileKind.TEXT, FileKind.WORD, FileKind.EXCEL -> {
                    when {
                        isLoading -> CircularProgressIndicator()
                        textContent != null -> {
                            LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                                item {
                                    Text(
                                        text = textContent!!,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                        else -> Text("Impossible de lire ce fichier")
                    }
                }
                else -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Description,
                            contentDescription = null,
                            modifier = Modifier.padding(bottom = 8.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text("Format non supporté", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "Ce type de fichier ne peut pas être affiché pour le moment.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
