package org.marc.documents.editor.files

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns

/** Résout le vrai nom d'affichage d'un fichier via le ContentResolver. */
fun resolveDisplayName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (nameIndex >= 0 && cursor.moveToFirst()) {
            val name = cursor.getString(nameIndex)
            if (!name.isNullOrBlank()) return name
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        ?: "Document"
}

/** Résout la taille en octets d'un fichier via le ContentResolver. */
fun resolveSizeBytes(context: Context, uri: Uri): Long {
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (sizeIndex >= 0 && cursor.moveToFirst()) {
            return cursor.getLong(sizeIndex)
        }
    }
    return 0L
}

enum class FileKind {
    PDF, IMAGE, TEXT, WORD, EXCEL, POWERPOINT, ARCHIVE, OTHER
}

/** Détermine le type de fichier à partir du nom ou du MIME type. */
fun resolveFileKind(fileName: String, mimeType: String?): FileKind {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when {
        mimeType == "application/pdf" || ext == "pdf" -> FileKind.PDF
        mimeType?.startsWith("image/") == true || ext in setOf("png", "jpg", "jpeg", "gif", "webp", "bmp") -> FileKind.IMAGE
        mimeType?.startsWith("text/") == true || ext in setOf("txt", "md", "csv", "json", "xml", "html") -> FileKind.TEXT
        ext in setOf("doc", "docx", "odt", "rtf") -> FileKind.WORD
        ext in setOf("xls", "xlsx", "ods", "csv") -> FileKind.EXCEL
        ext in setOf("ppt", "pptx", "odp") -> FileKind.POWERPOINT
        ext in setOf("zip", "rar", "7z", "tar", "gz") -> FileKind.ARCHIVE
        else -> FileKind.OTHER
    }
}

/** MIME types acceptés par le sélecteur de fichiers — uniquement les formats supportés. */
val supportedMimeTypes = arrayOf(
    "application/pdf",
    "image/*",
    "text/plain",
    "text/markdown",
    "application/msword",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.ms-excel",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
)

/** Extensions de fichiers supportées (fallback quand le MIME type est inconnu). */
val supportedExtensions = setOf(
    "pdf", "png", "jpg", "jpeg", "gif", "webp", "bmp",
    "txt", "md", "csv", "json", "xml",
    "docx", "xlsx"
)

/** Vérifie si un fichier est supporté par l'app. */
fun isSupportedFile(fileName: String, mimeType: String?): Boolean {
    val kind = resolveFileKind(fileName, mimeType)
    return when (kind) {
        FileKind.PDF, FileKind.IMAGE, FileKind.TEXT, FileKind.WORD, FileKind.EXCEL -> true
        else -> false
    }
}
