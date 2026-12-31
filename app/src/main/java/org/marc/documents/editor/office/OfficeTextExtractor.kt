package org.marc.documents.editor.office

import android.content.Context
import android.net.Uri
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.util.zip.ZipInputStream

/** Résultat de l'extraction de texte d'un document Office. */
data class ExtractedDocument(
    val title: String,
    val content: String,
    val isEmpty: Boolean
)

/** Extrait le texte lisible des fichiers .docx et .xlsx en parsant leur XML interne. */
object OfficeTextExtractor {

    fun extract(context: Context, uri: Uri, fileName: String): ExtractedDocument {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                when (ext) {
                    "docx" -> extractDocx(stream)
                    "xlsx" -> extractXlsx(stream)
                    else -> ExtractedDocument(fileName, "Format non supporté : .$ext", true)
                }
            } ?: ExtractedDocument(fileName, "Impossible de lire le fichier", true)
        } catch (e: Exception) {
            ExtractedDocument(fileName, "Erreur d'extraction : ${e.message}", true)
        }
    }

    /** .docx : ZIP contenant word/document.xml avec des balises <w:t>texte</w:t>. */
    private fun extractDocx(stream: InputStream): ExtractedDocument {
        val zip = ZipInputStream(stream)
        var documentXml: String? = null
        var entry = zip.nextEntry
        while (entry != null) {
            if (entry.name == "word/document.xml") {
                documentXml = zip.readText()
                break
            }
            zip.closeEntry()
            entry = zip.nextEntry
        }
        zip.close()
        val xml = documentXml ?: return ExtractedDocument("document.docx", "Contenu introuvable", true)

        val parser = Xml.newPullParser()
        parser.setInput(xml.byteInputStream(), "UTF-8")
        val sb = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "t") {
                val text = parser.nextText()
                if (text.isNotBlank()) sb.append(text).append(' ')
            } else if (event == XmlPullParser.END_TAG && parser.name == "p") {
                sb.append('\n')
            }
            event = parser.next()
        }
        val content = sb.toString().trim()
        return ExtractedDocument("document.docx", content.ifEmpty { "Document vide" }, content.isEmpty())
    }

    /** .xlsx : ZIP avec xl/sharedStrings.xml (texte) et xl/worksheets/sheet1.xml (cellules). */
    private fun extractXlsx(stream: InputStream): ExtractedDocument {
        val zip = ZipInputStream(stream)
        val sharedStrings = mutableListOf<String>()
        val sheets = mutableListOf<String>()
        var entry = zip.nextEntry
        while (entry != null) {
            when {
                entry.name == "xl/sharedStrings.xml" -> {
                    sharedStrings += parseSharedStrings(zip.readText())
                }
                entry.name.startsWith("xl/worksheets/") && entry.name.endsWith(".xml") -> {
                    sheets += zip.readText()
                }
            }
            zip.closeEntry()
            entry = zip.nextEntry
        }
        zip.close()

        if (sharedStrings.isEmpty() && sheets.isEmpty()) {
            return ExtractedDocument("classeur.xlsx", "Classeur vide", true)
        }

        val sb = StringBuilder()
        sheets.forEachIndexed { index, sheetXml ->
            sb.append("\n=== Feuille ${index + 1} ===\n")
            sb.append(parseWorksheet(sheetXml, sharedStrings))
        }
        if (sheets.isEmpty() && sharedStrings.isNotEmpty()) {
            sb.append(sharedStrings.joinToString("\n"))
        }
        val content = sb.toString().trim()
        return ExtractedDocument(" classeur.xlsx".trim(), content.ifEmpty { "Classeur vide" }, content.isEmpty())
    }

    private fun parseSharedStrings(xml: String): List<String> {
        val parser = Xml.newPullParser()
        parser.setInput(xml.byteInputStream(), "UTF-8")
        val result = mutableListOf<String>()
        var currentSi = StringBuilder()
        var inT = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when {
                event == XmlPullParser.START_TAG && parser.name == "si" -> currentSi = StringBuilder()
                event == XmlPullParser.START_TAG && parser.name == "t" -> inT = true
                event == XmlPullParser.TEXT && inT -> currentSi.append(parser.text)
                event == XmlPullParser.END_TAG && parser.name == "t" -> inT = false
                event == XmlPullParser.END_TAG && parser.name == "si" -> {
                    result += currentSi.toString()
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun parseWorksheet(xml: String, sharedStrings: List<String>): String {
        val parser = Xml.newPullParser()
        parser.setInput(xml.byteInputStream(), "UTF-8")
        val sb = StringBuilder()
        var currentCellType: String? = null
        var currentCellValue = StringBuilder()
        var inV = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when {
                event == XmlPullParser.START_TAG && parser.name == "c" -> {
                    currentCellType = parser.getAttributeValue(null, "t")
                    currentCellValue = StringBuilder()
                }
                event == XmlPullParser.START_TAG && parser.name == "v" -> inV = true
                event == XmlPullParser.TEXT && inV -> currentCellValue.append(parser.text)
                event == XmlPullParser.END_TAG && parser.name == "v" -> inV = false
                event == XmlPullParser.END_TAG && parser.name == "c" -> {
                    val raw = currentCellValue.toString()
                    val value = if (currentCellType == "s") {
                        raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                    } else raw
                    if (value.isNotBlank()) sb.append(value).append("  ")
                }
            }
            event = parser.next()
        }
        return sb.toString().trim()
    }

    private fun ZipInputStream.readText(): String {
        return this.bufferedReader().use { it.readText() }
    }
}
