package com.thoughtcanvas.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.Interests
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thoughtcanvas.app.engine.ColorUtils
import com.thoughtcanvas.app.model.DrawingTool
import com.thoughtcanvas.app.model.DrawingUiState
import kotlin.math.roundToInt

@Composable
fun BottomToolDock(
    state: DrawingUiState,
    onToolClick: (DrawingTool) -> Unit,
    onColorClick: () -> Unit,
    onSizeChange: (Float) -> Unit,
    onOpenOpacitySheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Quick live brush/eraser/shape size strip right above the dock
        AnimatedVisibility(
            visible = state.showQuickSizeBar &&
                state.activeTool != DrawingTool.PAINT_BUCKET &&
                state.activeTool != DrawingTool.EYEDROPPER,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 }
        ) {
            QuickSizeStrip(
                sizePx = state.activeSize,
                maxRange = if (state.activeTool == DrawingTool.SHAPE) 64f else 120f,
                opacity = state.brushOpacity,
                isEraser = state.activeTool == DrawingTool.ERASER,
                selectedColor = state.selectedColor,
                onSizeChange = onSizeChange,
                onOpacityChipClick = onOpenOpacitySheet
            )
        }

        // Main compact floating tool dock
        Surface(
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockToolItem(
                    icon = Icons.Rounded.Brush,
                    label = if (state.activeTool == DrawingTool.BRUSH) state.brushType.label else "Brush",
                    selected = state.activeTool == DrawingTool.BRUSH,
                    onClick = { onToolClick(DrawingTool.BRUSH) }
                )
                DockToolItem(
                    icon = Icons.Rounded.AutoFixHigh,
                    label = "Eraser",
                    selected = state.activeTool == DrawingTool.ERASER,
                    onClick = { onToolClick(DrawingTool.ERASER) }
                )
                DockToolItem(
                    icon = Icons.Rounded.FormatColorFill,
                    label = "Fill",
                    selected = state.activeTool == DrawingTool.PAINT_BUCKET,
                    onClick = { onToolClick(DrawingTool.PAINT_BUCKET) }
                )
                DockToolItem(
                    icon = Icons.Rounded.Interests,
                    label = "Shapes",
                    selected = state.activeTool == DrawingTool.SHAPE,
                    onClick = { onToolClick(DrawingTool.SHAPE) }
                )
                DockToolItem(
                    icon = Icons.Rounded.Colorize,
                    label = "Pick",
                    selected = state.activeTool == DrawingTool.EYEDROPPER,
                    onClick = { onToolClick(DrawingTool.EYEDROPPER) }
                )

                // Active color swatch dot
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onColorClick)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val ringColor = if (ColorUtils.isDark(state.selectedColor)) {
                        MaterialTheme.colorScheme.outline
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .background(Color(state.selectedColor), CircleShape)
                            .border(2.5.dp, ringColor, CircleShape)
                    )
                    Text(
                        text = "Color",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun DockToolItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        Color.Transparent
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(bgColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            modifier = Modifier.size(22.dp),
            tint = contentColor
        )
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1
        )
    }
}

@Composable
private fun QuickSizeStrip(
    sizePx: Float,
    maxRange: Float,
    opacity: Float,
    isEraser: Boolean,
    selectedColor: Int,
    onSizeChange: (Float) -> Unit,
    onOpacityChipClick: () -> Unit
) {
    Surface(
        modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Live proportional brush/eraser size preview circle
            Box(
                modifier = Modifier.size(28.dp),
                contentAlignment = Alignment.Center
            ) {
                val previewDp = (sizePx / maxRange * 22f).coerceIn(4f, 24f).dp
                if (isEraser) {
                    Box(
                        modifier = Modifier
                            .size(previewDp)
                            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                            .border(1.5.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(previewDp)
                            .background(
                                Color(selectedColor).copy(alpha = opacity.coerceIn(0.2f, 1f)),
                                CircleShape
                            )
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    )
                }
            }

            Slider(
                value = sizePx.coerceIn(1f, maxRange),
                onValueChange = onSizeChange,
                valueRange = if (isEraser) 4f..maxRange else 1f..maxRange,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary
                )
            )

            Text(
                text = "${sizePx.roundToInt()}px",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.widthIn(min = 34.dp)
            )

            if (!isEraser) {
                Surface(
                    onClick = onOpacityChipClick,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "${(opacity * 100f).roundToInt()}%",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
