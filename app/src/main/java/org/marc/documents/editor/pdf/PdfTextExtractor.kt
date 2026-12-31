package org.marc.documents.editor.pdf

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.StringWriter

/** Une ligne de texte extraite du PDF avec sa zone (coordonnées normalisées 0..1). */
data class PdfTextLine(
    val pageIndex: Int,
    val text: String,
    /** Zone normalisée : left, top, right, bottom (0..1, origine en haut à gauche). */
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

data class PdfPageText(
    val pageIndex: Int,
    val pageWidthPts: Float,
    val pageHeightPts: Float,
    val lines: List<PdfTextLine>
)

/** Extrait le texte de toutes les pages d'un PDF avec les zones de chaque ligne. */
object PdfTextExtractor {

    fun extract(context: Context, uri: Uri): List<PdfPageText> {
        // Limiter la taille pour éviter OutOfMemoryError sur gros PDFs
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return emptyList()
        if (bytes.size > 20 * 1024 * 1024) { // 20 MB max
            android.util.Log.w("PdfTextExtractor", "PDF too large for text extraction: ${bytes.size} bytes")
            return emptyList()
        }
        val document = try {
            PDDocument.load(bytes)
        } catch (e: OutOfMemoryError) {
            android.util.Log.e("PdfTextExtractor", "OOM loading PDF", e)
            return emptyList()
        } catch (e: Exception) {
            android.util.Log.e("PdfTextExtractor", "Failed to load PDF", e)
            return emptyList()
        }
        try {
            val result = mutableListOf<PdfPageText>()
            for (pageIndex in 0 until document.numberOfPages) {
                val page = document.getPage(pageIndex)
                val box = page.cropBox
                val pageWidth = box.width.toFloat()
                val pageHeight = box.height.toFloat()
                if (pageWidth <= 0 || pageHeight <= 0) continue

                // Collecte les glyphs avec leurs positions
                val glyphs = mutableListOf<Glyph>()
                val stripper = object : PDFTextStripper() {
                    override fun processTextPosition(text: TextPosition) {
                        val t = text.getUnicode()
                        if (t.isBlank()) return
                        glyphs += Glyph(
                            char = t,
                            x = text.getXDirAdj(),
                            y = text.getYDirAdj(),
                            width = text.getWidthDirAdj(),
                            height = text.getHeightDir()
                        )
                    }
                }
                stripper.sortByPosition = true
                stripper.writeText(document, StringWriter())

                // Grouper les glyphs en lignes par proximité verticale
                val lines = groupIntoLines(glyphs, pageWidth, pageHeight, pageIndex)
                result += PdfPageText(pageIndex, pageWidth, pageHeight, lines)
            }
            return result
        } finally {
            document.close()
        }
    }

    private data class Glyph(
        val char: String,
        val x: Float,
        val y: Float,
        val width: Float,
        val height: Float
    )

    /** Groupe les glyphs en lignes et calcule les zones normalisées. */
    private fun groupIntoLines(
        glyphs: List<Glyph>,
        pageWidth: Float,
        pageHeight: Float,
        pageIndex: Int
    ): List<PdfTextLine> {
        if (glyphs.isEmpty()) return emptyList()
        // Trier par Y (descendant car origine en bas à gauche) puis X
        val sorted = glyphs.sortedWith(compareByDescending<Glyph> { it.y }.thenBy { it.x })
        val lines = mutableListOf<MutableList<Glyph>>()
        var currentLine = mutableListOf<Glyph>()
        var currentY = sorted.first().y
        val tolerance = 3f // points

        for (glyph in sorted) {
            if (kotlin.math.abs(glyph.y - currentY) > tolerance && currentLine.isNotEmpty()) {
                lines += currentLine
                currentLine = mutableListOf()
                currentY = glyph.y
            }
            currentLine += glyph
        }
        if (currentLine.isNotEmpty()) lines += currentLine

        return lines.map { line ->
            val sortedLine = line.sortedBy { it.x }
            val text = sortedLine.joinToString("") { it.char }
            val minX = sortedLine.minOf { it.x }
            val maxX = sortedLine.maxOf { it.x + it.width }
            val minY = sortedLine.minOf { it.y - it.height }
            val maxY = sortedLine.maxOf { it.y }
            // Conversion en coordonnées normalisées avec origine en HAUT à gauche
            PdfTextLine(
                pageIndex = pageIndex,
                text = text,
                left = (minX / pageWidth).coerceIn(0f, 1f),
                top = (1f - maxY / pageHeight).coerceIn(0f, 1f),
                right = (maxX / pageWidth).coerceIn(0f, 1f),
                bottom = (1f - minY / pageHeight).coerceIn(0f, 1f)
            )
        }.filter { it.text.isNotBlank() }
    }
}
