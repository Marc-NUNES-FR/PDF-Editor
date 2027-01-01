package org.marc.documents.editor

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.marc.documents.editor.navigation.PdfReaderApp
import org.marc.documents.editor.ui.theme.DocumentsEditorTheme

class MainActivity : ComponentActivity() {
    /** URI d'un PDF à ouvrir via « Ouvrir avec » — hoisted State, pas de singleton. */
    private var pendingOpenUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleOpenIntent(intent)
        setContent {
            DocumentsEditorTheme {
                PdfReaderApp(
                    pendingOpenUri = pendingOpenUri,
                    onPendingOpenUriConsumed = { pendingOpenUri = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleOpenIntent(intent)
    }

    private fun handleOpenIntent(intent: Intent) {
        if (intent.action == Intent.ACTION_VIEW) {
            intent.data?.let { uri ->
                if (intent.type == "application/pdf" || uri.toString().endsWith(".pdf", ignoreCase = true)) {
                    pendingOpenUri = uri
                }
            }
        }
    }
}
