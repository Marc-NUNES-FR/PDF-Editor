package org.marc.documents.editor.annotator

import android.content.Context
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private fun colorToInt(color: Color): Int = AndroidColor.argb(
    (color.alpha * 255).toInt(),
    (color.red * 255).toInt(),
    (color.green * 255).toInt(),
    (color.blue * 255).toInt()
)

private fun intToColor(int: Int): Color = Color(
    red = ((int shr 16) and 0xFF) / 255f,
    green = ((int shr 8) and 0xFF) / 255f,
    blue = (int and 0xFF) / 255f,
    alpha = ((int shr 24) and 0xFF) / 255f
)

private fun offsetToJson(o: Offset): JSONArray = JSONArray().put(o.x).put(o.y)

private fun jsonToOffset(a: JSONArray): Offset = Offset(a.getDouble(0).toFloat(), a.getDouble(1).toFloat())

private fun pointsToJson(points: List<Offset>): JSONArray {
    val arr = JSONArray()
    points.forEach { arr.put(offsetToJson(it)) }
    return arr
}

private fun jsonToPoints(arr: JSONArray): List<Offset> =
    (0 until arr.length()).map { jsonToOffset(arr.getJSONArray(it)) }

private fun pathFromPoints(points: List<Offset>): Path = Path().apply {
    if (points.isNotEmpty()) {
        moveTo(points.first().x, points.first().y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
    }
}

private fun strokeToJson(s: StrokeAnnotation): JSONObject = JSONObject().apply {
    put("points", pointsToJson(s.points))
    put("color", colorToInt(s.color))
    put("strokeWidth", s.strokeWidth)
    put("isHighlighter", s.isHighlighter)
    put("isEraser", s.isEraser)
}

private fun jsonToStroke(o: JSONObject, pageIndex: Int): StrokeAnnotation {
    val points = jsonToPoints(o.getJSONArray("points"))
    return StrokeAnnotation(
        pageIndex = pageIndex,
        path = pathFromPoints(points),
        color = intToColor(o.getInt("color")),
        strokeWidth = o.getDouble("strokeWidth").toFloat(),
        isHighlighter = o.optBoolean("isHighlighter", false),
        isEraser = o.optBoolean("isEraser", false),
        points = points
    )
}

private fun textToJson(t: TextAnnotation): JSONObject = JSONObject().apply {
    put("text", t.text)
    put("position", offsetToJson(t.position))
    put("color", colorToInt(t.color))
    put("textSizeSp", t.textSizeSp)
    put("fontFamily", t.fontFamily)
    put("bold", t.bold)
    put("italic", t.italic)
    put("rotationDegrees", t.rotationDegrees)
    put("borderColor", t.borderColor?.let { colorToInt(it) } ?: JSONObject.NULL)
    put("fillColor", t.fillColor?.let { colorToInt(it) } ?: JSONObject.NULL)
    put("borderWidthDp", t.borderWidthDp)
    put("opacity", t.opacity)
    put("horizontalAlign", t.horizontalAlign)
    put("verticalAlign", t.verticalAlign)
}

private fun jsonToText(o: JSONObject, pageIndex: Int): TextAnnotation = TextAnnotation(
    pageIndex = pageIndex,
    text = o.getString("text"),
    position = jsonToOffset(o.getJSONArray("position")),
    color = intToColor(o.getInt("color")),
    textSizeSp = o.getDouble("textSizeSp").toFloat(),
    fontFamily = o.optString("fontFamily", "Default"),
    bold = o.optBoolean("bold", false),
    italic = o.optBoolean("italic", false),
    rotationDegrees = o.optDouble("rotationDegrees", 0.0).toFloat(),
    borderColor = if (o.isNull("borderColor")) null else intToColor(o.getInt("borderColor")),
    fillColor = if (o.isNull("fillColor")) null else intToColor(o.getInt("fillColor")),
    borderWidthDp = o.optDouble("borderWidthDp", 1.0).toFloat(),
    opacity = o.optDouble("opacity", 1.0).toFloat(),
    horizontalAlign = o.optInt("horizontalAlign", 0),
    verticalAlign = o.optInt("verticalAlign", 0)
)

private fun noteToJson(n: NoteAnnotation): JSONObject = JSONObject().apply {
    put("position", offsetToJson(n.position))
    put("note", n.note)
    put("color", colorToInt(n.color))
}

private fun jsonToNote(o: JSONObject, pageIndex: Int): NoteAnnotation = NoteAnnotation(
    pageIndex = pageIndex,
    position = jsonToOffset(o.getJSONArray("position")),
    note = o.optString("note", ""),
    color = intToColor(o.getInt("color"))
)

private fun lassoToJson(l: LassoAnnotation): JSONObject = JSONObject().apply {
    put("points", pointsToJson(l.points))
    put("color", colorToInt(l.color))
    put("redacted", l.redacted)
}

private fun jsonToLasso(o: JSONObject, pageIndex: Int): LassoAnnotation = LassoAnnotation(
    pageIndex = pageIndex,
    points = jsonToPoints(o.getJSONArray("points")),
    color = intToColor(o.getInt("color")),
    redacted = o.optBoolean("redacted", false)
)

private fun pageToJson(p: PageAnnotations): JSONObject = JSONObject().apply {
    put("strokes", JSONArray().apply { p.strokes.forEach { put(strokeToJson(it)) } })
    put("texts", JSONArray().apply { p.texts.forEach { put(textToJson(it)) } })
    put("notes", JSONArray().apply { p.notes.forEach { put(noteToJson(it)) } })
    put("lassos", JSONArray().apply { p.lassos.forEach { put(lassoToJson(it)) } })
}

private fun jsonToPage(o: JSONObject, pageIndex: Int): PageAnnotations = PageAnnotations(
    strokes = (0 until o.getJSONArray("strokes").length()).map {
        jsonToStroke(o.getJSONArray("strokes").getJSONObject(it), pageIndex)
    },
    texts = (0 until o.getJSONArray("texts").length()).map {
        jsonToText(o.getJSONArray("texts").getJSONObject(it), pageIndex)
    },
    notes = (0 until o.getJSONArray("notes").length()).map {
        jsonToNote(o.getJSONArray("notes").getJSONObject(it), pageIndex)
    },
    lassos = (0 until o.getJSONArray("lassos").length()).map {
        jsonToLasso(o.getJSONArray("lassos").getJSONObject(it), pageIndex)
    }
)

private fun annotationsFile(context: Context, uri: Uri): File {
    val dir = File(context.filesDir, "annotations")
    dir.mkdirs()
    val key = uri.toString().hashCode().toUInt().toString(16)
    return File(dir, "annotations_$key.json")
}

/** Sauvegarde les annotations d'un document (toutes pages) en JSON. */
fun saveAnnotations(context: Context, uri: Uri, annotationsByTab: Map<String, Map<Int, PageAnnotations>>) {
    // On sauvegarde uniquement l'onglet actif (premier onglet du document)
    // Pour simplifier : on fusionne tous les onglets par page.
    val merged = mutableMapOf<Int, PageAnnotations>()
    annotationsByTab.values.forEach { tabMap ->
        tabMap.forEach { (page, anns) ->
            val existing = merged[page] ?: PageAnnotations()
            merged[page] = PageAnnotations(
                strokes = existing.strokes + anns.strokes,
                texts = existing.texts + anns.texts,
                notes = existing.notes + anns.notes,
                lassos = existing.lassos + anns.lassos
            )
        }
    }
    val root = JSONObject()
    val pages = JSONObject()
    merged.forEach { (pageIndex, anns) ->
        pages.put(pageIndex.toString(), pageToJson(anns))
    }
    root.put("pages", pages)
    try {
        annotationsFile(context, uri).writeText(root.toString(2))
    } catch (_: Exception) {}
}

/** Charge les annotations sauvegardées d'un document. */
fun loadAnnotations(context: Context, uri: Uri): Map<Int, PageAnnotations> {
    val file = annotationsFile(context, uri)
    if (!file.exists()) return emptyMap()
    return try {
        val root = JSONObject(file.readText())
        val pages = root.getJSONObject("pages")
        val result = mutableMapOf<Int, PageAnnotations>()
        val keys = pages.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val pageIndex = key.toInt()
            result[pageIndex] = jsonToPage(pages.getJSONObject(key), pageIndex)
        }
        result
    } catch (_: Exception) {
        emptyMap()
    }
}
