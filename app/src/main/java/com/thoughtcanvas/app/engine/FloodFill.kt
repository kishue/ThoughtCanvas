package com.thoughtcanvas.app.engine

/**
 * Fast non-recursive scanline flood fill operating directly on ARGB pixel arrays.
 * Uses primitive int stacks and a visited bitmask to prevent GC pressure and infinite loops.
 */
object FloodFill {

    data class FillBounds(
        val changedPixels: Int,
        val minX: Int,
        val minY: Int,
        val maxX: Int,
        val maxY: Int
    ) {
        val width: Int get() = if (changedPixels > 0) (maxX - minX + 1) else 0
        val height: Int get() = if (changedPixels > 0) (maxY - minY + 1) else 0
    }

    /**
     * Fills the contiguous region matching pixels[startY * width + startX] within [tolerance].
     * Tolerance maps roughly to Euclidean RGBA distance (0 = exact match, 32 = crisp anti-alias fill).
     */
    fun fill(
        pixels: IntArray,
        width: Int,
        height: Int,
        startX: Int,
        startY: Int,
        replacementColor: Int,
        tolerance: Int = 32
    ): FillBounds {
        if (width <= 0 || height <= 0) return FillBounds(0, 0, 0, 0, 0)
        if (startX !in 0 until width || startY !in 0 until height) {
            return FillBounds(0, 0, 0, 0, 0)
        }

        val startIndex = startY * width + startX
        val targetColor = pixels[startIndex]
        if (targetColor == replacementColor) {
            return FillBounds(0, 0, 0, 0, 0)
        }

        val tol = tolerance.coerceIn(0, 200).toFloat()
        val tolSq = tol * tol
        val targetA = ColorUtils.alpha(targetColor)
        val targetR = ColorUtils.red(targetColor)
        val targetG = ColorUtils.green(targetColor)
        val targetB = ColorUtils.blue(targetColor)

        fun matches(color: Int): Boolean {
            if (color == targetColor) return true
            if (tol == 0f) return false
            val a = ColorUtils.alpha(color)
            // Keep completely transparent pixels distinct from opaque pixels when target is transparent
            // unless tolerance is very high.
            if (targetA < 10 && a > 10) {
                val da = a - targetA
                return (da * da).toFloat() <= tolSq
            }
            val da = a - targetA
            val dr = ColorUtils.red(color) - targetR
            val dg = ColorUtils.green(color) - targetG
            val db = ColorUtils.blue(color) - targetB
            return (dr * dr + dg * dg + db * db + da * da).toFloat() <= tolSq
        }

        val total = width * height
        val visited = BooleanArray(total)

        // Dynamic primitive stack of packed (x, y) coordinates.
        var stackCap = 1024
        var stackX = IntArray(stackCap)
        var stackY = IntArray(stackCap)
        var sp = 0

        fun push(x: Int, y: Int) {
            if (sp >= stackCap) {
                stackCap *= 2
                stackX = stackX.copyOf(stackCap)
                stackY = stackY.copyOf(stackCap)
            }
            stackX[sp] = x
            stackY[sp] = y
            sp++
        }

        var changed = 0
        var minX = startX
        var maxX = startX
        var minY = startY
        var maxY = startY

        push(startX, startY)

        while (sp > 0) {
            sp--
            val cx = stackX[sp]
            val cy = stackY[sp]
            val rowOffset = cy * width
            if (visited[rowOffset + cx]) continue
            if (!matches(pixels[rowOffset + cx])) continue

            var left = cx
            while (left > 0 && !visited[rowOffset + left - 1] && matches(pixels[rowOffset + left - 1])) {
                left--
            }
            var right = cx
            while (right < width - 1 && !visited[rowOffset + right + 1] && matches(pixels[rowOffset + right + 1])) {
                right++
            }

            if (left < minX) minX = left
            if (right > maxX) maxX = right
            if (cy < minY) minY = cy
            if (cy > maxY) maxY = cy

            var pushAbove = false
            var pushBelow = false

            for (x in left..right) {
                val idx = rowOffset + x
                visited[idx] = true
                pixels[idx] = replacementColor
                changed++

                if (cy > 0) {
                    val aboveIdx = idx - width
                    val canAbove = !visited[aboveIdx] && matches(pixels[aboveIdx])
                    if (canAbove && !pushAbove) {
                        push(x, cy - 1)
                        pushAbove = true
                    } else if (!canAbove) {
                        pushAbove = false
                    }
                }

                if (cy < height - 1) {
                    val belowIdx = idx + width
                    val canBelow = !visited[belowIdx] && matches(pixels[belowIdx])
                    if (canBelow && !pushBelow) {
                        push(x, cy + 1)
                        pushBelow = true
                    } else if (!canBelow) {
                        pushBelow = false
                    }
                }
            }
        }

        return FillBounds(changed, minX, minY, maxX, maxY)
    }
}
