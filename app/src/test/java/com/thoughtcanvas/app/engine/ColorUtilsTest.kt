package com.thoughtcanvas.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorUtilsTest {

    @Test
    fun hexRoundTripAndShorthand() {
        assertEquals("#2563EB", ColorUtils.toHex(0xFF2563EB.toInt()))
        assertEquals(0xFF2563EB.toInt(), ColorUtils.parseHex("#2563eb"))
        assertEquals(0xFFFF00AA.toInt(), ColorUtils.parseHex("f0a"))
        assertEquals(0x80112233.toInt(), ColorUtils.parseHex("#80112233"))
        assertNull(ColorUtils.parseHex("not-a-color"))
    }

    @Test
    fun hsvRoundTripPreservesPrimaryAndSecondaryColors() {
        val samples = listOf(
            0xFFFF0000.toInt(),
            0xFF00FF00.toInt(),
            0xFF0000FF.toInt(),
            0xFF2563EB.toInt(),
            0xFFF59E0B.toInt(),
            0xFF9333EA.toInt(),
            0xFF1F2937.toInt()
        )
        for (color in samples) {
            val hsv = ColorUtils.toHsv(color)
            val back = ColorUtils.fromHsv(hsv[0], hsv[1], hsv[2])
            assertTrue("Red mismatch for $color", kotlin.math.abs(ColorUtils.red(color) - ColorUtils.red(back)) <= 1)
            assertTrue("Green mismatch for $color", kotlin.math.abs(ColorUtils.green(color) - ColorUtils.green(back)) <= 1)
            assertTrue("Blue mismatch for $color", kotlin.math.abs(ColorUtils.blue(color) - ColorUtils.blue(back)) <= 1)
        }
    }

    @Test
    fun luminanceDetectsDarkAndLightColors() {
        assertTrue(ColorUtils.isDark(0xFF0B0D12.toInt()))
        assertTrue(ColorUtils.isDark(0xFF1F2937.toInt()))
        assertFalse(ColorUtils.isDark(0xFFFFFFFF.toInt()))
        assertFalse(ColorUtils.isDark(0xFFFDF8EC.toInt()))
    }

    @Test
    fun blendOverHandlesSemiTransparency() {
        val blended = ColorUtils.blendOver(0x80FF0000.toInt(), 0xFFFFFFFF.toInt())
        assertEquals(255, ColorUtils.alpha(blended))
        assertEquals(255, ColorUtils.red(blended))
        assertTrue(ColorUtils.green(blended) in 126..129)
        assertTrue(ColorUtils.blue(blended) in 126..129)
    }

    @Test
    fun palettesAreNonEmptyAndValid() {
        assertTrue(ColorUtils.palettes.size >= 4)
        for (p in ColorUtils.palettes) {
            assertNotNull(p.name)
            assertTrue(p.colors.size >= 6)
        }
    }
}
