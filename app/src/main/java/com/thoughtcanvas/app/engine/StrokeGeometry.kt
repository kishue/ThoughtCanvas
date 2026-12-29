package com.thoughtcanvas.app.engine

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class PointF2D(val x: Float, val y: Float)

data class RectBounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/**
 * Pure Kotlin geometry helpers for smooth strokes, calligraphy dynamics,
 * arrow heads, shape normalization, and canvas viewport transforms.
 */
object StrokeGeometry {

    const val MIN_ZOOM = 0.5f
    const val MAX_ZOOM = 5.0f

    fun clampZoom(scale: Float): Float = scale.coerceIn(MIN_ZOOM, MAX_ZOOM)

    fun midpoint(a: PointF2D, b: PointF2D): PointF2D =
        PointF2D((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f)

    /**
     * Smooths a new raw sample against the previous point according to [smoothing] (0..1).
     * At 0.0 the point is unfiltered; higher values gently damp finger jitter.
     */
    fun smoothPoint(previous: PointF2D, current: PointF2D, smoothing: Float): PointF2D {
        val t = (1f - smoothing.coerceIn(0f, 0.85f) * 0.65f)
        return PointF2D(
            previous.x + (current.x - previous.x) * t,
            previous.y + (current.y - previous.y) * t
        )
    }

    /**
     * Computes dynamic calligraphy stroke width from movement speed and stroke direction.
     * Fast horizontal strokes narrow slightly; slow or vertical strokes swell organically.
     */
    fun calligraphyWidth(
        baseWidth: Float,
        dx: Float,
        dy: Float,
        dtMs: Long,
        pressure: Float
    ): Float {
        val distance = hypot(dx, dy)
        val velocity = if (dtMs > 0) distance / dtMs else 0.5f
        val speedFactor = (1.15f - velocity * 0.22f).coerceIn(0.45f, 1.25f)
        val angleFactor = if (distance > 0.001f) {
            val strokeAngle = atan2(dy, dx)
            // Classic nib held at ~35 degrees
            val diff = sin(strokeAngle - 0.61f)
            0.6f + 0.65f * kotlin.math.abs(diff)
        } else {
            1f
        }
        val pressureFactor = pressure.coerceIn(0.35f, 1.35f)
        return (baseWidth * speedFactor * angleFactor * pressureFactor)
            .coerceIn(max(1.5f, baseWidth * 0.25f), baseWidth * 1.9f)
    }

    /**
     * Returns the two wing endpoints forming a clean arrow head at [end] pointing from [start].
     */
    fun arrowHeadWings(
        start: PointF2D,
        end: PointF2D,
        strokeWidth: Float
    ): Pair<PointF2D, PointF2D> {
        val angle = atan2(end.y - start.y, end.x - start.x)
        val headLength = max(18f, strokeWidth * 3.8f)
        val spread = 0.52f // ~30 degrees each side
        val wing1 = PointF2D(
            end.x - headLength * cos(angle - spread),
            end.y - headLength * sin(angle - spread)
        )
        val wing2 = PointF2D(
            end.x - headLength * cos(angle + spread),
            end.y - headLength * sin(angle + spread)
        )
        return wing1 to wing2
    }

    fun normalizeRect(start: PointF2D, end: PointF2D): RectBounds = RectBounds(
        left = min(start.x, end.x),
        top = min(start.y, end.y),
        right = max(start.x, end.x),
        bottom = max(start.y, end.y)
    )

    fun screenToCanvas(
        screenX: Float,
        screenY: Float,
        offsetX: Float,
        offsetY: Float,
        scale: Float
    ): PointF2D {
        val safeScale = if (scale == 0f) 1f else scale
        return PointF2D((screenX - offsetX) / safeScale, (screenY - offsetY) / safeScale)
    }

    fun canvasToScreen(
        canvasX: Float,
        canvasY: Float,
        offsetX: Float,
        offsetY: Float,
        scale: Float
    ): PointF2D = PointF2D(canvasX * scale + offsetX, canvasY * scale + offsetY)
}
