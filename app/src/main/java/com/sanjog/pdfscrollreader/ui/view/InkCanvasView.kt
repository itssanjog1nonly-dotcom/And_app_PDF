package com.sanjog.pdfscrollreader.ui.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

class InkCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var pageDelegate: PageDelegate? = null
        private set
    var isDebugEnabled = false
    private var _editingEnabled: Boolean = false
    fun isEditingEnabled(): Boolean = _editingEnabled
    fun setEditingEnabled(enabled: Boolean) {
        _editingEnabled = enabled
        if (!enabled) {
            cancelCurrentGesture()
            selectedStrokeIds.clear()
            selectedShapeIds.clear()
            onSelectionChangedListener?.invoke(false)
        }
    }
    var currentTool: ToolType = ToolType.PEN
    var shapeFillAlpha: Int = 128
    var onChangeListener: OnChangeListener? = null
    var onSelectionChangedListener: ((Boolean) -> Unit)? = null
    var onDrawingStateChangedListener: ((Boolean) -> Unit)? = null
    var onHistoryChangedListener: ((Boolean, Boolean) -> Unit)? = null
    var currentPenColor: Int = Color.BLACK
    var currentPenWidth: Float = 8f
    var currentHighlighterColor: Int = Color.parseColor("#FFFF8800")
    var currentHighlighterWidth: Float = 24f
    var currentZoom: Float = 1f
    private var currentEraserMode: EraserMode = EraserMode.AREA
    private val noDrawRegions = mutableListOf<android.graphics.Rect>()

    internal val strokes = mutableListOf<Stroke>()
    internal val shapes = mutableListOf<ShapeAnnotation>()
    internal val selectedStrokeIds = mutableSetOf<String>()
    internal val selectedShapeIds = mutableSetOf<String>()

    internal var shapePreviewRect: RectF? = null
    internal var marqueeRect: RectF? = null
    internal var lassoPath: Path? = null
    internal var activeStroke: Stroke? = null

    private val historyManager = InkHistoryManager(50) { canUndo, canRedo ->
        onHistoryChangedListener?.invoke(canUndo, canRedo)
    }

    private val touchHandler = InkTouchHandler(this)
    private val renderer = InkRenderer(this)
    private val selectionHandler = InkSelectionHandler(this)
    internal val selectionTransform = InkSelectionTransform(this)

    fun addFreeformShapeFromLasso(lassoPoints: List<PointF>, pageIndex: Int) {
        if (lassoPoints.size < 3) return
        pushUndo()
        val delegate = pageDelegate
        
        val normalizedPoints = lassoPoints.map { pt ->
            delegate?.normalizePoint(pageIndex, pt.x, pt.y) ?: pt
        }

        var left = Float.MAX_VALUE
        var top = Float.MAX_VALUE
        var right = Float.MIN_VALUE
        var bottom = Float.MIN_VALUE
        for (pt in normalizedPoints) {
            left = minOf(left, pt.x)
            top = minOf(top, pt.y)
            right = maxOf(right, pt.x)
            bottom = maxOf(bottom, pt.y)
        }

        val shape = ShapeAnnotation(
            id = java.util.UUID.randomUUID().toString(),
            pageIndex = pageIndex,
            shapeType = ShapeType.FREEFORM,
            normLeft = left,
            normTop = top,
            normRight = right,
            normBottom = bottom,
            strokeColor = currentPenColor,
            strokeWidth = currentPenWidth / currentZoom,
            fillColor = currentPenColor,
            fillAlpha = shapeFillAlpha,
            points = normalizedPoints
        )
        shapes.add(shape)
        onChangeListener?.onChange()
        invalidate()
    }

    fun setNoDrawRegions(regions: List<android.graphics.Rect>) {
        if (noDrawRegions == regions) return
        noDrawRegions.clear()
        noDrawRegions.addAll(regions.map { android.graphics.Rect(it) })
        invalidate()
    }
    fun setPageDelegate(delegate: PageDelegate) { pageDelegate = delegate }
    fun setZoom(zoom: Float) {
        if (zoom <= 0f || !zoom.isFinite()) return
        currentZoom = zoom
        // The path caches already compare projected page bounds on every draw.
        if (_editingEnabled || strokes.isNotEmpty() || shapes.isNotEmpty()) invalidate()
    }
    fun cancelCurrentGesture() {
        touchHandler.cancel()
        restoreTool()
        invalidate()
    }
    fun setStrokes(newStrokes: List<Stroke>) {
        strokes.clear()
        strokes.addAll(newStrokes)
        invalidate()
    }

    fun setShapes(newShapes: List<ShapeAnnotation>) {
        shapes.clear()
        shapes.addAll(newShapes)
        invalidate()
    }

    fun getStrokes(): List<Stroke> = strokes.toList()
    fun getShapes(): List<ShapeAnnotation> = shapes.toList()

    fun setPenColor(color: Int) {
        currentPenColor = color
        invalidate()
    }
    fun setHighlighterColor(color: Int) {
        currentHighlighterColor = color
        if (currentTool == ToolType.LASSO_FILL) {
            currentPenColor = color
        }
        invalidate()
    }
    fun setPenWidth(width: Float) {
        currentPenWidth = width
        invalidate()
    }
    fun setHighlighterWidth(width: Float) {
        currentHighlighterWidth = width
        invalidate()
    }
    fun setTool(tool: ToolType) {
        currentTool = tool
        invalidate()
    }
    fun setEraserMode(mode: EraserMode) { currentEraserMode = mode }
    fun getEraserMode(): EraserMode = currentEraserMode

    fun hasSelection(): Boolean = selectedStrokeIds.isNotEmpty() || selectedShapeIds.isNotEmpty()

    fun deleteSelected() { selectionHandler.deleteSelected() }
    fun duplicateSelected() { selectionHandler.duplicateSelected() }
    fun undo() { historyManager.undo(snapshot())?.let(::restoreSnapshot) }
    fun redo() { historyManager.redo(snapshot())?.let(::restoreSnapshot) }
    fun clearAll() {
        if (strokes.isNotEmpty() || shapes.isNotEmpty()) {
            pushUndo()
            strokes.clear()
            shapes.clear()
            selectedStrokeIds.clear()
            selectedShapeIds.clear()
            onChangeListener?.onChange()
            onSelectionChangedListener?.invoke(false)
            invalidate()
        }
    }
    fun captureInitialSelectionState() { selectionHandler.captureInitialState() }
    fun commitSelectionStateChange() { selectionHandler.commitStateChange() }

    fun translateSelection(previousX: Float, previousY: Float, currentX: Float, currentY: Float) {
        selectionTransform.translateSelection(previousX, previousY, currentX, currentY)
        onSelectionChangedListener?.invoke(hasSelection())
    }

    fun resizeSelection(anchor: PointF, previousX: Float, previousY: Float, currentX: Float, currentY: Float) {
        selectionTransform.resizeSelection(anchor, previousX, previousY, currentX, currentY)
        onSelectionChangedListener?.invoke(hasSelection())
    }
    fun liveUpdateSelectedProperties(color: Int? = null, width: Float? = null, alpha: Int? = null) {
        selectionHandler.liveUpdateProperties(color, width, alpha)
    }
    fun updateSelectedProperties(color: Int? = null, width: Float? = null) {
        selectionHandler.captureInitialState()
        selectionHandler.updateProperties(color, width)
    }

    internal fun pushUndo() {
        historyManager.pushUndo(snapshot())
    }

    internal fun pushUndoSnapshot(snapshot: Pair<List<Stroke>, List<ShapeAnnotation>>) {
        historyManager.pushUndo(snapshot)
    }

    private fun notifyHistoryChanged() {
        historyManager.notifyChanged()
    }

    internal fun addActiveStroke(stroke: Stroke) { activeStroke = stroke }
    fun addStroke(stroke: Stroke) {
        pushUndo()
        strokes.add(stroke)
        onChangeListener?.onChange()
        invalidate()
    }
    fun addShape(shape: ShapeAnnotation) {
        pushUndo()
        shapes.add(shape)
        onChangeListener?.onChange()
        invalidate()
    }

    internal fun selectAtPoint(x: Float, y: Float, delegate: PageDelegate?) {
        selectionHandler.selectAtPoint(x, y, delegate)
    }
    internal fun finalizeMarqueeSelection() {
        selectionHandler.finalizeMarqueeSelection()
    }
    internal fun finalizeLassoSelection(points: List<PointF>, pageIndex: Int) {
        selectionHandler.finalizeLassoSelection(points, pageIndex)
    }

    fun getSelectionBounds(): RectF? = selectionHandler.getSelectionBounds()

    fun getSelectionHandle(x: Float, y: Float, padding: Float = 32f): HandleType {
        val bounds = getSelectionBounds() ?: return HandleType.NONE
        val zoomPadding = padding 
        
        if (isNear(x, y, bounds.right, bounds.bottom, zoomPadding)) return HandleType.RESIZE_BR
        if (isNear(x, y, bounds.left, bounds.bottom, zoomPadding)) return HandleType.RESIZE_BL
        if (isNear(x, y, bounds.right, bounds.top, zoomPadding)) return HandleType.RESIZE_TR
        if (isNear(x, y, bounds.left, bounds.top, zoomPadding)) return HandleType.RESIZE_TL
        
        return HandleType.NONE
    }

    private fun isNear(x1: Float, y1: Float, x2: Float, y2: Float, tolerance: Float): Boolean {
        return Math.abs(x1 - x2) <= tolerance && Math.abs(y1 - y2) <= tolerance
    }

    enum class HandleType { NONE, RESIZE_TL, RESIZE_TR, RESIZE_BL, RESIZE_BR }

    internal fun eraseAtPoint(x: Float, y: Float) {
        val tolerance = (24f / currentZoom).coerceAtLeast(12f)
        val delegate = pageDelegate
        val hits = strokes.asReversed().asSequence().filter {
            it.intersects(x, y, tolerance + it.strokeWidth * currentZoom * 0.5f, delegate)
        }
        val shapeHits = shapes.asReversed().asSequence().filter {
            delegate != null && it.intersects(x, y, tolerance, delegate)
        }
        val limit = if (currentEraserMode == EraserMode.STROKE) 1 else Int.MAX_VALUE
        val hitStrokeIds = hits.take(limit).mapTo(mutableSetOf()) { it.id }
        val hitShapeIds = shapeHits.take(limit).mapTo(mutableSetOf()) { it.id }
        if (hitStrokeIds.isEmpty() && hitShapeIds.isEmpty()) return

        pushUndo()
        strokes.removeAll { it.id in hitStrokeIds }
        shapes.removeAll { it.id in hitShapeIds }
        selectedStrokeIds.removeAll(hitStrokeIds)
        selectedShapeIds.removeAll(hitShapeIds)
        onChangeListener?.onChange()
        onSelectionChangedListener?.invoke(hasSelection())
        invalidate()
    }

    fun snapshot(): Pair<List<Stroke>, List<ShapeAnnotation>> {
        return Pair(
            strokes.map { it.deepCopy() },
            shapes.map { it.deepCopy() }
        )
    }

    fun restoreSnapshot(snapshot: Pair<List<Stroke>, List<ShapeAnnotation>>) {
        strokes.clear()
        strokes.addAll(snapshot.first.map { it.deepCopy() })
        shapes.clear()
        shapes.addAll(snapshot.second.map { it.deepCopy() })
        selectedStrokeIds.clear()
        selectedShapeIds.clear()
        onSelectionChangedListener?.invoke(false)
        onChangeListener?.onChange()
        invalidate()
    }

    private fun isPointBlocked(x: Float, y: Float): Boolean {
        return noDrawRegions.any { it.contains(x.toInt(), y.toInt()) }
    }

    private var previousTool: ToolType? = null

    private fun restoreTool() {
        previousTool?.let { currentTool = it }
        previousTool = null
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!_editingEnabled) return false
        if (event.actionMasked == MotionEvent.ACTION_CANCEL) {
            cancelCurrentGesture()
            return true
        }
        val index = (0 until event.pointerCount).firstOrNull {
            val tool = event.getToolType(it)
            tool == MotionEvent.TOOL_TYPE_STYLUS || tool == MotionEvent.TOOL_TYPE_ERASER
        } ?: return false
        val x = event.getX(index)
        val y = event.getY(index)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> if (event.actionIndex == index) {
                if (isPointBlocked(x, y)) return false
                // Keep the chosen tool stable for the whole stroke, including button release.
                if (event.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY != 0 ||
                    event.getToolType(index) == MotionEvent.TOOL_TYPE_ERASER) {
                    previousTool = currentTool
                    currentTool = ToolType.ERASER
                }
                touchHandler.handleDown(x, y)
            }
            MotionEvent.ACTION_MOVE -> if (!isPointBlocked(x, y)) touchHandler.handleMove(x, y)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> if (event.actionIndex == index) {
                if (event.flags and MotionEvent.FLAG_CANCELED != 0) cancelCurrentGesture()
                else touchHandler.handleUp(x, y)
                restoreTool()
            }
        }
        invalidate()
        return true
    }
    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val checkpoint = canvas.save()
        noDrawRegions.forEach { region ->
            canvas.clipOutRect(region)
        }
        renderer.draw(canvas)
        canvas.restoreToCount(checkpoint)
    }
}
