package org.marc.documents.editor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import org.marc.documents.editor.navigation.PdfReaderApp
import org.marc.documents.editor.ui.theme.DocumentsEditorTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            DocumentsEditorTheme {
                PdfReaderApp()
            }
        }
    }
}
