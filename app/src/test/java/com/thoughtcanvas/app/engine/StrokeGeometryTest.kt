package com.thoughtcanvas.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StrokeGeometryTest {

    @Test
    fun screenCanvasTransformRoundTrip() {
        val screen = StrokeGeometry.canvasToScreen(120f, 340f, offsetX = 48f, offsetY = -32f, scale = 2.5f)
        val back = StrokeGeometry.screenToCanvas(screen.x, screen.y, offsetX = 48f, offsetY = -32f, scale = 2.5f)
        assertEquals(120f, back.x, 0.001f)
        assertEquals(340f, back.y, 0.001f)
    }

    @Test
    fun clampZoomBoundsValues() {
        assertEquals(StrokeGeometry.MIN_ZOOM, StrokeGeometry.clampZoom(0.1f), 0.0001f)
        assertEquals(StrokeGeometry.MAX_ZOOM, StrokeGeometry.clampZoom(12.0f), 0.0001f)
        assertEquals(2.0f, StrokeGeometry.clampZoom(2.0f), 0.0001f)
    }

    @Test
    fun arrowHeadWingsAreSymmetricBehindTip() {
        val start = PointF2D(0f, 0f)
        val end = PointF2D(100f, 0f)
        val (w1, w2) = StrokeGeometry.arrowHeadWings(start, end, strokeWidth = 8f)
        assertTrue(w1.x < end.x)
        assertTrue(w2.x < end.x)
        assertEquals(w1.x, w2.x, 0.01f)
        assertEquals(-w1.y, w2.y, 0.01f)
    }

    @Test
    fun calligraphyWidthScalesWithSpeedAndRespectsBounds() {
        val slow = StrokeGeometry.calligraphyWidth(baseWidth = 14f, dx = 0f, dy = 10f, dtMs = 40L, pressure = 1f)
        val fast = StrokeGeometry.calligraphyWidth(baseWidth = 14f, dx = 80f, dy = 0f, dtMs = 10L, pressure = 1f)
        assertTrue("Slow vertical stroke should be thicker than fast horizontal", slow > fast)
        assertTrue(fast >= 1.5f)
    }

    @Test
    fun normalizeRectHandlesReverseDrag() {
        val rect = StrokeGeometry.normalizeRect(PointF2D(90f, 120f), PointF2D(20f, 30f))
        assertEquals(20f, rect.left, 0.001f)
        assertEquals(30f, rect.top, 0.001f)
        assertEquals(90f, rect.right, 0.001f)
        assertEquals(120f, rect.bottom, 0.001f)
    }
}
