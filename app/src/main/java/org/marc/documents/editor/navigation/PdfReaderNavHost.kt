package org.marc.documents.editor.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.marc.documents.editor.PendingOpenFile
import org.marc.documents.editor.annotator.AnnotatorViewModel
import org.marc.documents.editor.annotator.PdfReaderAnnotatorRoute
import org.marc.documents.editor.files.FileManagerScreen
import org.marc.documents.editor.files.FileManagerViewModel
import org.marc.documents.editor.files.FileKind
import org.marc.documents.editor.files.ManagedDocumentItem
import org.marc.documents.editor.files.resolveFileKind
import org.marc.documents.editor.search.PdfSearchScreen
import org.marc.documents.editor.search.PdfSearchViewModel
import org.marc.documents.editor.settings.SettingsScreen
import org.marc.documents.editor.settings.SettingsViewModel
import org.marc.documents.editor.thumbnails.PageThumbnailsScreen
import org.marc.documents.editor.thumbnails.PageThumbnailsViewModel
import org.marc.documents.editor.toolbox.ToolboxScreen
import org.marc.documents.editor.toolbox.ToolboxViewModel
import org.marc.documents.editor.ui.screens.GenericFileViewerScreen

/** Fichier non-PDF en attente d'affichage (via navigation). */
object PendingGenericFile {
    var item: ManagedDocumentItem? = null
}

object AppRoutes {
    const val FILES = "files"
    const val READER = "reader"
    const val THUMBNAILS = "thumbnails"
    const val SEARCH = "search"
    const val TOOLBOX = "toolbox"
    const val SETTINGS = "settings"
    const val GENERIC_VIEWER = "generic_viewer"
}

@Composable
fun PdfReaderApp() {
    val navController = rememberNavController()
    val context = LocalContext.current

    val fileManagerVm: FileManagerViewModel = viewModel()
    val annotatorVm: AnnotatorViewModel = viewModel()
    val thumbnailsVm: PageThumbnailsViewModel = viewModel()
    val searchVm: PdfSearchViewModel = viewModel()
    val toolboxVm: ToolboxViewModel = viewModel()
    val settingsVm: SettingsViewModel = viewModel()

    // Ouvre un PDF passé via « Ouvrir avec » (ACTION_VIEW)
    LaunchedEffect(PendingOpenFile.uri) {
        PendingOpenFile.uri?.let { uri ->
            annotatorVm.openDocument(context, uri)
            PendingOpenFile.uri = null
            navController.navigate(AppRoutes.READER)
        }
    }

    NavHost(
        navController = navController,
        startDestination = AppRoutes.FILES
    ) {
        composable(AppRoutes.FILES) {
            FileManagerScreen(
                viewModel = fileManagerVm,
                onOpenDocument = { item ->
                    val uri = item.uri
                    if (uri != null) {
                        val kind = resolveFileKind(item.name, null)
                        if (kind == FileKind.PDF) {
                            annotatorVm.openDocument(context, uri)
                            navController.navigate(AppRoutes.READER)
                        } else {
                            PendingGenericFile.item = item
                            navController.navigate(AppRoutes.GENERIC_VIEWER)
                        }
                    }
                },
                onOpenToolbox = { navController.navigate(AppRoutes.TOOLBOX) },
                onOpenScanner = { /* TODO: scanner */ },
                onOpenSign = { /* TODO: sign */ }
            )
        }

        composable(AppRoutes.READER) {
            PdfReaderAnnotatorRoute(
                viewModel = annotatorVm,
                onBackToFiles = { navController.popBackStack() },
                onOpenThumbnails = { totalPages ->
                    thumbnailsVm.loadPageCount(totalPages)
                    navController.navigate(AppRoutes.THUMBNAILS)
                },
                onOpenSearch = { navController.navigate(AppRoutes.SEARCH) },
                onOpenToolbox = { navController.navigate(AppRoutes.TOOLBOX) },
                onOpenSettings = { navController.navigate(AppRoutes.SETTINGS) }
            )
        }

        composable(AppRoutes.GENERIC_VIEWER) {
            val item = PendingGenericFile.item
            if (item != null && item.uri != null) {
                GenericFileViewerScreen(
                    uri = item.uri,
                    fileName = item.name,
                    onBack = { navController.popBackStack() }
                )
            } else {
                navController.popBackStack()
            }
        }

        composable(AppRoutes.THUMBNAILS) {
            PageThumbnailsScreen(
                viewModel = thumbnailsVm,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(AppRoutes.SEARCH) {
            PdfSearchScreen(
                viewModel = searchVm,
                onNavigateBack = { navController.popBackStack() },
                onJumpToPage = { pageIndex ->
                    annotatorVm.jumpToPage(pageIndex)
                    navController.popBackStack()
                }
            )
        }

        composable(AppRoutes.TOOLBOX) {
            ToolboxScreen(
                viewModel = toolboxVm,
                onNavigateBack = { navController.popBackStack() },
                onLaunchTool = { /* Déclencher le worker PDF ou le sélecteur de document */ }
            )
        }

        composable(AppRoutes.SETTINGS) {
            SettingsScreen(
                viewModel = settingsVm,
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
