package com.thoughtcanvas.app.engine

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import com.thoughtcanvas.app.model.BrushType
import com.thoughtcanvas.app.model.DrawingTool
import com.thoughtcanvas.app.model.LayerInfo
import com.thoughtcanvas.app.model.PaperTemplate
import com.thoughtcanvas.app.model.ShapeType
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * High-performance double-buffered Android drawing canvas view.
 *
 * Rendering pipeline:
 * - Offscreen ARGB_8888 Bitmap per layer (transparent so Eraser reveals paper/grids cleanly).
 * - Hardware-accelerated screen draw (one bitmap blit per visible layer + live active preview).
 * - Smooth historical MotionEvent sampling with midpoint quadratic Bezier curves.
 * - Multi-touch pinch-to-zoom, pan, 2-finger tap Undo, and 3-finger tap Redo.
 * - Dirty-rectangle Undo/Redo snapshots backed by a single reusable rollback bitmap.
 */
class DrawingCanvasView(context: Context) : View(context) {

    data class LayerBuffer(
        var info: LayerInfo,
        var bitmap: Bitmap,
        var canvas: Canvas
    )

    interface Listener {
        fun onHistoryChanged(canUndo: Boolean, canRedo: Boolean)
        fun onZoomChanged(scale: Float)
        fun onColorPicked(color: Int)
        fun onDrawingStateChanged(isDrawing: Boolean)
        fun onContentModified()
        fun onLayerPreviewInvalidated()
        fun onRequestFloodFill(layerId: String, x: Int, y: Int, color: Int, tolerance: Int)
    }

    var listener: Listener? = null

    // Logical canvas dimensions (matched nicely to phone/tablet aspect ratio on first init).
    var canvasWidth: Int = 1080
        private set
    var canvasHeight: Int = 1600
        private set

    private val layerBuffers = mutableListOf<LayerBuffer>()
    private var activeLayerId: String = "layer_1"
    private var paperColor: Int = Color.WHITE
    private var paperTemplate: PaperTemplate = PaperTemplate.BLANK

    // Active tool configuration
    var activeTool: DrawingTool = DrawingTool.BRUSH
    var brushType: BrushType = BrushType.PEN
    var brushSize: Float = 8f
    var brushOpacity: Float = 1f
    var brushSmoothing: Float = 0.5f
    var eraserSize: Float = 28f
    var fillTolerance: Int = 32
    var shapeType: ShapeType = ShapeType.RECTANGLE
    var shapeFilled: Boolean = false
    var shapeStrokeWidth: Float = 8f
    var selectedColor: Int = 0xFF1F2937.toInt()

    private val undoManager = UndoRedoManager(maxSteps = 40)

    // Viewport transform (canvas space -> screen space)
    private var viewScale: Float = 1f
    private var fitScale: Float = 1f
    private var offsetX: Float = 0f
    private var offsetY: Float = 0f
    private val renderMatrix = Matrix()
    private val canvasRectF = RectF()
    private var isInitializedWithSize = false

    // Reusable drawing objects (zero allocation in onDraw hot path)
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val paperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val frameShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF000000.toInt()
        alpha = 26
        style = Paint.Style.FILL
    }
    private val paperBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x22000000
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }
    private val templatePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val activePath = Path()
    private val previewPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val eraserCursorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        color = 0xCC4B5563.toInt()
        pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
    }
    private val loupeFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val loupeRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 8f
        color = Color.WHITE
    }
    private val loupeOuterBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = 0x55000000
    }
    private val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val tempRectF = RectF()
    private val tempPath = Path()

    // Lazy procedural pencil texture shader for authentic graphite feel
    private val pencilShader: BitmapShader by lazy {
        val size = 64
        val noise = Bitmap.createBitmap(size, size, Bitmap.Config.ALPHA_8)
        val pixels = IntArray(size * size)
        val rng = Random(42)
        for (i in pixels.indices) {
            // Vary grain softly between 45% and 100% opacity
            val a = rng.nextInt(115, 256)
            pixels[i] = Color.argb(a, 0, 0, 0)
        }
        noise.setPixels(pixels, 0, size, 0, 0, size, size)
        BitmapShader(noise, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    // Active stroke state
    private var backupBitmap: Bitmap? = null
    private var backupCanvas: Canvas? = null
    private var isStroking = false
    private var isDrawingLivePath = false
    private var strokeLayerId: String? = null
    private var lastCanvasPoint = PointF2D(0f, 0f)
    private var lastEventTimeMs = 0L
    private var shapeStartPoint = PointF2D(0f, 0f)
    private var shapeCurrentPoint = PointF2D(0f, 0f)
    private var isShaping = false
    private var dirtyLeft = 0f
    private var dirtyTop = 0f
    private var dirtyRight = 0f
    private var dirtyBottom = 0f
    private var hasDirtyBounds = false

    // Cursor / Eyedropper state
    private var isPickingColor = false
    private var pickScreenX = 0f
    private var pickScreenY = 0f
    private var pickedColorPreview = 0xFF1F2937.toInt()
    private var eraserCursorPos: PointF2D? = null

    // Multi-touch gesture state (pan/pinch/2-finger undo/3-finger redo)
    private var isTransforming = false
    private var maxPointerCountInGesture = 0
    private var gestureDownTimeMs = 0L
    private var gestureMovedDistance = 0f
    private var prevFocusX = 0f
    private var prevFocusY = 0f
    private var prevSpan = 0f

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        ensureDefaultLayer()
    }

    private fun ensureDefaultLayer() {
        if (layerBuffers.isEmpty()) {
            val bmp = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
            layerBuffers.add(
                LayerBuffer(
                    info = LayerInfo(id = "layer_1", name = "Layer 1"),
                    bitmap = bmp,
                    canvas = Canvas(bmp)
                )
            )
            activeLayerId = "layer_1"
            ensureBackupBitmap()
        }
    }

    private fun ensureBackupBitmap() {
        val current = backupBitmap
        if (current == null || current.width != canvasWidth || current.height != canvasHeight) {
            current?.recycle()
            val fresh = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
            backupBitmap = fresh
            backupCanvas = Canvas(fresh)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        if (!isInitializedWithSize) {
            isInitializedWithSize = true
            // Keep existing sketch dimensions if already loaded; otherwise fit cleanly to screen.
            fitToScreen(w, h)
        } else {
            recomputeFitScale(w, h)
            clampOffsets()
            invalidate()
        }
    }

    fun getPreferredNewCanvasDimensions(): Pair<Int, Int> {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return 1080 to 1600
        val aspect = w.toFloat() / h.toFloat()
        return if (aspect <= 1f) {
            val cw = 1080
            val ch = (cw / aspect).roundToInt().coerceIn(1080, 2200)
            cw to ch
        } else {
            val ch = 1080
            val cw = (ch * aspect).roundToInt().coerceIn(1080, 2200)
            cw to ch
        }
    }

    fun loadSketch(
        widthPx: Int,
        heightPx: Int,
        paperColorInt: Int,
        template: PaperTemplate,
        layers: List<Pair<LayerInfo, Bitmap?>>,
        selectedLayerId: String
    ) {
        cancelActiveInteraction()
        undoManager.clear()
        layerBuffers.forEach { it.bitmap.recycle() }
        layerBuffers.clear()

        canvasWidth = widthPx.coerceAtLeast(100)
        canvasHeight = heightPx.coerceAtLeast(100)
        paperColor = paperColorInt
        paperTemplate = template

        if (layers.isEmpty()) {
            ensureDefaultLayer()
        } else {
            layers.forEach { (info, loadedBmp) ->
                val target = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
                val targetCanvas = Canvas(target)
                if (loadedBmp != null) {
                    val srcRect = Rect(0, 0, loadedBmp.width, loadedBmp.height)
                    val dstRect = Rect(0, 0, canvasWidth, canvasHeight)
                    targetCanvas.drawBitmap(loadedBmp, srcRect, dstRect, bitmapPaint)
                }
                layerBuffers.add(LayerBuffer(info.copy(), target, targetCanvas))
            }
            activeLayerId = if (layerBuffers.any { it.info.id == selectedLayerId }) {
                selectedLayerId
            } else {
                layerBuffers.last().info.id
            }
        }
        ensureBackupBitmap()
        fitToScreen(width, height)
        listener?.onHistoryChanged(undoManager.canUndo, undoManager.canRedo)
        listener?.onLayerPreviewInvalidated()
        invalidate()
    }

    fun setPaper(color: Int, template: PaperTemplate) {
        paperColor = color
        paperTemplate = template
        invalidate()
    }

    fun syncLayers(layers: List<LayerInfo>, currentActiveLayerId: String) {
        val byId = layerBuffers.associateBy { it.info.id }
        val newList = mutableListOf<LayerBuffer>()
        for (info in layers) {
            val existing = byId[info.id]
            if (existing != null) {
                existing.info = info
                newList.add(existing)
            } else {
                val bmp = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
                newList.add(LayerBuffer(info, bmp, Canvas(bmp)))
            }
        }
        // Recycle removed layer bitmaps
        val keptIds = layers.map { it.id }.toSet()
        for (old in layerBuffers) {
            if (old.info.id !in keptIds) {
                old.bitmap.recycle()
            }
        }
        layerBuffers.clear()
        layerBuffers.addAll(newList)
        activeLayerId = currentActiveLayerId
        invalidate()
    }

    fun mergeLayerDown(layerId: String): Boolean {
        val idx = layerBuffers.indexOfFirst { it.info.id == layerId }
        if (idx <= 0) return false
        val top = layerBuffers[idx]
        val below = layerBuffers[idx - 1]
        captureFullLayerBackup(below)
        val mergePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            alpha = (top.info.opacity.coerceIn(0f, 1f) * 255f).roundToInt()
        }
        if (top.info.isVisible) {
            below.canvas.drawBitmap(top.bitmap, 0f, 0f, mergePaint)
        }
        commitDirtyPatch(below, 0f, 0f, canvasWidth.toFloat(), canvasHeight.toFloat())
        top.bitmap.recycle()
        layerBuffers.removeAt(idx)
        activeLayerId = below.info.id
        listener?.onContentModified()
        listener?.onLayerPreviewInvalidated()
        invalidate()
        return true
    }

    fun clearActiveLayer() {
        val layer = getActiveLayer() ?: return
        captureFullLayerBackup(layer)
        layer.canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        commitDirtyPatch(layer, 0f, 0f, canvasWidth.toFloat(), canvasHeight.toFloat())
        listener?.onContentModified()
        listener?.onLayerPreviewInvalidated()
        invalidate()
    }

    fun applyFloodFillResult(
        layerId: String,
        pixelsAfter: IntArray,
        bounds: FloodFill.FillBounds
    ) {
        if (bounds.changedPixels <= 0) return
        val layer = layerBuffers.firstOrNull { it.info.id == layerId } ?: return
        val w = bounds.width
        val h = bounds.height
        val before = IntArray(w * h)
        layer.bitmap.getPixels(before, 0, w, bounds.minX, bounds.minY, w, h)

        layer.bitmap.setPixels(pixelsAfter, 0, canvasWidth, 0, 0, canvasWidth, canvasHeight)

        val after = IntArray(w * h)
        layer.bitmap.getPixels(after, 0, w, bounds.minX, bounds.minY, w, h)

        undoManager.push(
            HistoryAction.PixelPatch(
                layerId = layer.info.id,
                left = bounds.minX,
                top = bounds.minY,
                width = w,
                height = h,
                beforePixels = before,
                afterPixels = after
            )
        )
        listener?.onHistoryChanged(undoManager.canUndo, undoManager.canRedo)
        listener?.onContentModified()
        listener?.onLayerPreviewInvalidated()
        invalidate()
    }

    fun getLayerBitmapCopy(layerId: String): Bitmap? {
        val layer = layerBuffers.firstOrNull { it.info.id == layerId } ?: return null
        return layer.bitmap.copy(Bitmap.Config.ARGB_8888, false)
    }

    fun getAllLayerCopies(): List<Pair<String, Bitmap>> {
        return layerBuffers.map { it.info.id to it.bitmap.copy(Bitmap.Config.ARGB_8888, false) }
    }

    fun undo() {
        val action = undoManager.popUndo() ?: return
        applyHistoryAction(action, useAfter = false)
        listener?.onHistoryChanged(undoManager.canUndo, undoManager.canRedo)
        listener?.onContentModified()
        listener?.onLayerPreviewInvalidated()
        invalidate()
    }

    fun redo() {
        val action = undoManager.popRedo() ?: return
        applyHistoryAction(action, useAfter = true)
        listener?.onHistoryChanged(undoManager.canUndo, undoManager.canRedo)
        listener?.onContentModified()
        listener?.onLayerPreviewInvalidated()
        invalidate()
    }

    private fun applyHistoryAction(action: HistoryAction, useAfter: Boolean) {
        when (action) {
            is HistoryAction.PixelPatch -> {
                val layer = layerBuffers.firstOrNull { it.info.id == action.layerId } ?: return
                val pixels = if (useAfter) action.afterPixels else action.beforePixels
                layer.bitmap.setPixels(
                    pixels, 0, action.width,
                    action.left, action.top,
                    action.width, action.height
                )
            }
        }
    }

    fun resetZoom() {
        fitToScreen(width, height)
        invalidate()
    }

    private fun recomputeFitScale(viewW: Int, viewH: Int) {
        if (viewW <= 0 || viewH <= 0) return
        val padX = viewW * 0.03f
        val padY = viewH * 0.03f
        val sx = (viewW - padX * 2f) / canvasWidth.toFloat()
        val sy = (viewH - padY * 2f) / canvasHeight.toFloat()
        fitScale = min(sx, sy).coerceAtLeast(0.1f)
    }

    private fun fitToScreen(viewW: Int, viewH: Int) {
        if (viewW <= 0 || viewH <= 0) return
        recomputeFitScale(viewW, viewH)
        viewScale = fitScale
        offsetX = (viewW - canvasWidth * viewScale) * 0.5f
        offsetY = (viewH - canvasHeight * viewScale) * 0.5f
        listener?.onZoomChanged(1f)
    }

    private fun clampOffsets() {
        val scaledW = canvasWidth * viewScale
        val scaledH = canvasHeight * viewScale
        val marginX = width * 0.35f
        val marginY = height * 0.35f
        offsetX = if (scaledW < width) {
            (width - scaledW) * 0.5f
        } else {
            offsetX.coerceIn(width - scaledW - marginX, marginX)
        }
        offsetY = if (scaledH < height) {
            (height - scaledH) * 0.5f
        } else {
            offsetY.coerceIn(height - scaledH - marginY, marginY)
        }
    }

    fun exportCompositeBitmap(includeBackground: Boolean): Bitmap {
        val out = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        if (includeBackground) {
            paperPaint.color = paperColor
            c.drawRect(0f, 0f, canvasWidth.toFloat(), canvasHeight.toFloat(), paperPaint)
            drawPaperTemplate(c, paperTemplate, paperColor)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        for (layer in layerBuffers) {
            if (!layer.info.isVisible) continue
            paint.alpha = (layer.info.opacity.coerceIn(0f, 1f) * 255f).roundToInt()
            c.drawBitmap(layer.bitmap, 0f, 0f, paint)
        }
        return out
    }

    fun renderThumbnail(maxSide: Int = 360): Bitmap {
        val full = exportCompositeBitmap(includeBackground = true)
        val ratio = maxSide.toFloat() / max(full.width, full.height).toFloat()
        if (ratio >= 1f) return full
        val tw = (full.width * ratio).roundToInt().coerceAtLeast(1)
        val th = (full.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(full, tw, th, true)
        full.recycle()
        return scaled
    }

    fun renderLayerThumbnail(layerId: String, maxSide: Int = 96): Bitmap? {
        val layer = layerBuffers.firstOrNull { it.info.id == layerId } ?: return null
        val ratio = maxSide.toFloat() / max(canvasWidth, canvasHeight).toFloat()
        val tw = (canvasWidth * ratio).roundToInt().coerceAtLeast(1)
        val th = (canvasHeight * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(layer.bitmap, tw, th, true)
    }

    private fun getActiveLayer(): LayerBuffer? {
        return layerBuffers.firstOrNull { it.info.id == activeLayerId }
            ?: layerBuffers.lastOrNull()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        renderMatrix.reset()
        renderMatrix.postScale(viewScale, viewScale)
        renderMatrix.postTranslate(offsetX, offsetY)

        canvas.save()
        canvas.concat(renderMatrix)

        canvasRectF.set(0f, 0f, canvasWidth.toFloat(), canvasHeight.toFloat())

        // Soft studio drop shadow under the paper sheet
        canvas.drawRoundRect(
            canvasRectF.left + 6f,
            canvasRectF.top + 10f,
            canvasRectF.right + 6f,
            canvasRectF.bottom + 14f,
            18f, 18f,
            frameShadowPaint
        )

        // Clip drawing neatly to the page bounds
        canvas.save()
        canvas.clipRect(canvasRectF)

        // Paper background + crisp vector template
        paperPaint.color = paperColor
        canvas.drawRect(canvasRectF, paperPaint)
        drawPaperTemplate(canvas, paperTemplate, paperColor)

        // Render layers in order, injecting live brush/shape preview directly above its owning layer
        for (layer in layerBuffers) {
            if (!layer.info.isVisible) continue
            bitmapPaint.alpha = (layer.info.opacity.coerceIn(0f, 1f) * 255f).roundToInt()
            canvas.drawBitmap(layer.bitmap, 0f, 0f, bitmapPaint)

            if (layer.info.id == strokeLayerId) {
                if (isDrawingLivePath && activeTool == DrawingTool.BRUSH) {
                    drawBrushPath(canvas, activePath, brushType, selectedColor, brushSize, brushOpacity)
                } else if (isShaping && activeTool == DrawingTool.SHAPE) {
                    drawShape(
                        canvas,
                        shapeType,
                        shapeStartPoint,
                        shapeCurrentPoint,
                        selectedColor,
                        shapeStrokeWidth,
                        brushOpacity,
                        shapeFilled
                    )
                }
            }
        }

        canvas.restore()

        // Hairline paper frame border
        canvas.drawRect(canvasRectF, paperBorderPaint)

        // Subtle dashed ring cursor when erasing
        eraserCursorPos?.let { pos ->
            canvas.drawCircle(pos.x, pos.y, eraserSize * 0.5f, eraserCursorPaint)
        }

        canvas.restore()

        // Floating eyedropper loupe above the user's finger
        if (isPickingColor) {
            val loupeRadius = 56f
            val loupeCenterX = pickScreenX.coerceIn(loupeRadius + 16f, width - loupeRadius - 16f)
            val loupeCenterY = (pickScreenY - 140f).coerceAtLeast(loupeRadius + 24f)
            loupeFillPaint.color = pickedColorPreview
            canvas.drawCircle(loupeCenterX, loupeCenterY, loupeRadius, loupeFillPaint)
            canvas.drawCircle(loupeCenterX, loupeCenterY, loupeRadius, loupeRingPaint)
            canvas.drawCircle(loupeCenterX, loupeCenterY, loupeRadius + 4f, loupeOuterBorderPaint)
        }
    }

    private fun drawPaperTemplate(canvas: Canvas, template: PaperTemplate, bg: Int) {
        if (template == PaperTemplate.BLANK) return
        val isDarkBg = ColorUtils.isDark(bg)
        templatePaint.color = if (isDarkBg) 0x33FFFFFF else 0x22000000
        val step = 64f
        when (template) {
            PaperTemplate.DOT_GRID -> {
                templatePaint.style = Paint.Style.FILL
                var y = step
                while (y < canvasHeight) {
                    var x = step
                    while (x < canvasWidth) {
                        canvas.drawCircle(x, y, 2.8f, templatePaint)
                        x += step
                    }
                    y += step
                }
            }
            PaperTemplate.SQUARE_GRID -> {
                templatePaint.style = Paint.Style.STROKE
                templatePaint.strokeWidth = 1.6f
                var x = step
                while (x < canvasWidth) {
                    canvas.drawLine(x, 0f, x, canvasHeight.toFloat(), templatePaint)
                    x += step
                }
                var y = step
                while (y < canvasHeight) {
                    canvas.drawLine(0f, y, canvasWidth.toFloat(), y, templatePaint)
                    y += step
                }
            }
            PaperTemplate.RULED -> {
                templatePaint.style = Paint.Style.STROKE
                templatePaint.strokeWidth = 1.8f
                val ruledStep = 76f
                var y = ruledStep * 2f
                while (y < canvasHeight) {
                    canvas.drawLine(0f, y, canvasWidth.toFloat(), y, templatePaint)
                    y += ruledStep
                }
                // Soft vertical margin line
                templatePaint.color = if (isDarkBg) 0x38F87171 else 0x38E11D48
                canvas.drawLine(112f, 0f, 112f, canvasHeight.toFloat(), templatePaint)
            }
            PaperTemplate.BLANK -> Unit
        }
    }

    private fun drawBrushPath(
        canvas: Canvas,
        path: Path,
        type: BrushType,
        color: Int,
        size: Float,
        opacity: Float
    ) {
        val alphaInt = (opacity.coerceIn(0.05f, 1f) * 255f).roundToInt()
        when (type) {
            BrushType.PEN -> {
                previewPaint.reset()
                previewPaint.isAntiAlias = true
                previewPaint.style = Paint.Style.STROKE
                previewPaint.strokeCap = Paint.Cap.ROUND
                previewPaint.strokeJoin = Paint.Join.ROUND
                previewPaint.color = color
                previewPaint.alpha = alphaInt
                previewPaint.strokeWidth = size
                canvas.drawPath(path, previewPaint)
            }
            BrushType.PENCIL -> {
                previewPaint.reset()
                previewPaint.isAntiAlias = true
                previewPaint.style = Paint.Style.STROKE
                previewPaint.strokeCap = Paint.Cap.ROUND
                previewPaint.strokeJoin = Paint.Join.ROUND
                previewPaint.color = color
                previewPaint.alpha = (alphaInt * 0.88f).roundToInt()
                previewPaint.strokeWidth = size
                previewPaint.shader = pencilShader
                canvas.drawPath(path, previewPaint)
                previewPaint.shader = null
            }
            BrushType.MARKER -> {
                previewPaint.reset()
                previewPaint.isAntiAlias = true
                previewPaint.style = Paint.Style.STROKE
                previewPaint.strokeCap = Paint.Cap.SQUARE
                previewPaint.strokeJoin = Paint.Join.ROUND
                previewPaint.color = color
                previewPaint.alpha = (alphaInt * 0.58f).roundToInt().coerceAtLeast(18)
                previewPaint.strokeWidth = size
                canvas.drawPath(path, previewPaint)
            }
            BrushType.AIRBRUSH -> {
                previewPaint.reset()
                previewPaint.isAntiAlias = true
                previewPaint.style = Paint.Style.STROKE
                previewPaint.strokeCap = Paint.Cap.ROUND
                previewPaint.strokeJoin = Paint.Join.ROUND
                previewPaint.color = color
                previewPaint.alpha = (alphaInt * 0.65f).roundToInt().coerceAtLeast(20)
                previewPaint.strokeWidth = size
                previewPaint.maskFilter = BlurMaskFilter(max(4f, size * 0.55f), BlurMaskFilter.Blur.NORMAL)
                canvas.drawPath(path, previewPaint)
                previewPaint.maskFilter = null
            }
            BrushType.NEON -> {
                val glowRadius = max(6f, size * 0.75f)
                // Outer luminous bloom
                previewPaint.reset()
                previewPaint.isAntiAlias = true
                previewPaint.style = Paint.Style.STROKE
                previewPaint.strokeCap = Paint.Cap.ROUND
                previewPaint.strokeJoin = Paint.Join.ROUND
                previewPaint.color = color
                previewPaint.alpha = (alphaInt * 0.78f).roundToInt()
                previewPaint.strokeWidth = size * 1.9f
                previewPaint.maskFilter = BlurMaskFilter(glowRadius, BlurMaskFilter.Blur.NORMAL)
                canvas.drawPath(path, previewPaint)

                // Crisp hot core
                previewPaint.maskFilter = null
                previewPaint.color = ColorUtils.blendOver(ColorUtils.withAlpha(Color.WHITE, 0.78f), color)
                previewPaint.alpha = alphaInt
                previewPaint.strokeWidth = max(2f, size * 0.55f)
                canvas.drawPath(path, previewPaint)
            }
            BrushType.CALLIGRAPHY -> {
                // Calligraphy normally emits variable-width segments live; fallback draws crisp path.
                previewPaint.reset()
                previewPaint.isAntiAlias = true
                previewPaint.style = Paint.Style.STROKE
                previewPaint.strokeCap = Paint.Cap.ROUND
                previewPaint.strokeJoin = Paint.Join.ROUND
                previewPaint.color = color
                previewPaint.alpha = alphaInt
                previewPaint.strokeWidth = size
                canvas.drawPath(path, previewPaint)
            }
        }
    }

    private fun drawShape(
        canvas: Canvas,
        type: ShapeType,
        start: PointF2D,
        end: PointF2D,
        color: Int,
        strokeWidth: Float,
        opacity: Float,
        filled: Boolean
    ) {
        val alphaInt = (opacity.coerceIn(0.05f, 1f) * 255f).roundToInt()
        previewPaint.reset()
        previewPaint.isAntiAlias = true
        previewPaint.color = color
        previewPaint.alpha = alphaInt
        previewPaint.strokeCap = Paint.Cap.ROUND
        previewPaint.strokeJoin = Paint.Join.ROUND
        previewPaint.strokeWidth = strokeWidth
        previewPaint.style = if (filled && type != ShapeType.LINE && type != ShapeType.ARROW) {
            Paint.Style.FILL
        } else {
            Paint.Style.STROKE
        }

        val rect = StrokeGeometry.normalizeRect(start, end)
        tempRectF.set(rect.left, rect.top, rect.right, rect.bottom)

        when (type) {
            ShapeType.LINE -> canvas.drawLine(start.x, start.y, end.x, end.y, previewPaint)
            ShapeType.ARROW -> {
                canvas.drawLine(start.x, start.y, end.x, end.y, previewPaint)
                val (wing1, wing2) = StrokeGeometry.arrowHeadWings(start, end, strokeWidth)
                canvas.drawLine(end.x, end.y, wing1.x, wing1.y, previewPaint)
                canvas.drawLine(end.x, end.y, wing2.x, wing2.y, previewPaint)
            }
            ShapeType.RECTANGLE -> canvas.drawRect(tempRectF, previewPaint)
            ShapeType.ROUNDED_RECT -> {
                val radius = min(rect.width, rect.height) * 0.18f
                canvas.drawRoundRect(tempRectF, radius, radius, previewPaint)
            }
            ShapeType.OVAL -> canvas.drawOval(tempRectF, previewPaint)
            ShapeType.TRIANGLE -> {
                tempPath.reset()
                tempPath.moveTo((rect.left + rect.right) * 0.5f, rect.top)
                tempPath.lineTo(rect.right, rect.bottom)
                tempPath.lineTo(rect.left, rect.bottom)
                tempPath.close()
                canvas.drawPath(tempPath, previewPaint)
            }
        }
    }

    private fun captureFullLayerBackup(layer: LayerBuffer) {
        ensureBackupBitmap()
        val bc = backupCanvas ?: return
        bc.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        bc.drawBitmap(layer.bitmap, 0f, 0f, null)
    }

    private fun restoreBackupToLayer(layerId: String) {
        val layer = layerBuffers.firstOrNull { it.info.id == layerId } ?: return
        val bb = backupBitmap ?: return
        layer.canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        layer.canvas.drawBitmap(bb, 0f, 0f, null)
    }

    private fun resetDirtyBounds(x: Float, y: Float, pad: Float) {
        dirtyLeft = x - pad
        dirtyTop = y - pad
        dirtyRight = x + pad
        dirtyBottom = y + pad
        hasDirtyBounds = true
    }

    private fun expandDirtyBounds(x: Float, y: Float, pad: Float) {
        if (!hasDirtyBounds) {
            resetDirtyBounds(x, y, pad)
            return
        }
        if (x - pad < dirtyLeft) dirtyLeft = x - pad
        if (y - pad < dirtyTop) dirtyTop = y - pad
        if (x + pad > dirtyRight) dirtyRight = x + pad
        if (y + pad > dirtyBottom) dirtyBottom = y + pad
    }

    private fun commitDirtyPatch(layer: LayerBuffer, leftF: Float, topF: Float, rightF: Float, bottomF: Float) {
        val bb = backupBitmap ?: return
        val left = floor(leftF).toInt().coerceIn(0, canvasWidth - 1)
        val top = floor(topF).toInt().coerceIn(0, canvasHeight - 1)
        val right = ceil(rightF).toInt().coerceIn(left + 1, canvasWidth)
        val bottom = ceil(bottomF).toInt().coerceIn(top + 1, canvasHeight)
        val w = right - left
        val h = bottom - top
        if (w <= 0 || h <= 0) return

        val before = IntArray(w * h)
        val after = IntArray(w * h)
        bb.getPixels(before, 0, w, left, top, w, h)
        layer.bitmap.getPixels(after, 0, w, left, top, w, h)

        if (!before.contentEquals(after)) {
            undoManager.push(
                HistoryAction.PixelPatch(
                    layerId = layer.info.id,
                    left = left,
                    top = top,
                    width = w,
                    height = h,
                    beforePixels = before,
                    afterPixels = after
                )
            )
            listener?.onHistoryChanged(undoManager.canUndo, undoManager.canRedo)
            listener?.onContentModified()
            listener?.onLayerPreviewInvalidated()
        }
    }

    private fun cancelActiveInteraction() {
        val targetId = strokeLayerId
        if ((isStroking || isDrawingLivePath || isShaping) && targetId != null) {
            if (activeTool == DrawingTool.ERASER || brushType == BrushType.CALLIGRAPHY) {
                restoreBackupToLayer(targetId)
            }
        }
        isStroking = false
        isDrawingLivePath = false
        isShaping = false
        isPickingColor = false
        strokeLayerId = null
        hasDirtyBounds = false
        eraserCursorPos = null
        activePath.reset()
        listener?.onDrawingStateChanged(false)
    }

    private fun sampleCompositeColor(screenX: Float, screenY: Float): Int {
        val p = StrokeGeometry.screenToCanvas(screenX, screenY, offsetX, offsetY, viewScale)
        val ix = p.x.roundToInt()
        val iy = p.y.roundToInt()
        if (ix !in 0 until canvasWidth || iy !in 0 until canvasHeight) {
            return paperColor
        }
        var result = paperColor
        for (layer in layerBuffers) {
            if (!layer.info.isVisible) continue
            val px = layer.bitmap.getPixel(ix, iy)
            val a = (ColorUtils.alpha(px) * layer.info.opacity.coerceIn(0f, 1f)).roundToInt()
            if (a > 0) {
                result = ColorUtils.blendOver(ColorUtils.argb(a, ColorUtils.red(px), ColorUtils.green(px), ColorUtils.blue(px)), result)
            }
        }
        return result
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val actionMasked = event.actionMasked
        val pointerCount = event.pointerCount

        if (actionMasked == MotionEvent.ACTION_DOWN) {
            maxPointerCountInGesture = 1
            gestureDownTimeMs = SystemClock.uptimeMillis()
            gestureMovedDistance = 0f
            isTransforming = false
        } else if (pointerCount > maxPointerCountInGesture) {
            maxPointerCountInGesture = pointerCount
        }

        // Transition seamlessly into pinch-zoom / pan when a 2nd finger lands.
        if (pointerCount >= 2) {
            if (!isTransforming) {
                // Cancel any stray dot from the first finger before zooming.
                cancelActiveInteraction()
                isTransforming = true
            }
            handleMultiTouch(event)
            return true
        }

        if (isTransforming) {
            if (actionMasked == MotionEvent.ACTION_UP || actionMasked == MotionEvent.ACTION_CANCEL) {
                val elapsed = SystemClock.uptimeMillis() - gestureDownTimeMs
                if (elapsed < 260L && gestureMovedDistance < 28f) {
                    if (maxPointerCountInGesture == 2) {
                        undo()
                    } else if (maxPointerCountInGesture >= 3) {
                        redo()
                    }
                }
                isTransforming = false
            }
            return true
        }

        val activeLayer = getActiveLayer() ?: return true
        val canvasPoint = StrokeGeometry.screenToCanvas(event.x, event.y, offsetX, offsetY, viewScale)

        when (activeTool) {
            DrawingTool.EYEDROPPER -> handleEyedropperTouch(event)
            DrawingTool.PAINT_BUCKET -> handleFillTouch(event, canvasPoint, activeLayer)
            DrawingTool.SHAPE -> handleShapeTouch(event, canvasPoint, activeLayer)
            DrawingTool.ERASER -> handleEraserTouch(event, canvasPoint, activeLayer)
            DrawingTool.BRUSH -> handleBrushTouch(event, canvasPoint, activeLayer)
        }
        return true
    }

    private fun handleMultiTouch(event: MotionEvent) {
        if (event.pointerCount < 2) return
        val x0 = event.getX(0)
        val y0 = event.getY(0)
        val x1 = event.getX(1)
        val y1 = event.getY(1)
        val focusX = (x0 + x1) * 0.5f
        val focusY = (y0 + y1) * 0.5f
        val span = hypot(x1 - x0, y1 - y0).coerceAtLeast(1f)

        if (event.actionMasked == MotionEvent.ACTION_POINTER_DOWN && event.pointerCount == 2) {
            prevFocusX = focusX
            prevFocusY = focusY
            prevSpan = span
            return
        }

        if (event.actionMasked == MotionEvent.ACTION_MOVE && prevSpan > 0f) {
            val scaleFactor = span / prevSpan
            val oldRelative = viewScale / fitScale
            val targetRelative = StrokeGeometry.clampZoom(oldRelative * scaleFactor)
            val newScale = fitScale * targetRelative

            val worldFocusX = (focusX - offsetX) / viewScale
            val worldFocusY = (focusY - offsetY) / viewScale
            val dx = focusX - prevFocusX
            val dy = focusY - prevFocusY

            viewScale = newScale
            offsetX = focusX - worldFocusX * viewScale + dx
            offsetY = focusY - worldFocusY * viewScale + dy
            clampOffsets()

            gestureMovedDistance += hypot(dx, dy) + abs(span - prevSpan)
            prevFocusX = focusX
            prevFocusY = focusY
            prevSpan = span

            listener?.onZoomChanged(targetRelative)
            invalidate()
        }
    }

    private fun handleEyedropperTouch(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                isPickingColor = true
                pickScreenX = event.x
                pickScreenY = event.y
                pickedColorPreview = sampleCompositeColor(event.x, event.y)
                listener?.onDrawingStateChanged(true)
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                pickedColorPreview = sampleCompositeColor(event.x, event.y)
                isPickingColor = false
                listener?.onDrawingStateChanged(false)
                listener?.onColorPicked(pickedColorPreview)
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> {
                isPickingColor = false
                listener?.onDrawingStateChanged(false)
                invalidate()
            }
        }
    }

    private fun handleFillTouch(event: MotionEvent, pt: PointF2D, layer: LayerBuffer) {
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val ix = pt.x.roundToInt()
            val iy = pt.y.roundToInt()
            if (ix in 0 until canvasWidth && iy in 0 until canvasHeight) {
                val fillColor = ColorUtils.withAlpha(selectedColor, brushOpacity)
                listener?.onRequestFloodFill(layer.info.id, ix, iy, fillColor, fillTolerance)
            }
        }
    }

    private fun handleShapeTouch(event: MotionEvent, pt: PointF2D, layer: LayerBuffer) {
        val pad = max(shapeStrokeWidth * 2.5f, 36f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                captureFullLayerBackup(layer)
                strokeLayerId = layer.info.id
                shapeStartPoint = pt
                shapeCurrentPoint = pt
                isShaping = true
                listener?.onDrawingStateChanged(true)
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isShaping) return
                shapeCurrentPoint = pt
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                if (!isShaping) return
                shapeCurrentPoint = pt
                drawShape(
                    layer.canvas,
                    shapeType,
                    shapeStartPoint,
                    shapeCurrentPoint,
                    selectedColor,
                    shapeStrokeWidth,
                    brushOpacity,
                    shapeFilled
                )
                val norm = StrokeGeometry.normalizeRect(shapeStartPoint, shapeCurrentPoint)
                commitDirtyPatch(layer, norm.left - pad, norm.top - pad, norm.right + pad, norm.bottom + pad)
                isShaping = false
                strokeLayerId = null
                listener?.onDrawingStateChanged(false)
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> cancelActiveInteraction()
        }
    }

    private fun handleEraserTouch(event: MotionEvent, pt: PointF2D, layer: LayerBuffer) {
        val pad = eraserSize * 0.75f + 4f
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                captureFullLayerBackup(layer)
                strokeLayerId = layer.info.id
                isStroking = true
                activePath.reset()
                activePath.moveTo(pt.x, pt.y)
                activePath.lineTo(pt.x + 0.01f, pt.y + 0.01f)
                lastCanvasPoint = pt
                resetDirtyBounds(pt.x, pt.y, pad)
                clearPaint.strokeWidth = eraserSize
                layer.canvas.drawPath(activePath, clearPaint)
                eraserCursorPos = pt
                listener?.onDrawingStateChanged(true)
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isStroking) return
                val historySize = event.historySize
                for (h in 0 until historySize) {
                    val hp = StrokeGeometry.screenToCanvas(
                        event.getHistoricalX(h),
                        event.getHistoricalY(h),
                        offsetX, offsetY, viewScale
                    )
                    eraseToPoint(layer, hp, pad)
                }
                eraseToPoint(layer, pt, pad)
                eraserCursorPos = pt
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                if (!isStroking) return
                eraseToPoint(layer, pt, pad)
                if (hasDirtyBounds) {
                    commitDirtyPatch(layer, dirtyLeft, dirtyTop, dirtyRight, dirtyBottom)
                }
                activePath.reset()
                isStroking = false
                strokeLayerId = null
                hasDirtyBounds = false
                eraserCursorPos = null
                listener?.onDrawingStateChanged(false)
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> cancelActiveInteraction()
        }
    }

    private fun eraseToPoint(layer: LayerBuffer, raw: PointF2D, pad: Float) {
        val smooth = StrokeGeometry.smoothPoint(lastCanvasPoint, raw, brushSmoothing * 0.5f)
        val mid = StrokeGeometry.midpoint(lastCanvasPoint, smooth)
        activePath.reset()
        activePath.moveTo(lastCanvasPoint.x, lastCanvasPoint.y)
        activePath.quadTo(lastCanvasPoint.x, lastCanvasPoint.y, mid.x, mid.y)
        activePath.lineTo(smooth.x, smooth.y)
        clearPaint.strokeWidth = eraserSize
        layer.canvas.drawPath(activePath, clearPaint)
        expandDirtyBounds(smooth.x, smooth.y, pad)
        lastCanvasPoint = smooth
    }

    private fun handleBrushTouch(event: MotionEvent, pt: PointF2D, layer: LayerBuffer) {
        val glowPad = when (brushType) {
            BrushType.NEON -> brushSize * 2.4f + 16f
            BrushType.AIRBRUSH -> brushSize * 1.9f + 12f
            BrushType.CALLIGRAPHY -> brushSize * 2.1f + 8f
            else -> brushSize * 0.85f + 6f
        }
        val isStylus = event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                captureFullLayerBackup(layer)
                strokeLayerId = layer.info.id
                isStroking = true
                lastCanvasPoint = pt
                lastEventTimeMs = event.eventTime
                resetDirtyBounds(pt.x, pt.y, glowPad)

                if (brushType == BrushType.CALLIGRAPHY) {
                    isDrawingLivePath = false
                    drawCalligraphySegment(
                        layer,
                        pt,
                        pt,
                        event.eventTime,
                        if (isStylus) event.pressure else 1f
                    )
                } else {
                    isDrawingLivePath = true
                    activePath.reset()
                    activePath.moveTo(pt.x, pt.y)
                    activePath.lineTo(pt.x + 0.01f, pt.y + 0.01f)
                }
                listener?.onDrawingStateChanged(true)
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isStroking) return
                val historySize = event.historySize
                for (h in 0 until historySize) {
                    val hp = StrokeGeometry.screenToCanvas(
                        event.getHistoricalX(h),
                        event.getHistoricalY(h),
                        offsetX, offsetY, viewScale
                    )
                    val hTime = event.getHistoricalEventTime(h)
                    val hPressure = if (isStylus) event.getHistoricalPressure(h) else 1f
                    appendBrushPoint(layer, hp, hTime, hPressure, glowPad)
                }
                appendBrushPoint(layer, pt, event.eventTime, if (isStylus) event.pressure else 1f, glowPad)
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                if (!isStroking) return
                appendBrushPoint(layer, pt, event.eventTime, if (isStylus) event.pressure else 1f, glowPad)
                if (isDrawingLivePath) {
                    drawBrushPath(layer.canvas, activePath, brushType, selectedColor, brushSize, brushOpacity)
                    activePath.reset()
                }
                if (hasDirtyBounds) {
                    commitDirtyPatch(layer, dirtyLeft, dirtyTop, dirtyRight, dirtyBottom)
                }
                isStroking = false
                isDrawingLivePath = false
                strokeLayerId = null
                hasDirtyBounds = false
                listener?.onDrawingStateChanged(false)
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> cancelActiveInteraction()
        }
    }

    private fun appendBrushPoint(
        layer: LayerBuffer,
        raw: PointF2D,
        eventTimeMs: Long,
        pressure: Float,
        pad: Float
    ) {
        val smooth = StrokeGeometry.smoothPoint(lastCanvasPoint, raw, brushSmoothing)
        if (hypot(smooth.x - lastCanvasPoint.x, smooth.y - lastCanvasPoint.y) < 0.75f) return

        if (brushType == BrushType.CALLIGRAPHY) {
            drawCalligraphySegment(layer, lastCanvasPoint, smooth, eventTimeMs, pressure)
        } else {
            val mid = StrokeGeometry.midpoint(lastCanvasPoint, smooth)
            activePath.quadTo(lastCanvasPoint.x, lastCanvasPoint.y, mid.x, mid.y)
        }
        expandDirtyBounds(smooth.x, smooth.y, pad)
        lastCanvasPoint = smooth
        lastEventTimeMs = eventTimeMs
    }

    private fun drawCalligraphySegment(
        layer: LayerBuffer,
        from: PointF2D,
        to: PointF2D,
        eventTimeMs: Long,
        pressure: Float
    ) {
        val dx = to.x - from.x
        val dy = to.y - from.y
        val dt = (eventTimeMs - lastEventTimeMs).coerceAtLeast(1L)
        val width = StrokeGeometry.calligraphyWidth(brushSize, dx, dy, dt, pressure)

        previewPaint.reset()
        previewPaint.isAntiAlias = true
        previewPaint.style = Paint.Style.STROKE
        previewPaint.strokeCap = Paint.Cap.ROUND
        previewPaint.strokeJoin = Paint.Join.ROUND
        previewPaint.color = selectedColor
        previewPaint.alpha = (brushOpacity.coerceIn(0.05f, 1f) * 255f).roundToInt()
        previewPaint.strokeWidth = width
        layer.canvas.drawLine(from.x, from.y, to.x, to.y, previewPaint)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        backupBitmap?.recycle()
        backupBitmap = null
        backupCanvas = null
    }
}
