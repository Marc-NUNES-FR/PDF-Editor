package com.example.pdfeditor

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

enum class DrawMode {
    PEN,
    HIGHLIGHTER,
    ERASER
}

data class DrawAction(
    val path: Path,
    val paint: Paint,
    val mode: DrawMode
)

class DrawingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val actions = mutableListOf<DrawAction>()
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
    }
    
    private var currentMode = DrawMode.PEN
    private var lastX = 0f
    private var lastY = 0f
    
    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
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
                currentPaint.strokeWidth = currentPaint.strokeWidth * 3
            }
            DrawMode.ERASER -> {
                currentPaint.alpha = 255
                currentPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                currentPaint.style = Paint.Style.STROKE
                currentPaint.strokeWidth = 30f
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                currentPath = Path()
                currentPath.moveTo(x, y)
                lastX = x
                lastY = y
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                currentPath.quadTo(lastX, lastY, (x + lastX) / 2, (y + lastY) / 2)
                lastX = x
                lastY = y
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP -> {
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
        
        // Dessiner toutes les actions validées
        for (action in actions) {
            canvas.drawPath(action.path, action.paint)
        }
        
        // Dessiner le chemin en cours
        if (!currentPath.isEmpty) {
            canvas.drawPath(currentPath, currentPaint)
        }
    }

    fun undo() {
        if (actions.isNotEmpty()) {
            val action = actions.removeAt(actions.size - 1)
            undoStack.add(action)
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
        undoStack.clear()
        redoStack.clear()
        invalidate()
    }
}
