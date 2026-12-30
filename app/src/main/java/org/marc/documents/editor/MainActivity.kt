package org.marc.documents.editor

import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.SeekBar
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.MaterialToolbar

class MainActivity : AppCompatActivity() {

    private lateinit var drawingView: DrawingView
    private lateinit var propertiesBar: View
    private lateinit var strokeWidthSeekBar: SeekBar
    
    private lateinit var btnPen: ImageButton
    private lateinit var btnHighlighter: ImageButton
    private lateinit var btnEraser: ImageButton
    private lateinit var btnText: ImageButton
    
    private var currentColor = Color.BLACK
    private var currentTool = Tool.PEN
    
    private enum class Tool {
        PEN, HIGHLIGHTER, ERASER, TEXT, NONE
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        initViews()
        setupToolbar()
        setupDrawingTools()
        setupColorPicker()
        setupStrokeWidth()
    }

    private fun initViews() {
        drawingView = findViewById(R.id.drawingView)
        propertiesBar = findViewById(R.id.propertiesBar)
        strokeWidthSeekBar = findViewById(R.id.strokeWidthSeekBar)
        
        btnPen = findViewById(R.id.btnPen)
        btnHighlighter = findViewById(R.id.btnHighlighter)
        btnEraser = findViewById(R.id.btnEraser)
        btnText = findViewById(R.id.btnText)
    }

    private fun setupToolbar() {
        val toolbar = findViewById<MaterialToolbar>(R.id.topAppBar)
        setSupportActionBar(toolbar)
        
        findViewById<ImageButton>(R.id.btnClose).setOnClickListener {
            finish()
        }
        
        findViewById<ImageButton>(R.id.btnUndo).setOnClickListener {
            drawingView.undo()
        }
        
        findViewById<ImageButton>(R.id.btnRedo).setOnClickListener {
            drawingView.redo()
        }
        
        findViewById<ImageButton>(R.id.btnSearch).setOnClickListener {
            // TODO: Implémenter la recherche
        }
        
        findViewById<ImageButton>(R.id.btnMenu).setOnClickListener {
            // TODO: Implémenter le menu
        }
    }

    private fun setupDrawingTools() {
        btnPen.setOnClickListener {
            selectTool(Tool.PEN)
        }
        
        btnHighlighter.setOnClickListener {
            selectTool(Tool.HIGHLIGHTER)
        }
        
        btnEraser.setOnClickListener {
            selectTool(Tool.ERASER)
        }
        
        btnText.setOnClickListener {
            selectTool(Tool.TEXT)
        }
        
        // Stylo actif par défaut
        selectTool(Tool.PEN)
    }

    private fun selectTool(tool: Tool) {
        currentTool = tool
        
        // Réinitialiser les tints
        resetToolIcons()
        
        when (tool) {
            Tool.PEN -> {
                btnPen.setColorFilter(getColor(R.color.toolbar_icon_active))
                drawingView.setDrawMode(DrawMode.PEN)
                showPropertiesBar(true)
            }
            Tool.HIGHLIGHTER -> {
                btnHighlighter.setColorFilter(getColor(R.color.toolbar_icon_active))
                drawingView.setDrawMode(DrawMode.HIGHLIGHTER)
                showPropertiesBar(true)
            }
            Tool.ERASER -> {
                btnEraser.setColorFilter(getColor(R.color.toolbar_icon_active))
                drawingView.setDrawMode(DrawMode.ERASER)
                showPropertiesBar(false)
            }
            Tool.TEXT -> {
                btnText.setColorFilter(getColor(R.color.toolbar_icon_active))
                showPropertiesBar(false)
            }
            Tool.NONE -> {
                showPropertiesBar(false)
            }
        }
    }

    private fun resetToolIcons() {
        val gray = getColor(R.color.toolbar_icon)
        btnPen.setColorFilter(gray)
        btnHighlighter.setColorFilter(gray)
        btnEraser.setColorFilter(gray)
        btnText.setColorFilter(gray)
    }

    private fun showPropertiesBar(show: Boolean) {
        propertiesBar.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun setupColorPicker() {
        findViewById<ImageButton>(R.id.colorBlack).setOnClickListener {
            currentColor = Color.BLACK
            drawingView.setColor(currentColor)
        }
        
        findViewById<ImageButton>(R.id.colorBlue).setOnClickListener {
            currentColor = Color.BLUE
            drawingView.setColor(currentColor)
        }
        
        findViewById<ImageButton>(R.id.colorRed).setOnClickListener {
            currentColor = Color.RED
            drawingView.setColor(currentColor)
        }
        
        findViewById<ImageButton>(R.id.colorYellow).setOnClickListener {
            currentColor = Color.YELLOW
            drawingView.setColor(currentColor)
        }
    }

    private fun setupStrokeWidth() {
        strokeWidthSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val width = 1f + progress * 2f
                drawingView.setStrokeWidth(width)
            }
            
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
    }
}
