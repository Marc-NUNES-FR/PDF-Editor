package org.marc.documents.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import java.io.File

enum class DrawMode {
    PEN,
    HIGHLIGHTER,
    ERASER,
    TEXT
}

data class DrawAction(
    val path: Path,
    val paint: Paint,
    val mode: DrawMode
)

data class TextAnnotation(
    val text: String,
    val x: Float,
    val y: Float,
    val paint: Paint
)

class DrawingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val actions = mutableListOf<DrawAction>()
    private val textAnnotations = mutableListOf<TextAnnotation>()
    private val undoStack = mutableListOf<DrawAction>()
    private val redoStack = mutableListOf<DrawAction>()
    
    private var currentPath = Path()
    private var currentPaint = Paint().apply {
        isAntiAlias = true
        isDither = true
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 5f
        color = android.graphics.Color.BLACK
        textSize = 40f
    }
    
    private var currentMode = DrawMode.PEN
    private var lastX = 0f
    private var lastY = 0f
    
    // PDF rendering
    private var pdfRenderer: PdfRenderer? = null
    private var pdfBitmap: Bitmap? = null
    private var currentPage: PdfRenderer.Page? = null
    private var currentPageIndex = 0
    
    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun loadPdf(filePath: String) {
        try {
            val file = File(filePath)
            val parcelFileDescriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            pdfRenderer = PdfRenderer(parcelFileDescriptor)
            if (pdfRenderer!!.pageCount > 0) {
                currentPageIndex = 0
                currentPage = pdfRenderer!!.openPage(currentPageIndex)
                renderPageToBitmap()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun renderPageToBitmap() {
        val page = currentPage ?: return
        val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        pdfBitmap = bitmap
        invalidate()
    }

    fun nextPage() {
        val renderer = pdfRenderer ?: return
        if (currentPageIndex < renderer.pageCount - 1) {
            currentPage?.close()
            currentPageIndex++
            currentPage = renderer.openPage(currentPageIndex)
            renderPageToBitmap()
        }
    }

    fun previousPage() {
        val renderer = pdfRenderer ?: return
        if (currentPageIndex > 0) {
            currentPage?.close()
            currentPageIndex--
            currentPage = renderer.openPage(currentPageIndex)
            renderPageToBitmap()
        }
    }

    fun setDrawMode(mode: DrawMode) {
        currentMode = mode
        updatePaint()
    }

    fun setColor(color: Int) {
        currentPaint.color = color
        updatePaint()
    }

    fun setStrokeWidth(width: Float) {
        currentPaint.strokeWidth = width
        updatePaint()
    }

    fun setTextSize(size: Float) {
        currentPaint.textSize = size
    }

    private fun updatePaint() {
        when (currentMode) {
            DrawMode.PEN -> {
                currentPaint.alpha = 255
                currentPaint.xfermode = null
                currentPaint.style = Paint.Style.STROKE
            }
            DrawMode.HIGHLIGHTER -> {
                currentPaint.alpha = 100
                currentPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
                currentPaint.style = Paint.Style.STROKE
            }
            DrawMode.ERASER -> {
                currentPaint.alpha = 255
                currentPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                currentPaint.style = Paint.Style.STROKE
                currentPaint.strokeWidth = 30f
            }
            DrawMode.TEXT -> {
                currentPaint.alpha = 255
                currentPaint.xfermode = null
                currentPaint.style = Paint.Style.FILL
            }
        }
    }

    fun addTextAnnotation(text: String, x: Float, y: Float) {
        val textPaint = Paint(currentPaint)
        textPaint.style = Paint.Style.FILL
        textAnnotations.add(TextAnnotation(text, x, y, textPaint))
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                if (currentMode == DrawMode.TEXT) {
                    return true
                }
                currentPath = Path()
                currentPath.moveTo(x, y)
                lastX = x
                lastY = y
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (currentMode == DrawMode.TEXT) {
                    return true
                }
                currentPath.quadTo(lastX, lastY, (x + lastX) / 2, (y + lastY) / 2)
                lastX = x
                lastY = y
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (currentMode == DrawMode.TEXT) {
                    return true
                }
                currentPath.lineTo(lastX, lastY)
                val action = DrawAction(Path(currentPath), Paint(currentPaint), currentMode)
                actions.add(action)
                undoStack.clear()
                redoStack.clear()
                currentPath.reset()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        
        // Dessiner le PDF en arrière-plan
        pdfBitmap?.let { bitmap ->
            val scale = minOf(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height)
            val scaledWidth = bitmap.width * scale
            val scaledHeight = bitmap.height * scale
            val left = (width - scaledWidth) / 2
            val top = (height - scaledHeight) / 2
            canvas.drawBitmap(bitmap, null, android.graphics.RectF(left, top, left + scaledWidth, top + scaledHeight), null)
        }
        
        // Dessiner toutes les actions validées
        for (action in actions) {
            canvas.drawPath(action.path, action.paint)
        }
        
        // Dessiner les annotations texte
        for (annotation in textAnnotations) {
            canvas.drawText(annotation.text, annotation.x, annotation.y, annotation.paint)
        }
        
        // Dessiner le chemin en cours
        if (!currentPath.isEmpty && currentMode != DrawMode.TEXT) {
            canvas.drawPath(currentPath, currentPaint)
        }
    }

    fun undo() {
        if (actions.isNotEmpty()) {
            val action = actions.removeAt(actions.size - 1)
            undoStack.add(action)
            invalidate()
        } else if (textAnnotations.isNotEmpty()) {
            textAnnotations.removeAt(textAnnotations.size - 1)
            invalidate()
        }
    }

    fun redo() {
        if (undoStack.isNotEmpty()) {
            val action = undoStack.removeAt(undoStack.size - 1)
            actions.add(action)
            invalidate()
        }
    }

    fun clearAll() {
        actions.clear()
        textAnnotations.clear()
        undoStack.clear()
        redoStack.clear()
        invalidate()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        currentPage?.close()
        pdfRenderer?.close()
    }
}
