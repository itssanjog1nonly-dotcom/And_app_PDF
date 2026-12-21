package com.sanjog.pdfscrollreader.ui.fragment.pdfviewer

import android.content.Context
import android.graphics.Color
import android.view.View
import android.widget.EditText
import android.widget.SeekBar
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.sanjog.pdfscrollreader.R
import com.sanjog.pdfscrollreader.databinding.FragmentPdfViewerBinding
import com.sanjog.pdfscrollreader.ui.view.ToolType

/** Applies tool presets and groups live slider changes into one undoable selection edit. */
internal class AnnotationToolSettings(private val binding: FragmentPdfViewerBinding) {
    private val context = binding.root.context
    private val ink = binding.inkCanvasView
    private val currentTool get() = ink.currentTool
    private data class ToolSettings(var color: Int, var width: Float)

    private val toolSettings = mutableMapOf(
        ToolType.PEN to ToolSettings(Color.parseColor("#008B8B"), 8f),
        ToolType.HIGHLIGHTER to ToolSettings(Color.parseColor("#FFFF8800"), 24f),
        ToolType.RECT to ToolSettings(Color.parseColor("#008B8B"), 8f),
        ToolType.ELLIPSE to ToolSettings(Color.parseColor("#008B8B"), 8f),
        ToolType.LASSO_FILL to ToolSettings(Color.parseColor("#008B8B"), 8f)
    )

    private var lastCustomColor: Int = Color.GRAY

    private val colorButtons: Map<View, Int> = mapOf(
            binding.btnColorDarkCyan to ContextCompat.getColor(context, R.color.ann_dark_cyan),
            binding.btnColorOliveDark to ContextCompat.getColor(context, R.color.ann_olive_dark),
            binding.btnColorMaroon to ContextCompat.getColor(context, R.color.ann_maroon),
            binding.btnColorWhite to ContextCompat.getColor(context, R.color.ann_white),
            binding.btnColorBlack to ContextCompat.getColor(context, R.color.ann_black)
        )
    init {
        loadToolSettings()
        colorButtons.forEach { (btn, color) -> btn.setOnClickListener { updateCurrentToolColor(color) } }
        binding.btnColorCustom.setOnClickListener { showColorPickerDialog() }
        bindSlider(binding.seekbarPenWidth, binding.tvPenWidthValue)
        bindSlider(binding.seekbarHighlighterWidth, binding.tvHighlighterWidthValue)
        bindSlider(binding.seekbarFillAlpha, null)
    }

    fun setActiveTool(tool: ToolType) {
        ink.setTool(tool)
        toolSettings[tool]?.let { settings ->
            if (tool == ToolType.HIGHLIGHTER) {
                binding.inkCanvasView.apply { setHighlighterColor(settings.color); setHighlighterWidth(settings.width) }
                binding.seekbarHighlighterWidth.progress = settings.width.toInt()
                binding.tvHighlighterWidthValue.setText(settings.width.toInt().toString())
            } else {
                binding.inkCanvasView.apply { setPenColor(settings.color); setPenWidth(settings.width) }
                binding.seekbarPenWidth.progress = settings.width.toInt()
                binding.tvPenWidthValue.setText(settings.width.toInt().toString())
            }
            updateColorSwatchSelection(settings.color)
        }

        val isShape = tool in listOf(ToolType.RECT, ToolType.ELLIPSE, ToolType.LASSO_FILL)
        binding.layoutFillAlpha.visibility = if (isShape) View.VISIBLE else View.GONE
        if (isShape) {
            binding.seekbarFillAlpha.progress = binding.inkCanvasView.shapeFillAlpha
            binding.tvFillAlphaValue.text = "${(binding.inkCanvasView.shapeFillAlpha * 100 / 255)}%"
        }
    }


    private fun bindSlider(bar: SeekBar, field: EditText?) {
        var dragging = false
        var changed = false

        fun applyValue(value: Int) {
            val isFill = bar === binding.seekbarFillAlpha
            val isHighlighter = bar === binding.seekbarHighlighterWidth
            val applies = if (isFill) true else (currentTool == ToolType.HIGHLIGHTER) == isHighlighter
            if (applies && ink.hasSelection() && !changed) {
                ink.captureInitialSelectionState()
                changed = true
            }
            if (isFill) {
                ink.shapeFillAlpha = value
                binding.tvFillAlphaValue.text = "${value * 100 / 255}%"
                if (changed) ink.liveUpdateSelectedProperties(alpha = value)
            } else {
                field?.setText(value.toString())
                val tool = when {
                    isHighlighter -> ToolType.HIGHLIGHTER
                    currentTool in toolSettings && currentTool != ToolType.HIGHLIGHTER -> currentTool
                    else -> ToolType.PEN
                }
                toolSettings.getValue(tool).width = value.toFloat()
                if (isHighlighter) ink.setHighlighterWidth(value.toFloat()) else ink.setPenWidth(value.toFloat())
                // The toolbar uses screen pixels; stored ink widths are in PDF points.
                if (changed) ink.liveUpdateSelectedProperties(width = value / ink.currentZoom)
            }
        }

        fun finish() {
            if (changed) ink.commitSelectionStateChange()
            changed = false
            saveToolSettings()
        }

        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                applyValue(progress)
                if (!dragging) finish()
            }
            override fun onStartTrackingTouch(s: SeekBar) { dragging = true }
            override fun onStopTrackingTouch(s: SeekBar) {
                dragging = false
                finish()
            }
        })
        field?.setOnEditorActionListener { v, _, _ ->
            bar.progress = v.text.toString().toIntOrNull()?.coerceIn(bar.min, bar.max) ?: bar.progress
            applyValue(bar.progress)
            finish()
            false
        }
    }

    private fun updateCurrentToolColor(color: Int) {
        val tool = currentTool
        val settings = toolSettings[tool] ?: ToolSettings(color, 8f).also { toolSettings[tool] = it }
        settings.color = color
        if (tool == ToolType.HIGHLIGHTER) binding.inkCanvasView.setHighlighterColor(color) else binding.inkCanvasView.setPenColor(color)
        if (ink.hasSelection()) ink.updateSelectedProperties(color, null)
        updateColorSwatchSelection(color)
        saveToolSettings()
    }

    private fun updateColorSwatchSelection(selectedColor: Int) {
        colorButtons.forEach { (btn, color) ->
            btn.setBackgroundResource(if (color == selectedColor) R.drawable.bg_color_swatch_selected else R.drawable.bg_color_swatch_unselected)
            btn.backgroundTintList = android.content.res.ColorStateList.valueOf(color)
        }
        val isCustomSelected = !colorButtons.values.contains(selectedColor)
        binding.btnColorCustom.setBackgroundResource(if (isCustomSelected) R.drawable.bg_color_swatch_selected else R.drawable.bg_color_swatch_unselected)
        if (isCustomSelected) {
            binding.btnColorCustom.backgroundTintList = android.content.res.ColorStateList.valueOf(selectedColor)
            binding.btnColorCustom.setImageResource(0)
        } else {
            binding.btnColorCustom.backgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#424242"))
            binding.btnColorCustom.setImageResource(android.R.drawable.ic_menu_gallery)
        }
    }

    private fun showColorPickerDialog() {
        val colors = intArrayOf(Color.BLACK, Color.DKGRAY, Color.GRAY, Color.LTGRAY, Color.WHITE, Color.RED, Color.parseColor("#FF5722"), Color.parseColor("#FF9800"), Color.parseColor("#FFC107"), Color.YELLOW, Color.parseColor("#CDDC39"), Color.GREEN, Color.parseColor("#4CAF50"), Color.parseColor("#009688"), Color.CYAN, Color.parseColor("#00BCD4"), Color.parseColor("#03A9F4"), Color.BLUE, Color.parseColor("#3F51B5"), Color.parseColor("#673AB7"), Color.parseColor("#9C27B0"), Color.parseColor("#E91E63"), Color.MAGENTA)
        val gridLayout = android.widget.GridLayout(context).apply { columnCount = 5; setPadding(16, 16, 16, 16) }
        val dialog = AlertDialog.Builder(context).setTitle("Choose Color").setView(gridLayout).setNegativeButton("Cancel", null).create()
        colors.forEach { color ->
            gridLayout.addView(View(context).apply {
                layoutParams = android.widget.GridLayout.LayoutParams().apply { width = 120; height = 120; setMargins(12, 12, 12, 12) }
                setBackgroundResource(R.drawable.bg_color_swatch_unselected)
                backgroundTintList = android.content.res.ColorStateList.valueOf(color)
                setOnClickListener { lastCustomColor = color; updateCurrentToolColor(color); dialog.dismiss() }
            })
        }
        dialog.show()
    }

    private fun saveToolSettings() {
        val prefs = context.getSharedPreferences("PdfToolSettings", Context.MODE_PRIVATE)
        val editor = prefs.edit()

        toolSettings.forEach { (tool, settings) ->
            editor.putInt("${tool.name}_color", settings.color)
            editor.putFloat("${tool.name}_width", settings.width)
        }
        editor.putInt("last_custom_color", lastCustomColor)
        editor.apply()
    }

    private fun loadToolSettings() {
        val prefs = context.getSharedPreferences("PdfToolSettings", Context.MODE_PRIVATE)

        toolSettings.forEach { (tool, settings) ->
            settings.color = prefs.getInt("${tool.name}_color", settings.color)
            settings.width = prefs.getFloat("${tool.name}_width", settings.width)
        }
        lastCustomColor = prefs.getInt("last_custom_color", Color.GRAY)
    }


}
