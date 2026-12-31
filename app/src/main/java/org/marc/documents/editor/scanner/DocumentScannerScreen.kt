package org.marc.documents.editor.scanner

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentScannerRoute(
    onNavigateBack: () -> Unit,
    onPdfScanned: (Uri) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity

    var scannedPdfUri by remember { mutableStateOf<Uri?>(null) }
    var scannedPageCount by remember { mutableIntStateOf(0) }
    var enableOcr by remember { mutableStateOf(true) }
    var saveLocally by remember { mutableStateOf(true) }
    var rotationDegrees by remember { mutableIntStateOf(0) }

    val scannerOptions = remember {
        GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(20)
            .setResultFormats(
                GmsDocumentScannerOptions.RESULT_FORMAT_JPEG,
                GmsDocumentScannerOptions.RESULT_FORMAT_PDF
            )
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
    }

    val scannerClient = remember { GmsDocumentScanning.getClient(scannerOptions) }

    val scannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            scannedPdfUri = scanResult?.pdf?.uri
            scannedPageCount = scanResult?.pages?.size ?: 0
        }
    }

    fun launchScanner() {
        activity ?: return
        scannerClient.getStartScanIntent(activity)
            .addOnSuccessListener { intentSender ->
                scannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
            }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            TopAppBar(
                title = { Text("Numériser") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Retour")
                    }
                },
                actions = {
                    IconButton(onClick = { rotationDegrees = (rotationDegrees - 90) % 360 }) {
                        Icon(Icons.Outlined.RotateLeft, contentDescription = "Pivoter à gauche")
                    }
                    IconButton(onClick = { rotationDegrees = (rotationDegrees + 90) % 360 }) {
                        Icon(Icons.Outlined.RotateRight, contentDescription = "Pivoter à droite")
                    }
                    IconButton(onClick = {
                        scannedPdfUri = null
                        scannedPageCount = 0
                    }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Supprimer")
                    }
                }
            )
        },
        bottomBar = {
            if (scannedPdfUri != null) {
                Surface(tonalElevation = 2.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Convertir en texte consultable (OCR)")
                            Switch(checked = enableOcr, onCheckedChange = { enableOcr = it })
                        }
                        Button(
                            onClick = { scannedPdfUri?.let(onPdfScanned) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("ENREGISTRER ($scannedPageCount pages)")
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Enregistrer dans le dossier local", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.width(8.dp))
                            Switch(checked = saveLocally, onCheckedChange = { saveLocally = it })
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.surfaceDim),
            contentAlignment = Alignment.Center
        ) {
            if (scannedPdfUri == null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Outlined.DocumentScanner,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text("Aucune page numérisée")
                    Button(onClick = ::launchScanner) {
                        Text("Lancer le numériseur")
                    }
                }
            } else {
                Text("Document prêt — $scannedPageCount page(s) (Rotation : $rotationDegrees°)")
            }
        }
    }
}
