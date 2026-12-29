package com.thoughtcanvas.app

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.thoughtcanvas.app.data.SketchRepository
import com.thoughtcanvas.app.engine.DrawingCanvasView
import com.thoughtcanvas.app.engine.FloodFill
import com.thoughtcanvas.app.model.ActiveSheet
import com.thoughtcanvas.app.model.BrushType
import com.thoughtcanvas.app.model.DrawingTool
import com.thoughtcanvas.app.model.DrawingUiState
import com.thoughtcanvas.app.model.LayerInfo
import com.thoughtcanvas.app.model.PaperTemplate
import com.thoughtcanvas.app.model.ShapeType
import com.thoughtcanvas.app.model.SketchMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class DrawingViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SketchRepository(application)

    private val _uiState = MutableStateFlow(
        DrawingUiState(sketchId = repository.newSketchId())
    )
    val uiState: StateFlow<DrawingUiState> = _uiState.asStateFlow()

    private val _layerPreviews = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val layerPreviews: StateFlow<Map<String, Bitmap>> = _layerPreviews.asStateFlow()

    private val _shareIntentEvent = MutableStateFlow<Intent?>(null)
    val shareIntentEvent: StateFlow<Intent?> = _shareIntentEvent.asStateFlow()

    private var canvasViewRef: DrawingCanvasView? = null
    private var sketchCreatedAt: Long = System.currentTimeMillis()
    private var hasUnsavedChanges = false
    private var autoSaveJob: Job? = null
    private var fillJob: Job? = null

    init {
        refreshGallery()
    }

    fun attachCanvasView(view: DrawingCanvasView) {
        canvasViewRef = view
        syncToolStateToView()
        view.setPaper(_uiState.value.paperColor, _uiState.value.paperTemplate)
        view.listener = object : DrawingCanvasView.Listener {
            override fun onHistoryChanged(canUndo: Boolean, canRedo: Boolean) {
                _uiState.update { it.copy(canUndo = canUndo, canRedo = canRedo) }
            }

            override fun onZoomChanged(scale: Float) {
                _uiState.update { it.copy(zoomScale = scale) }
            }

            override fun onColorPicked(color: Int) {
                selectColor(color)
                _uiState.update {
                    it.copy(
                        activeTool = DrawingTool.BRUSH,
                        statusMessage = "Color picked"
                    )
                }
                syncToolStateToView()
            }

            override fun onDrawingStateChanged(isDrawing: Boolean) {
                _uiState.update { it.copy(isDrawing = isDrawing) }
            }

            override fun onContentModified() {
                hasUnsavedChanges = true
                scheduleAutoSave()
            }

            override fun onLayerPreviewInvalidated() {
                refreshLayerPreviews()
            }

            override fun onRequestFloodFill(
                layerId: String,
                x: Int,
                y: Int,
                color: Int,
                tolerance: Int
            ) {
                performFloodFill(layerId, x, y, color, tolerance)
            }
        }
    }

    fun detachCanvasView() {
        canvasViewRef?.listener = null
        canvasViewRef = null
    }

    private fun syncToolStateToView() {
        val s = _uiState.value
        canvasViewRef?.apply {
            activeTool = s.activeTool
            brushType = s.brushType
            brushSize = s.brushSize
            brushOpacity = s.brushOpacity
            brushSmoothing = s.brushSmoothing
            eraserSize = s.eraserSize
            fillTolerance = s.fillTolerance
            shapeType = s.shapeType
            shapeFilled = s.shapeFilled
            shapeStrokeWidth = s.shapeStrokeWidth
            selectedColor = s.selectedColor
        }
    }

    fun selectTool(tool: DrawingTool) {
        _uiState.update { current ->
            val reopenSheet = if (current.activeTool == tool) {
                when (tool) {
                    DrawingTool.BRUSH -> if (current.activeSheet == ActiveSheet.BRUSH) ActiveSheet.NONE else ActiveSheet.BRUSH
                    DrawingTool.ERASER -> if (current.activeSheet == ActiveSheet.ERASER) ActiveSheet.NONE else ActiveSheet.ERASER
                    DrawingTool.PAINT_BUCKET -> if (current.activeSheet == ActiveSheet.FILL) ActiveSheet.NONE else ActiveSheet.FILL
                    DrawingTool.SHAPE -> if (current.activeSheet == ActiveSheet.SHAPES) ActiveSheet.NONE else ActiveSheet.SHAPES
                    DrawingTool.EYEDROPPER -> ActiveSheet.NONE
                }
            } else {
                ActiveSheet.NONE
            }
            current.copy(activeTool = tool, activeSheet = reopenSheet)
        }
        syncToolStateToView()
    }

    fun openSheet(sheet: ActiveSheet) {
        if (sheet == ActiveSheet.LAYERS) {
            refreshLayerPreviews()
        }
        _uiState.update {
            it.copy(activeSheet = if (it.activeSheet == sheet) ActiveSheet.NONE else sheet)
        }
    }

    fun dismissSheet() {
        _uiState.update { it.copy(activeSheet = ActiveSheet.NONE) }
    }

    fun selectBrush(brushType: BrushType) {
        _uiState.update {
            it.copy(
                activeTool = DrawingTool.BRUSH,
                brushType = brushType,
                brushSize = brushType.defaultSize,
                brushOpacity = brushType.defaultOpacity
            )
        }
        syncToolStateToView()
    }

    fun updateActiveSize(newSize: Float) {
        val clamped = newSize.coerceIn(1f, 140f)
        _uiState.update {
            when (it.activeTool) {
                DrawingTool.ERASER -> it.copy(eraserSize = clamped)
                DrawingTool.SHAPE -> it.copy(shapeStrokeWidth = clamped.coerceIn(1f, 64f))
                else -> it.copy(brushSize = clamped)
            }
        }
        syncToolStateToView()
    }

    fun setBrushSize(size: Float) {
        _uiState.update { it.copy(brushSize = size.coerceIn(1f, 140f)) }
        syncToolStateToView()
    }

    fun setBrushOpacity(opacity: Float) {
        _uiState.update { it.copy(brushOpacity = opacity.coerceIn(0.05f, 1f)) }
        syncToolStateToView()
    }

    fun setBrushSmoothing(smoothing: Float) {
        _uiState.update { it.copy(brushSmoothing = smoothing.coerceIn(0f, 1f)) }
        syncToolStateToView()
    }

    fun setEraserSize(size: Float) {
        _uiState.update { it.copy(eraserSize = size.coerceIn(4f, 140f)) }
        syncToolStateToView()
    }

    fun setFillTolerance(tolerance: Int) {
        _uiState.update { it.copy(fillTolerance = tolerance.coerceIn(0, 120)) }
        syncToolStateToView()
    }

    fun selectShape(shapeType: ShapeType) {
        _uiState.update { it.copy(activeTool = DrawingTool.SHAPE, shapeType = shapeType) }
        syncToolStateToView()
    }

    fun setShapeFilled(filled: Boolean) {
        _uiState.update { it.copy(shapeFilled = filled) }
        syncToolStateToView()
    }

    fun setShapeStrokeWidth(width: Float) {
        _uiState.update { it.copy(shapeStrokeWidth = width.coerceIn(1f, 64f)) }
        syncToolStateToView()
    }

    fun toggleQuickSizeBar() {
        _uiState.update { it.copy(showQuickSizeBar = !it.showQuickSizeBar) }
    }

    fun selectColor(color: Int) {
        _uiState.update { state ->
            val updatedRecent = buildList {
                add(color)
                addAll(state.recentColors.filterNot { it == color })
            }.take(8)
            state.copy(selectedColor = color, recentColors = updatedRecent)
        }
        syncToolStateToView()
    }

    fun setPaper(color: Int? = null, template: PaperTemplate? = null) {
        _uiState.update {
            it.copy(
                paperColor = color ?: it.paperColor,
                paperTemplate = template ?: it.paperTemplate
            )
        }
        val s = _uiState.value
        canvasViewRef?.setPaper(s.paperColor, s.paperTemplate)
        hasUnsavedChanges = true
        scheduleAutoSave()
    }

    fun undo() {
        canvasViewRef?.undo()
    }

    fun redo() {
        canvasViewRef?.redo()
    }

    fun resetZoom() {
        canvasViewRef?.resetZoom()
    }

    fun clearActiveLayer() {
        canvasViewRef?.clearActiveLayer()
        dismissSheet()
        showStatus("Layer cleared — tap Undo to restore")
    }

    fun addLayer() {
        val current = _uiState.value
        if (current.layers.size >= 4) {
            showStatus("Maximum 4 layers to keep drawing smooth")
            return
        }
        val newId = "layer_${UUID.randomUUID().toString().take(8)}"
        val newLayer = LayerInfo(id = newId, name = "Layer ${current.layers.size + 1}")
        val updated = current.layers + newLayer
        _uiState.update { it.copy(layers = updated, activeLayerId = newId) }
        canvasViewRef?.syncLayers(updated, newId)
        refreshLayerPreviews()
        hasUnsavedChanges = true
        scheduleAutoSave()
    }

    fun selectLayer(layerId: String) {
        val current = _uiState.value
        if (current.layers.none { it.id == layerId }) return
        _uiState.update { it.copy(activeLayerId = layerId) }
        canvasViewRef?.syncLayers(current.layers, layerId)
    }

    fun toggleLayerVisibility(layerId: String) {
        val updated = _uiState.value.layers.map {
            if (it.id == layerId) it.copy(isVisible = !it.isVisible) else it
        }
        _uiState.update { it.copy(layers = updated) }
        canvasViewRef?.syncLayers(updated, _uiState.value.activeLayerId)
        hasUnsavedChanges = true
        scheduleAutoSave()
    }

    fun updateLayerOpacity(layerId: String, opacity: Float) {
        val clamped = opacity.coerceIn(0.05f, 1f)
        val updated = _uiState.value.layers.map {
            if (it.id == layerId) it.copy(opacity = clamped) else it
        }
        _uiState.update { it.copy(layers = updated) }
        canvasViewRef?.syncLayers(updated, _uiState.value.activeLayerId)
        hasUnsavedChanges = true
        scheduleAutoSave()
    }

    fun deleteLayer(layerId: String) {
        val current = _uiState.value
        if (current.layers.size <= 1) {
            clearActiveLayer()
            return
        }
        val updated = current.layers.filterNot { it.id == layerId }
        val newActive = if (current.activeLayerId == layerId) updated.last().id else current.activeLayerId
        _uiState.update { it.copy(layers = updated, activeLayerId = newActive) }
        canvasViewRef?.syncLayers(updated, newActive)
        refreshLayerPreviews()
        hasUnsavedChanges = true
        scheduleAutoSave()
    }

    fun mergeLayerDown(layerId: String) {
        val current = _uiState.value
        val idx = current.layers.indexOfFirst { it.id == layerId }
        if (idx <= 0) return
        val merged = canvasViewRef?.mergeLayerDown(layerId) ?: false
        if (merged) {
            val belowId = current.layers[idx - 1].id
            val updated = current.layers.filterNot { it.id == layerId }
            _uiState.update { it.copy(layers = updated, activeLayerId = belowId) }
            refreshLayerPreviews()
            hasUnsavedChanges = true
            scheduleAutoSave()
            showStatus("Merged layer down")
        }
    }

    private fun refreshLayerPreviews() {
        val view = canvasViewRef ?: return
        val layers = _uiState.value.layers
        val map = buildMap {
            for (l in layers) {
                view.renderLayerThumbnail(l.id)?.let { put(l.id, it) }
            }
        }
        _layerPreviews.value = map
    }

    private fun performFloodFill(
        layerId: String,
        x: Int,
        y: Int,
        color: Int,
        tolerance: Int
    ) {
        if (fillJob?.isActive == true) return
        val view = canvasViewRef ?: return
        val copy = view.getLayerBitmapCopy(layerId) ?: return
        val w = copy.width
        val h = copy.height

        _uiState.update { it.copy(isBusy = true) }
        fillJob = viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                val pixels = IntArray(w * h)
                copy.getPixels(pixels, 0, w, 0, 0, w, h)
                copy.recycle()
                val bounds = FloodFill.fill(pixels, w, h, x, y, color, tolerance)
                pixels to bounds
            }
            _uiState.update { it.copy(isBusy = false) }
            if (result.second.changedPixels > 0) {
                canvasViewRef?.applyFloodFillResult(layerId, result.first, result.second)
            }
        }
    }

    private fun scheduleAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(1500L)
            saveCurrentSketchNow()
        }
    }

    fun saveCurrentSketchNow() {
        val view = canvasViewRef ?: return
        if (!hasUnsavedChanges) return
        hasUnsavedChanges = false

        val s = _uiState.value
        val now = System.currentTimeMillis()
        val meta = SketchMeta(
            id = s.sketchId,
            title = s.sketchTitle,
            createdAt = sketchCreatedAt,
            updatedAt = now,
            width = view.canvasWidth,
            height = view.canvasHeight,
            paperColor = s.paperColor,
            paperTemplate = s.paperTemplate,
            layers = s.layers,
            activeLayerId = s.activeLayerId,
            thumbnailPath = ""
        )
        val layerCopies = view.getAllLayerCopies()
        val thumb = view.renderThumbnail()
        viewModelScope.launch {
            repository.saveSketch(meta, layerCopies, thumb)
            refreshGallery()
        }
    }

    fun refreshGallery() {
        viewModelScope.launch {
            val list = repository.listSketches()
            _uiState.update { it.copy(savedSketches = list) }
        }
    }

    fun openGallery() {
        saveCurrentSketchNow()
        refreshGallery()
        _uiState.update { it.copy(showGallery = true, activeSheet = ActiveSheet.NONE) }
    }

    fun closeGallery() {
        _uiState.update { it.copy(showGallery = false) }
    }

    fun createNewSketch(
        paperColor: Int = 0xFFFFFFFF.toInt(),
        template: PaperTemplate = PaperTemplate.BLANK
    ) {
        saveCurrentSketchNow()
        val view = canvasViewRef
        val (w, h) = view?.getPreferredNewCanvasDimensions() ?: (1080 to 1600)
        val newId = repository.newSketchId()
        val initialLayer = LayerInfo(id = "layer_1", name = "Layer 1")
        sketchCreatedAt = System.currentTimeMillis()
        hasUnsavedChanges = false

        _uiState.update {
            it.copy(
                sketchId = newId,
                sketchTitle = "Untitled Thought",
                paperColor = paperColor,
                paperTemplate = template,
                layers = listOf(initialLayer),
                activeLayerId = initialLayer.id,
                canUndo = false,
                canRedo = false,
                showGallery = false,
                activeSheet = ActiveSheet.NONE,
                zoomScale = 1f
            )
        }
        view?.loadSketch(
            widthPx = w,
            heightPx = h,
            paperColorInt = paperColor,
            template = template,
            layers = listOf(initialLayer to null),
            selectedLayerId = initialLayer.id
        )
    }

    fun openSketch(meta: SketchMeta) {
        saveCurrentSketchNow()
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            val loaded = repository.loadLayerBitmaps(meta)
            sketchCreatedAt = meta.createdAt
            hasUnsavedChanges = false
            _uiState.update {
                it.copy(
                    sketchId = meta.id,
                    sketchTitle = meta.title,
                    paperColor = meta.paperColor,
                    paperTemplate = meta.paperTemplate,
                    layers = meta.layers,
                    activeLayerId = meta.activeLayerId,
                    showGallery = false,
                    activeSheet = ActiveSheet.NONE,
                    isBusy = false
                )
            }
            canvasViewRef?.loadSketch(
                widthPx = meta.width,
                heightPx = meta.height,
                paperColorInt = meta.paperColor,
                template = meta.paperTemplate,
                layers = loaded,
                selectedLayerId = meta.activeLayerId
            )
            // Recycle source copies decoded from disk (canvas drew them into its own buffers)
            loaded.forEach { it.second?.recycle() }
        }
    }

    fun renameCurrentSketch(newTitle: String) {
        val clean = newTitle.trim().ifEmpty { "Untitled Thought" }
        _uiState.update { it.copy(sketchTitle = clean) }
        hasUnsavedChanges = true
        scheduleAutoSave()
    }

    fun renameSavedSketch(sketchId: String, newTitle: String) {
        viewModelScope.launch {
            repository.renameSketch(sketchId, newTitle)
            if (_uiState.value.sketchId == sketchId) {
                _uiState.update { it.copy(sketchTitle = newTitle.trim().ifEmpty { "Untitled Thought" }) }
            }
            refreshGallery()
        }
    }

    fun deleteSavedSketch(sketchId: String) {
        viewModelScope.launch {
            repository.deleteSketch(sketchId)
            refreshGallery()
            if (_uiState.value.sketchId == sketchId) {
                createNewSketch()
            }
        }
    }

    fun exportToGallery(includeBackground: Boolean) {
        val view = canvasViewRef ?: return
        val bitmap = view.exportCompositeBitmap(includeBackground)
        val title = _uiState.value.sketchTitle
        _uiState.update { it.copy(isBusy = true, activeSheet = ActiveSheet.NONE) }
        viewModelScope.launch {
            val result = repository.saveToGallery(bitmap, title)
            _uiState.update { it.copy(isBusy = false) }
            if (result.isSuccess) {
                showStatus("Saved PNG to Pictures/ThoughtCanvas")
            } else {
                showStatus("Could not save image: ${result.exceptionOrNull()?.localizedMessage ?: "error"}")
            }
        }
    }

    fun shareCurrentSketch(includeBackground: Boolean = true) {
        val view = canvasViewRef ?: return
        val bitmap = view.exportCompositeBitmap(includeBackground)
        val title = _uiState.value.sketchTitle
        _uiState.update { it.copy(isBusy = true, activeSheet = ActiveSheet.NONE) }
        viewModelScope.launch {
            val result = repository.prepareShareIntent(bitmap, title)
            _uiState.update { it.copy(isBusy = false) }
            result.onSuccess { intent ->
                _shareIntentEvent.value = intent
            }.onFailure { err ->
                showStatus("Could not share: ${err.localizedMessage ?: "error"}")
            }
        }
    }

    fun consumeShareIntent() {
        _shareIntentEvent.value = null
    }

    fun showStatus(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null) }
    }
}
