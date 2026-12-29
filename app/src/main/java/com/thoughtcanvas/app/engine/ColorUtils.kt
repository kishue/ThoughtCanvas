package com.thoughtcanvas.app.engine

import com.thoughtcanvas.app.model.ColorPalette
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure Kotlin ARGB/HSV color helpers so color math can be unit tested on the JVM.
 */
object ColorUtils {

    val paperPresets: List<Int> = listOf(
        0xFFFFFFFF.toInt(), // Pure White
        0xFFFDF8EC.toInt(), // Warm Cream
        0xFFEEF4ED.toInt(), // Soft Sage
        0xFFEFF6FF.toInt(), // Cool Sky
        0xFF1F2430.toInt(), // Midnight Slate
        0xFF0B0D12.toInt()  // Deep Charcoal
    )

    val palettes: List<ColorPalette> = listOf(
        ColorPalette(
            name = "Essentials",
            colors = listOf(
                0xFF111827.toInt(), 0xFF4B5563.toInt(), 0xFF9CA3AF.toInt(), 0xFFFFFFFF.toInt(),
                0xFFDC2626.toInt(), 0xFFEA580C.toInt(), 0xFFF59E0B.toInt(), 0xFF16A34A.toInt(),
                0xFF0D9488.toInt(), 0xFF2563EB.toInt(), 0xFF4F46E5.toInt(), 0xFF9333EA.toInt()
            )
        ),
        ColorPalette(
            name = "Warm Sketch",
            colors = listOf(
                0xFF2D2424.toInt(), 0xFF5C3D2E.toInt(), 0xFFB85C38.toInt(), 0xFFE0C097.toInt(),
                0xFF8E3200.toInt(), 0xFFA64B2A.toInt(), 0xFFD7A86E.toInt(), 0xFFFFEBC1.toInt(),
                0xFF4E6C50.toInt(), 0xFF829460.toInt(), 0xFF6B728E.toInt(), 0xFF395144.toInt()
            )
        ),
        ColorPalette(
            name = "Pastel Notes",
            colors = listOf(
                0xFFFFB3BA.toInt(), 0xFFFFDFBA.toInt(), 0xFFFFFFBA.toInt(), 0xFFBAFFC9.toInt(),
                0xFFBAE1FF.toInt(), 0xFFD5BAFF.toInt(), 0xFFFEC8D8.toInt(), 0xFFFFDFD3.toInt(),
                0xFFA8E6CF.toInt(), 0xFFDCEDC1.toInt(), 0xFFA2D2FF.toInt(), 0xFFCDB4DB.toInt()
            )
        ),
        ColorPalette(
            name = "Neon Glow",
            colors = listOf(
                0xFFFF006E.toInt(), 0xFFFF4D6D.toInt(), 0xFFFFBE0B.toInt(), 0xFFFB5607.toInt(),
                0xFF80FF00.toInt(), 0xFF00F5D4.toInt(), 0xFF00BBF9.toInt(), 0xFF3A86FF.toInt(),
                0xFF8338EC.toInt(), 0xFFFF00FF.toInt(), 0xFF72EFDD.toInt(), 0xFFFFFFFF.toInt()
            )
        )
    )

    fun alpha(color: Int): Int = (color ushr 24) and 0xFF
    fun red(color: Int): Int = (color ushr 16) and 0xFF
    fun green(color: Int): Int = (color ushr 8) and 0xFF
    fun blue(color: Int): Int = color and 0xFF

    fun argb(a: Int, r: Int, g: Int, b: Int): Int {
        return ((a and 0xFF) shl 24) or
            ((r and 0xFF) shl 16) or
            ((g and 0xFF) shl 8) or
            (b and 0xFF)
    }

    fun withAlpha(color: Int, alphaFloat: Float): Int {
        val a = (alphaFloat.coerceIn(0f, 1f) * 255f).roundToInt()
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    fun isDark(color: Int): Boolean {
        val luminance = (0.299 * red(color) + 0.587 * green(color) + 0.114 * blue(color)) / 255.0
        return luminance < 0.55
    }

    fun colorDistance(c1: Int, c2: Int): Float {
        val da = alpha(c1) - alpha(c2)
        val dr = red(c1) - red(c2)
        val dg = green(c1) - green(c2)
        val db = blue(c1) - blue(c2)
        // Weighted toward RGB while keeping transparent vs opaque sharply separated.
        return sqrt((dr * dr + dg * dg + db * db + da * da).toFloat())
    }

    fun toHex(color: Int, includeAlpha: Boolean = false): String {
        return if (includeAlpha) {
            String.format("#%08X", color)
        } else {
            String.format("#%06X", color and 0x00FFFFFF)
        }
    }

    fun parseHex(input: String): Int? {
        val clean = input.trim().removePrefix("#")
        return when (clean.length) {
            6 -> clean.toLongOrNull(16)?.let { (0xFF000000L or it).toInt() }
            8 -> clean.toLongOrNull(16)?.toInt()
            3 -> {
                val expanded = buildString {
                    for (ch in clean) {
                        append(ch)
                        append(ch)
                    }
                }
                expanded.toLongOrNull(16)?.let { (0xFF000000L or it).toInt() }
            }
            else -> null
        }
    }

    /**
     * Converts ARGB color to HSV array: [hue 0..360, sat 0..1, value 0..1].
     */
    fun toHsv(color: Int): FloatArray {
        val r = red(color) / 255f
        val g = green(color) / 255f
        val b = blue(color) / 255f
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC

        val hue = when {
            delta == 0f -> 0f
            maxC == r -> 60f * (((g - b) / delta) % 6f)
            maxC == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }

        val sat = if (maxC == 0f) 0f else delta / maxC
        return floatArrayOf(hue, sat, maxC)
    }

    fun fromHsv(hue: Float, saturation: Float, value: Float, alpha: Float = 1f): Int {
        val h = ((hue % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)
        val c = v * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = v - c

        val (rp, gp, bp) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return argb(
            (alpha.coerceIn(0f, 1f) * 255f).roundToInt(),
            ((rp + m) * 255f).roundToInt(),
            ((gp + m) * 255f).roundToInt(),
            ((bp + m) * 255f).roundToInt()
        )
    }

    /**
     * Blends a semi-transparent foreground tint over a solid background color
     * for crisp UI previews and thumbnail compositing.
     */
    fun blendOver(foreground: Int, background: Int): Int {
        val fa = alpha(foreground) / 255f
        val inv = 1f - fa
        val r = (red(foreground) * fa + red(background) * inv).roundToInt()
        val g = (green(foreground) * fa + green(background) * inv).roundToInt()
        val b = (blue(foreground) * fa + blue(background) * inv).roundToInt()
        return argb(255, r, g, b)
    }
}
