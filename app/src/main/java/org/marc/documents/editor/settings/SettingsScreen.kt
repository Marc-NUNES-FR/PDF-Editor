package org.marc.documents.editor.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    var showScannerDialog by remember { mutableStateOf(false) }
    var showAuthorDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Paramètres — ${state.selectedCategory.label}",
                        style = MaterialTheme.typography.headlineMedium
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Retour"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                )
            )
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            SettingsCategoryRail(
                selected = state.selectedCategory,
                onSelect = viewModel::selectCategory,
                modifier = Modifier
                    .width(260.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(12.dp)
            )

            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                when (state.selectedCategory) {
                    SettingsCategory.GENERAL -> {
                        item {
                            SettingsSwitchRow(
                                title = "Utiliser la barre d'outils sur une seule ligne",
                                subtitle = "Sinon, la barre d'outils s'affiche sur deux lignes.",
                                checked = state.singleLineToolbar,
                                onCheckedChange = { v -> viewModel.updateState { it.copy(singleLineToolbar = v) } }
                            )
                            SettingsSwitchRow(
                                title = "Mode Plein Écran",
                                subtitle = "Masque les barres système lors de la visualisation.",
                                checked = state.fullscreenMode,
                                onCheckedChange = { v -> viewModel.updateState { it.copy(fullscreenMode = v) } }
                            )
                            SettingsSwitchRow(
                                title = "Verrouillage de l'écran en veille",
                                subtitle = "L'écran reste allumé tant que vous consultez un document.",
                                checked = state.keepScreenAwake,
                                onCheckedChange = { v -> viewModel.updateState { it.copy(keepScreenAwake = v) } }
                            )
                            SettingsSwitchRow(
                                title = "Se souvenir de la dernière page",
                                subtitle = "Rouvre les documents récents à la dernière page consultée.",
                                checked = state.rememberLastPage,
                                onCheckedChange = { v -> viewModel.updateState { it.copy(rememberLastPage = v) } }
                            )
                        }
                    }

                    SettingsCategory.DISPLAY -> {
                        item {
                            SettingsSwitchRow(
                                title = "Défilement vertical avec ajustement à la page",
                                subtitle = "Le défilement vertical s'ajuste automatiquement à chaque page.",
                                checked = state.verticalScrollSnap,
                                onCheckedChange = { v -> viewModel.updateState { it.copy(verticalScrollSnap = v) } }
                            )
                            SettingsSwitchRow(
                                title = "Maintenir le niveau de zoom",
                                subtitle = "Conserve le zoom lors du changement de page horizontal.",
                                checked = state.maintainZoom,
                                onCheckedChange = { v -> viewModel.updateState { it.copy(maintainZoom = v) } }
                            )
                            SettingsSectionHeader("Changement de page")
                            SettingsSwitchRow(
                                title = "Tourner la page au toucher",
                                subtitle = "Appuyez sur le bord gauche ou droit en défilement horizontal.",
                                checked = state.tapToTurnPage,
                                onCheckedChange = { v -> viewModel.updateState { it.copy(tapToTurnPage = v) } }
                            )
                        }
                    }

                    SettingsCategory.TABS -> {
                        item {
                            SettingsSwitchRow(
                                title = "Activer les onglets de documents",
                                subtitle = "Permet de garder plusieurs PDF ouverts simultanément.",
                                checked = state.enableTabs,
                                onCheckedChange = { v -> viewModel.updateState { it.copy(enableTabs = v) } }
                            )
                            SettingsSwitchRow(
                                title = "Rouvrir les onglets au démarrage",
                                subtitle = "Restaure les documents ouverts lors de la dernière session.",
                                checked = state.reopenTabsOnLaunch,
                                onCheckedChange = { v -> viewModel.updateState { it.copy(reopenTabsOnLaunch = v) } }
                            )
                        }
                    }

                    SettingsCategory.ANNOTATION -> {
                        item {
                            SettingsSwitchRow(
                                title = "Édition continue d'annotation",
                                subtitle = "La barre d'outils ne revient pas à l'outil main après une annotation.",
                                checked = state.continuousAnnotationEdit,
                                onCheckedChange = { v -> viewModel.updateState { it.copy(continuousAnnotationEdit = v) } }
                            )
                            SettingsSwitchRow(
                                title = "Lissage de l'encre",
                                subtitle = "Les traits d'encre sont automatiquement lissés.",
                                checked = state.inkSmoothing,
                                onCheckedChange = { v -> viewModel.updateState { it.copy(inkSmoothing = v) } }
                            )
                            SettingsSectionHeader("Auteur de l'annotation")
                            SettingsSwitchRow(
                                title = "Liste d'annotations affiche l'auteur",
                                subtitle = "Affiche le nom de l'auteur dans le panneau des annotations.",
                                checked = state.showAuthorInList,
                                onCheckedChange = { v -> viewModel.updateState { it.copy(showAuthorInList = v) } }
                            )
                            SettingsActionRow(
                                title = "Auteur de l'annotation",
                                subtitle = state.annotationAuthor,
                                onClick = { showAuthorDialog = true }
                            )
                        }
                    }

                    SettingsCategory.STYLUS -> {
                        item {
                            SettingsSwitchRow(
                                title = "Stylet comme stylo",
                                subtitle = "Le stylet annote, et un doigt fait défiler et zoomer le visualiseur.",
                                checked = state.stylusAsPen,
                                onCheckedChange = { v -> viewModel.updateState { it.copy(stylusAsPen = v) } }
                            )
                            SettingsSwitchRow(
                                title = "Dessiner avec le doigt",
                                subtitle = "Autorise le dessin au doigt même lorsque Stylet comme Stylo est activé.",
                                checked = state.drawWithFinger,
                                onCheckedChange = { v -> viewModel.updateState { it.copy(drawWithFinger = v) } }
                            )
                        }
                    }

                    SettingsCategory.SCANNER -> {
                        item {
                            SettingsActionRow(
                                title = "Scanner par défaut",
                                subtitle = state.defaultScanner.label,
                                onClick = { showScannerDialog = true }
                            )
                        }
                    }
                }
                item {
                    VersionFooter()
                }
            }
        }
    }

    if (showScannerDialog) {
        ScannerSelectionDialog(
            current = state.defaultScanner,
            onSelect = { engine ->
                viewModel.updateState { it.copy(defaultScanner = engine) }
                showScannerDialog = false
            },
            onDismiss = { showScannerDialog = false }
        )
    }

    if (showAuthorDialog) {
        AuthorInputDialog(
            currentName = state.annotationAuthor,
            onSave = { name ->
                viewModel.updateState { it.copy(annotationAuthor = name) }
                showAuthorDialog = false
            },
            onDismiss = { showAuthorDialog = false }
        )
    }
}

@Composable
private fun SettingsCategoryRail(
    selected: SettingsCategory,
    onSelect: (SettingsCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SettingsCategory.entries.forEach { category ->
            val isSelected = category == selected
            val icon: ImageVector = when (category) {
                SettingsCategory.GENERAL -> Icons.Outlined.Tune
                SettingsCategory.DISPLAY -> Icons.Outlined.AutoStories
                SettingsCategory.TABS -> Icons.Outlined.Tab
                SettingsCategory.ANNOTATION -> Icons.Outlined.EditNote
                SettingsCategory.STYLUS -> Icons.Outlined.Draw
                SettingsCategory.SCANNER -> Icons.Outlined.DocumentScanner
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                        else Color.Transparent
                    )
                    .clickable { onSelect(category) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = category.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 8.dp),
        color = MaterialTheme.colorScheme.outlineVariant
    )
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(vertical = 6.dp)
    )
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun VersionFooter() {
    val context = LocalContext.current
    val versionInfo = remember {
        try {
            val pkgInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            "Version ${pkgInfo.versionName} (${pkgInfo.versionCode})"
        } catch (e: Exception) {
            "Version inconnue"
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HorizontalDivider(modifier = Modifier.padding(bottom = 16.dp))
        Text(
            text = versionInfo,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ScannerSelectionDialog(
    current: ScannerEngine,
    onSelect: (ScannerEngine) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Scanner par défaut") },
        text = {
            Column {
                ScannerEngine.entries.forEach { engine ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(engine) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = engine == current, onClick = { onSelect(engine) })
                        Spacer(Modifier.width(8.dp))
                        Text(engine.label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("ANNULER") }
        }
    )
}

@Composable
private fun AuthorInputDialog(
    currentName: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Auteur de l'annotation") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onSave(text.trim()) }) {
                Text("ENREGISTRER")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ANNULER") }
        }
    )
}
