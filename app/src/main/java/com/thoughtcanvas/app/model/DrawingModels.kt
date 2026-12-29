package com.thoughtcanvas.app.model

enum class DrawingTool(val label: String) {
    BRUSH("Brush"),
    ERASER("Eraser"),
    PAINT_BUCKET("Fill"),
    SHAPE("Shapes"),
    EYEDROPPER("Pick")
}

enum class BrushType(
    val label: String,
    val subtitle: String,
    val defaultSize: Float,
    val defaultOpacity: Float
) {
    PEN("Pen", "Smooth ink", 8f, 1f),
    PENCIL("Pencil", "Soft graphite", 6f, 0.85f),
    MARKER("Marker", "Translucent tip", 26f, 0.55f),
    AIRBRUSH("Airbrush", "Soft glow spray", 38f, 0.45f),
    CALLIGRAPHY("Calligraphy", "Dynamic thick-thin", 14f, 1f),
    NEON("Neon", "Glowing light line", 14f, 1f)
}

enum class ShapeType(val label: String) {
    LINE("Line"),
    ARROW("Arrow"),
    RECTANGLE("Rect"),
    ROUNDED_RECT("Rounded"),
    OVAL("Circle"),
    TRIANGLE("Triangle")
}

enum class PaperTemplate(val label: String) {
    BLANK("Blank"),
    DOT_GRID("Dots"),
    SQUARE_GRID("Grid"),
    RULED("Ruled")
}

enum class ActiveSheet {
    NONE,
    BRUSH,
    ERASER,
    FILL,
    SHAPES,
    COLOR,
    LAYERS,
    CANVAS
}

data class LayerInfo(
    val id: String,
    val name: String,
    val isVisible: Boolean = true,
    val opacity: Float = 1f
)

data class SketchMeta(
    val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val width: Int,
    val height: Int,
    val paperColor: Int,
    val paperTemplate: PaperTemplate,
    val layers: List<LayerInfo>,
    val activeLayerId: String,
    val thumbnailPath: String
)

data class ColorPalette(
    val name: String,
    val colors: List<Int>
)

data class DrawingUiState(
    val sketchId: String = "",
    val sketchTitle: String = "Untitled Thought",
    val activeTool: DrawingTool = DrawingTool.BRUSH,
    val brushType: BrushType = BrushType.PEN,
    val brushSize: Float = 8f,
    val brushOpacity: Float = 1f,
    val brushSmoothing: Float = 0.5f,
    val eraserSize: Float = 28f,
    val fillTolerance: Int = 32,
    val shapeType: ShapeType = ShapeType.RECTANGLE,
    val shapeFilled: Boolean = false,
    val shapeStrokeWidth: Float = 8f,
    val selectedColor: Int = 0xFF1F2937.toInt(),
    val recentColors: List<Int> = listOf(
        0xFF1F2937.toInt(),
        0xFF2563EB.toInt(),
        0xFFE11D48.toInt(),
        0xFF16A34A.toInt(),
        0xFFF59E0B.toInt(),
        0xFF7C3AED.toInt()
    ),
    val paperColor: Int = 0xFFFFFFFF.toInt(),
    val paperTemplate: PaperTemplate = PaperTemplate.BLANK,
    val layers: List<LayerInfo> = listOf(LayerInfo(id = "layer_1", name = "Layer 1")),
    val activeLayerId: String = "layer_1",
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val zoomScale: Float = 1f,
    val isDrawing: Boolean = false,
    val showQuickSizeBar: Boolean = true,
    val activeSheet: ActiveSheet = ActiveSheet.NONE,
    val showGallery: Boolean = false,
    val savedSketches: List<SketchMeta> = emptyList(),
    val isBusy: Boolean = false,
    val statusMessage: String? = null
) {
    val activeSize: Float
        get() = when (activeTool) {
            DrawingTool.ERASER -> eraserSize
            DrawingTool.SHAPE -> shapeStrokeWidth
            else -> brushSize
        }
}
