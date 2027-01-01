package org.marc.documents.editor.annotator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup

/** Type d'élément sélectionné pour adapter le contenu du Toaster. */
enum class SelectionType { TEXT, INK, NOTE, LASSO_GROUP }

/** Informations de la sélection active pour positionner le Toaster. */
data class SelectionInfo(
    val id: String,
    val type: SelectionType,
    val bounds: Rect
)

/**
 * Toaster contextuel unifié : menu flottant au-dessus de l'élément sélectionné.
 * Positionnement anti-clipping : centré horizontalement au-dessus de la sélection,
 * rabat en dessous si pas assez de place en haut.
 */
@Composable
fun FloatingContextToolbar(
    selection: SelectionInfo,
    screenWidth: Int,
    screenHeight: Int,
    onColor: () -> Unit = {},
    onTextSize: () -> Unit = {},
    onStyle: () -> Unit = {},
    onEdit: () -> Unit = {},
    onDuplicate: () -> Unit = {},
    onDelete: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val toolbarWidth = 220
    val toolbarHeight = 48

    // Calcul anti-clipping de la position
    val centerX = ((selection.bounds.left + selection.bounds.right) / 2f).toInt() - toolbarWidth / 2
    val clampedX = centerX.coerceIn(8, (screenWidth - toolbarWidth - 8).coerceAtLeast(8))
    val aboveY = selection.bounds.top.toInt() - toolbarHeight - 12
    val y = if (aboveY >= 8) aboveY
    else (selection.bounds.bottom.toInt() + 12).coerceAtMost(screenHeight - toolbarHeight - 8)

    Popup(offset = IntOffset(clampedX, y)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            shadowElevation = 8.dp,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            modifier = modifier
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                when (selection.type) {
                    SelectionType.TEXT -> {
                        FloatingToolButton(Icons.Outlined.Edit, "Modifier") { onEdit() }
                        FloatingToolButton(Icons.Outlined.Palette, "Style") { onStyle() }
                        FloatingToolButton(Icons.Outlined.ContentCopy, "Dupliquer") { onDuplicate() }
                        FloatingToolButton(Icons.Outlined.DeleteOutline, "Supprimer") { onDelete() }
                    }
                    SelectionType.INK -> {
                        FloatingToolButton(Icons.Outlined.Colorize, "Couleur") { onColor() }
                        FloatingToolButton(Icons.Outlined.ContentCopy, "Dupliquer") { onDuplicate() }
                        FloatingToolButton(Icons.Outlined.DeleteOutline, "Supprimer") { onDelete() }
                    }
                    SelectionType.NOTE -> {
                        FloatingToolButton(Icons.Outlined.Colorize, "Couleur") { onColor() }
                        FloatingToolButton(Icons.Outlined.DeleteOutline, "Supprimer") { onDelete() }
                    }
                    SelectionType.LASSO_GROUP -> {
                        FloatingToolButton(Icons.Outlined.Colorize, "Couleur") { onColor() }
                        FloatingToolButton(Icons.Outlined.ContentCopy, "Dupliquer") { onDuplicate() }
                        FloatingToolButton(Icons.Outlined.DeleteOutline, "Supprimer") { onDelete() }
                    }
                }
            }
        }
    }
}

/** Bouton icône compact pour le Toaster. */
@Composable
private fun FloatingToolButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(36.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurface
        )
    }
}
