package com.thoughtcanvas.app.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class FloodFillTest {

    @Test
    fun fillsEnclosedBoxWithoutLeakingOutside() {
        val w = 10
        val h = 10
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF000000.toInt()
        val blue = 0xFF2563EB.toInt()
        val pixels = IntArray(w * h) { white }

        // Draw a closed black border at rows/cols 2..7
        for (i in 2..7) {
            pixels[2 * w + i] = black
            pixels[7 * w + i] = black
            pixels[i * w + 2] = black
            pixels[i * w + 7] = black
        }

        val bounds = FloodFill.fill(pixels, w, h, startX = 4, startY = 4, replacementColor = blue, tolerance = 0)

        // Interior is 4x4 (rows/cols 3..6)
        assertEquals(16, bounds.changedPixels)
        assertEquals(3, bounds.minX)
        assertEquals(3, bounds.minY)
        assertEquals(6, bounds.maxX)
        assertEquals(6, bounds.maxY)
        // Corner outside remains white
        assertEquals(white, pixels[0])
        // Border remains black
        assertEquals(black, pixels[2 * w + 4])
        // Inside is blue
        assertEquals(blue, pixels[4 * w + 4])
    }

    @Test
    fun fillsSlightlyVariedAntiAliasedColorsWithinTolerance() {
        val w = 5
        val h = 1
        val pixels = intArrayOf(
            0xFF101010.toInt(),
            0xFF161616.toInt(),
            0xFF1C1C1C.toInt(),
            0xFFFFFFFF.toInt(),
            0xFF101010.toInt()
        )
        val red = 0xFFFF0000.toInt()
        val bounds = FloodFill.fill(pixels, w, h, 0, 0, red, tolerance = 30)
        assertEquals(3, bounds.changedPixels)
        assertEquals(red, pixels[0])
        assertEquals(red, pixels[1])
        assertEquals(red, pixels[2])
        assertEquals(0xFFFFFFFF.toInt(), pixels[3])
        assertEquals(0xFF101010.toInt(), pixels[4])
    }

    @Test
    fun transparentRegionDoesNotSpillIntoOpaqueInk() {
        val w = 5
        val h = 3
        val transparent = 0x00000000
        val ink = 0xFF000000.toInt()
        val yellow = 0xFFF59E0B.toInt()
        val pixels = IntArray(w * h) { transparent }
        // Vertical opaque ink divider at x=2
        for (y in 0 until h) {
            pixels[y * w + 2] = ink
        }
        val bounds = FloodFill.fill(pixels, w, h, 0, 0, yellow, tolerance = 32)
        assertEquals(6, bounds.changedPixels)
        assertEquals(yellow, pixels[0])
        assertEquals(yellow, pixels[1])
        assertEquals(ink, pixels[2])
        assertEquals(transparent, pixels[3])
    }

    @Test
    fun sameColorOrOutOfBoundsIsSafeNoOp() {
        val pixels = IntArray(9) { 0xFF112233.toInt() }
        assertEquals(0, FloodFill.fill(pixels, 3, 3, 1, 1, 0xFF112233.toInt(), 10).changedPixels)
        assertEquals(0, FloodFill.fill(pixels, 3, 3, -1, 0, 0xFFFFFFFF.toInt(), 10).changedPixels)
        assertEquals(0, FloodFill.fill(pixels, 3, 3, 3, 3, 0xFFFFFFFF.toInt(), 10).changedPixels)
    }
}
