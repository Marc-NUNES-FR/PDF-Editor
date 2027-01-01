package org.marc.documents.editor.fillandsign

import android.content.Context
import android.graphics.Color as AndroidColor
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class SavedSignature(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val color: Color,
    /** Points normalisés 0..1 pour redimensionnement libre */
    val points: List<Offset>
) {
    val path: Path
        get() = Path().apply {
            if (points.isNotEmpty()) {
                moveTo(points.first().x, points.first().y)
                points.drop(1).forEach { lineTo(it.x, it.y) }
            }
        }
}

val signatureColors: List<Color> = listOf(
    Color(0xFFDC2626), // rouge
    Color(0xFF16A34A), // vert
    Color(0xFF2563EB), // bleu
    Color.Black       // noir
)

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

private fun signaturesFile(context: Context): File {
    val dir = File(context.filesDir, "signatures")
    dir.mkdirs()
    return File(dir, "saved_signatures.json")
}

fun loadSavedSignatures(context: Context): List<SavedSignature> {
    val file = signaturesFile(context)
    if (!file.exists()) return emptyList()
    return try {
        val arr = JSONArray(file.readText())
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val pointsArr = o.getJSONArray("points")
            val points = (0 until pointsArr.length()).map { j ->
                val p = pointsArr.getJSONArray(j)
                Offset(p.getDouble(0).toFloat(), p.getDouble(1).toFloat())
            }
            SavedSignature(
                id = o.optString("id", UUID.randomUUID().toString()),
                name = o.getString("name"),
                color = intToColor(o.getInt("color")),
                points = points
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}

fun saveSavedSignatures(context: Context, signatures: List<SavedSignature>) {
    try {
        val arr = JSONArray()
        signatures.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("name", s.name)
                put("color", colorToInt(s.color))
                put("points", JSONArray().apply {
                    s.points.forEach { p -> put(JSONArray().put(p.x).put(p.y)) }
                })
            })
        }
        signaturesFile(context).writeText(arr.toString(2))
    } catch (_: Exception) {}
}
