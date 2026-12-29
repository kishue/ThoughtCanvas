package com.thoughtcanvas.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChangeHistory
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RoundedCorner
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.thoughtcanvas.app.engine.ColorUtils
import com.thoughtcanvas.app.model.BrushType
import com.thoughtcanvas.app.model.DrawingUiState
import com.thoughtcanvas.app.model.LayerInfo
import com.thoughtcanvas.app.model.PaperTemplate
import com.thoughtcanvas.app.model.ShapeType
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrushStudioSheet(
    state: DrawingUiState,
    onSelectBrush: (BrushType) -> Unit,
    onSizeChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onSmoothingChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(text = "Brushes", style = MaterialTheme.typography.titleLarge)

            // Live brush stroke preview strip
            LiveStrokePreview(
                brushType = state.brushType,
                color = state.selectedColor,
                size = state.brushSize,
                opacity = state.brushOpacity,
                isDarkPaper = ColorUtils.isDark(state.paperColor)
            )

            // Brush selector grid (2 columns × 3 rows)
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.height(210.dp)
            ) {
                items(BrushType.entries) { brush ->
                    val selected = brush == state.brushType
                    Surface(
                        onClick = { onSelectBrush(brush) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        },
                        border = if (selected) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = brush.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = brush.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            LabeledSlider(
                label = "Size",
                valueText = "${state.brushSize.roundToInt()} px",
                value = state.brushSize,
                valueRange = 1f..120f,
                onValueChange = onSizeChange
            )
            LabeledSlider(
                label = "Opacity",
                valueText = "${(state.brushOpacity * 100f).roundToInt()}%",
                value = state.brushOpacity,
                valueRange = 0.05f..1f,
                onValueChange = onOpacityChange
            )
            LabeledSlider(
                label = "Smoothing",
                valueText = "${(state.brushSmoothing * 100f).roundToInt()}%",
                value = state.brushSmoothing,
                valueRange = 0f..1f,
                onValueChange = onSmoothingChange
            )
        }
    }
}

@Composable
private fun LiveStrokePreview(
    brushType: BrushType,
    color: Int,
    size: Float,
    opacity: Float,
    isDarkPaper: Boolean
) {
    val bg = if (isDarkPaper || brushType == BrushType.NEON) Color(0xFF151821) else Color(0xFFF9F8F4)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp),
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp)) {
            val w = this.size.width
            val h = this.size.height
            val path = Path().apply {
                moveTo(0f, h * 0.65f)
                cubicTo(w * 0.25f, h * 0.05f, w * 0.55f, h * 1.05f, w, h * 0.32f)
            }
            val displayWidth = size.coerceIn(2f, 44f)
            val tint = Color(color)
            when (brushType) {
                BrushType.NEON -> {
                    drawPath(
                        path = path,
                        color = tint.copy(alpha = opacity * 0.32f),
                        style = Stroke(width = displayWidth * 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = path,
                        color = tint.copy(alpha = opacity * 0.65f),
                        style = Stroke(width = displayWidth * 1.35f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = path,
                        color = Color.White.copy(alpha = opacity),
                        style = Stroke(width = (displayWidth * 0.45f).coerceAtLeast(2f), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
                BrushType.AIRBRUSH -> {
                    drawPath(
                        path = path,
                        color = tint.copy(alpha = opacity * 0.22f),
                        style = Stroke(width = displayWidth * 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = path,
                        color = tint.copy(alpha = opacity * 0.45f),
                        style = Stroke(width = displayWidth * 0.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
                BrushType.MARKER -> {
                    drawPath(
                        path = path,
                        color = tint.copy(alpha = opacity * 0.55f),
                        style = Stroke(width = displayWidth, cap = StrokeCap.Square, join = StrokeJoin.Round)
                    )
                }
                BrushType.PENCIL -> {
                    drawPath(
                        path = path,
                        color = tint.copy(alpha = opacity * 0.72f),
                        style = Stroke(width = displayWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
                else -> {
                    drawPath(
                        path = path,
                        color = tint.copy(alpha = opacity),
                        style = Stroke(width = displayWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EraserSheet(
    eraserSize: Float,
    onSizeChange: (Float) -> Unit,
    onClearLayer: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Eraser", style = MaterialTheme.typography.titleLarge)
            Text(
                "Erases ink cleanly without harming your paper color or grid.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LabeledSlider(
                label = "Eraser Size",
                valueText = "${eraserSize.roundToInt()} px",
                value = eraserSize,
                valueRange = 4f..140f,
                onValueChange = onSizeChange
            )
            OutlinedButton(
                onClick = onClearLayer,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Clear Active Layer")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FillSheet(
    tolerance: Int,
    opacity: Float,
    onToleranceChange: (Int) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Paint Bucket (Fill)", style = MaterialTheme.typography.titleLarge)
            Text(
                "Tap anywhere inside a closed drawing or empty space to flood it with your chosen color.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LabeledSlider(
                label = "Edge Tolerance",
                valueText = tolerance.toString(),
                value = tolerance.toFloat(),
                valueRange = 0f..120f,
                onValueChange = { onToleranceChange(it.roundToInt()) }
            )
            LabeledSlider(
                label = "Fill Opacity",
                valueText = "${(opacity * 100f).roundToInt()}%",
                value = opacity,
                valueRange = 0.05f..1f,
                onValueChange = onOpacityChange
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShapesSheet(
    selectedShape: ShapeType,
    filled: Boolean,
    strokeWidth: Float,
    onSelectShape: (ShapeType) -> Unit,
    onFilledChange: (Boolean) -> Unit,
    onStrokeWidthChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Shapes & Diagrams", style = MaterialTheme.typography.titleLarge)
            Text(
                "Drag on the canvas to draw neat lines, arrows, and boxes for your ideas.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.height(150.dp)
            ) {
                items(ShapeType.entries) { shape ->
                    val selected = shape == selectedShape
                    Surface(
                        onClick = { onSelectShape(shape) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        },
                        border = if (selected) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else null
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = shapeIcon(shape),
                                contentDescription = shape.label,
                                tint = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = shape.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            if (selectedShape != ShapeType.LINE && selectedShape != ShapeType.ARROW) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Fill Inside", style = MaterialTheme.typography.labelLarge)
                    Switch(checked = filled, onCheckedChange = onFilledChange)
                }
            }

            LabeledSlider(
                label = "Line Thickness",
                valueText = "${strokeWidth.roundToInt()} px",
                value = strokeWidth,
                valueRange = 1f..64f,
                onValueChange = onStrokeWidthChange
            )
        }
    }
}

private fun shapeIcon(shape: ShapeType): ImageVector = when (shape) {
    ShapeType.LINE -> Icons.Rounded.HorizontalRule
    ShapeType.ARROW -> Icons.AutoMirrored.Rounded.ArrowForward
    ShapeType.RECTANGLE -> Icons.Rounded.CropSquare
    ShapeType.ROUNDED_RECT -> Icons.Rounded.RoundedCorner
    ShapeType.OVAL -> Icons.Rounded.RadioButtonUnchecked
    ShapeType.TRIANGLE -> Icons.Rounded.ChangeHistory
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColorStudioSheet(
    selectedColor: Int,
    recentColors: List<Int>,
    opacity: Float,
    onColorSelected: (Int) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val initialHsv = remember(selectedColor) { ColorUtils.toHsv(selectedColor) }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember { mutableFloatStateOf(initialHsv[1]) }
    var value by remember { mutableFloatStateOf(initialHsv[2]) }
    var hexInput by remember { mutableStateOf(ColorUtils.toHex(selectedColor)) }
    var activePaletteIdx by remember { mutableIntStateOf(0) }

    LaunchedEffect(selectedColor) {
        hexInput = ColorUtils.toHex(selectedColor)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header: preview swatch + Hex input
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color(selectedColor), RoundedCornerShape(14.dp))
                        .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                )
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { text ->
                        hexInput = text.take(7)
                        ColorUtils.parseHex(text)?.let { parsed ->
                            val hsv = ColorUtils.toHsv(parsed)
                            hue = hsv[0]; sat = hsv[1]; value = hsv[2]
                            onColorSelected(parsed)
                        }
                    },
                    label = { Text("Hex Color") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = onDismiss) {
                    Text("Done")
                }
            }

            // Recent colors strip
            if (recentColors.isNotEmpty()) {
                Text("Recent", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(recentColors) { c ->
                        ColorDot(
                            color = c,
                            selected = c == selectedColor,
                            onClick = {
                                val hsv = ColorUtils.toHsv(c)
                                hue = hsv[0]; sat = hsv[1]; value = hsv[2]
                                onColorSelected(c)
                            }
                        )
                    }
                }
            }

            // 2D Saturation / Value picker box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(155.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                    .pointerInput(hue) {
                        detectTapGestures { offset ->
                            sat = (offset.x / size.width).coerceIn(0f, 1f)
                            value = (1f - offset.y / size.height).coerceIn(0f, 1f)
                            onColorSelected(ColorUtils.fromHsv(hue, sat, value))
                        }
                    }
                    .pointerInput(hue) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            sat = (change.position.x / size.width).coerceIn(0f, 1f)
                            value = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                            onColorSelected(ColorUtils.fromHsv(hue, sat, value))
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val pureHue = Color(ColorUtils.fromHsv(hue, 1f, 1f))
                    drawRect(
                        brush = Brush.horizontalGradient(listOf(Color.White, pureHue))
                    )
                    drawRect(
                        brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black))
                    )
                    val cx = sat * size.width
                    val cy = (1f - value) * size.height
                    drawCircle(
                        color = Color.White,
                        radius = 12.dp.toPx(),
                        center = Offset(cx, cy),
                        style = Stroke(width = 3.dp.toPx())
                    )
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.35f),
                        radius = 14.dp.toPx(),
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
            }

            // Rainbow Hue Slider
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            hue = (offset.x / size.width * 360f).coerceIn(0f, 360f)
                            onColorSelected(ColorUtils.fromHsv(hue, sat, value))
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            hue = (change.position.x / size.width * 360f).coerceIn(0f, 360f)
                            onColorSelected(ColorUtils.fromHsv(hue, sat, value))
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val spectrum = (0..6).map { i -> Color(ColorUtils.fromHsv(i * 60f, 1f, 1f)) }
                    drawRoundRect(
                        brush = Brush.horizontalGradient(spectrum),
                        cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                    )
                    val thumbX = (hue / 360f) * size.width
                    drawCircle(
                        color = Color.White,
                        radius = 11.dp.toPx(),
                        center = Offset(thumbX.coerceIn(11.dp.toPx(), size.width - 11.dp.toPx()), size.height / 2f),
                        style = Stroke(width = 3.dp.toPx())
                    )
                }
            }

            LabeledSlider(
                label = "Opacity",
                valueText = "${(opacity * 100f).roundToInt()}%",
                value = opacity,
                valueRange = 0.05f..1f,
                onValueChange = onOpacityChange
            )

            // Curated palettes
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ColorUtils.palettes.indices.toList()) { idx ->
                    FilterChip(
                        selected = idx == activePaletteIdx,
                        onClick = { activePaletteIdx = idx },
                        label = { Text(ColorUtils.palettes[idx].name) }
                    )
                }
            }

            val currentPalette = ColorUtils.palettes[activePaletteIdx]
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                currentPalette.colors.chunked(6).forEach { rowColors ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        rowColors.forEach { swatch ->
                            ColorDot(
                                color = swatch,
                                selected = swatch == selectedColor,
                                onClick = {
                                    val hsv = ColorUtils.toHsv(swatch)
                                    hue = hsv[0]; sat = hsv[1]; value = hsv[2]
                                    onColorSelected(swatch)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorDot(color: Int, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color(color))
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                },
                shape = CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Selected",
                modifier = Modifier.size(18.dp),
                tint = if (ColorUtils.isDark(color)) Color.White else Color.Black
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayersSheet(
    layers: List<LayerInfo>,
    activeLayerId: String,
    previews: Map<String, Bitmap>,
    onSelectLayer: (String) -> Unit,
    onAddLayer: () -> Unit,
    onToggleVisibility: (String) -> Unit,
    onOpacityChange: (String, Float) -> Unit,
    onMergeDown: (String) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Layers", style = MaterialTheme.typography.titleLarge)
                Button(onClick = onAddLayer, enabled = layers.size < 4) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add")
                }
            }

            // Show top layer first for intuitive visual stacking
            layers.asReversed().forEachIndexed { revIdx, layer ->
                val actualIdx = layers.lastIndex - revIdx
                val selected = layer.id == activeLayerId
                Surface(
                    onClick = { onSelectLayer(layer.id) },
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    },
                    border = if (selected) {
                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                    } else null
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                            ) {
                                previews[layer.id]?.let { bmp ->
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = layer.name,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(layer.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${(layer.opacity * 100f).roundToInt()}% opacity",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onToggleVisibility(layer.id) }) {
                                Icon(
                                    imageVector = if (layer.isVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                    contentDescription = "Toggle visibility"
                                )
                            }
                            if (actualIdx > 0) {
                                IconButton(onClick = { onMergeDown(layer.id) }) {
                                    Icon(Icons.Rounded.MergeType, contentDescription = "Merge down")
                                }
                            }
                            IconButton(onClick = { onDeleteLayer(layer.id) }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = if (layers.size > 1) "Delete layer" else "Clear layer"
                                )
                            }
                        }

                        if (selected) {
                            Slider(
                                value = layer.opacity,
                                onValueChange = { onOpacityChange(layer.id, it) },
                                valueRange = 0.05f..1f
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CanvasSettingsSheet(
    state: DrawingUiState,
    onRenameTitle: (String) -> Unit,
    onSelectPaper: (Int?, PaperTemplate?) -> Unit,
    onExportPng: (Boolean) -> Unit,
    onShare: () -> Unit,
    onClearLayer: () -> Unit,
    onNewSketch: () -> Unit,
    onDismiss: () -> Unit
) {
    var titleDraft by remember(state.sketchTitle) { mutableStateOf(state.sketchTitle) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Canvas & Export", style = MaterialTheme.typography.titleLarge)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = titleDraft,
                    onValueChange = { titleDraft = it.take(40) },
                    label = { Text("Sketch Title") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { onRenameTitle(titleDraft) }) {
                    Text("Save")
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Paper Style", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PaperTemplate.entries) { tmpl ->
                        FilterChip(
                            selected = tmpl == state.paperTemplate,
                            onClick = { onSelectPaper(null, tmpl) },
                            label = { Text(tmpl.label) }
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Paper Color", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ColorUtils.paperPresets.forEach { preset ->
                        ColorDot(
                            color = preset,
                            selected = preset == state.paperColor,
                            onClick = { onSelectPaper(preset, null) }
                        )
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onExportPng(true) },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save PNG")
                }
                OutlinedButton(
                    onClick = onShare,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }
            }

            OutlinedButton(
                onClick = { onExportPng(false) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Transparent PNG (Ink Only)")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onNewSketch,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Canvas")
                }
                OutlinedButton(
                    onClick = onClearLayer,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Clear Layer")
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Quick Gestures",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        "• Pinch with 2 fingers to zoom & pan\n• Tap with 2 fingers to Undo\n• Tap with 3 fingers to Redo",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(
                valueText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = valueRange)
    }
}
