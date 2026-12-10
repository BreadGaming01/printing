package com.boardified.printing.enhance

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin grayscale image operations used by the enhancement engine. Kept free of
 * Android types so the algorithms can be unit-tested on the JVM.
 *
 * All buffers are row-major [IntArray] of size width * height with values 0..255.
 */
object ImageOps {

    fun luma(argb: IntArray): IntArray {
        val out = IntArray(argb.size)
        for (i in argb.indices) {
            val c = argb[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            out[i] = (r * 299 + g * 587 + b * 114) / 1000
        }
        return out
    }

    /** Separable box blur with clamped edges. */
    fun boxBlur(src: IntArray, w: Int, h: Int, radius: Int): IntArray {
        if (radius <= 0) return src.copyOf()
        val tmp = IntArray(w * h)
        val out = IntArray(w * h)
        val div = 2 * radius + 1
        for (y in 0 until h) {
            val row = y * w
            var sum = 0
            for (i in -radius..radius) sum += src[row + i.coerceIn(0, w - 1)]
            for (x in 0 until w) {
                tmp[row + x] = sum / div
                sum += src[row + (x + radius + 1).coerceIn(0, w - 1)] - src[row + (x - radius).coerceIn(0, w - 1)]
            }
        }
        for (x in 0 until w) {
            var sum = 0
            for (i in -radius..radius) sum += tmp[i.coerceIn(0, h - 1) * w + x]
            for (y in 0 until h) {
                out[y * w + x] = sum / div
                sum += tmp[(y + radius + 1).coerceIn(0, h - 1) * w + x] - tmp[(y - radius).coerceIn(0, h - 1) * w + x]
            }
        }
        return out
    }

    /** Box-downsamples by an integer factor, returning the new dimensions via [OutDims]. */
    class OutDims(val width: Int, val height: Int)

    fun downscale(src: IntArray, w: Int, h: Int, factor: Int, dims: OutDims): IntArray {
        val nw = max(1, w / factor)
        val nh = max(1, h / factor)
        val out = IntArray(nw * nh)
        for (y in 0 until nh) {
            val y0 = y * factor
            val y1 = min(h, y0 + factor)
            for (x in 0 until nw) {
                val x0 = x * factor
                val x1 = min(w, x0 + factor)
                var sum = 0
                var count = 0
                for (yy in y0 until y1) {
                    val row = yy * w
                    for (xx in x0 until x1) {
                        sum += src[row + xx]
                        count++
                    }
                }
                out[y * nw + x] = if (count == 0) 0 else sum / count
            }
        }
        return out
    }

    fun upscaleBilinear(src: IntArray, sw: Int, sh: Int, dw: Int, dh: Int): IntArray {
        if (sw == dw && sh == dh) return src.copyOf()
        val out = IntArray(dw * dh)
        for (y in 0 until dh) {
            val fy = (y + 0.5f) * sh / dh - 0.5f
            val y0 = fy.toInt().coerceIn(0, sh - 1)
            val y1 = (y0 + 1).coerceAtMost(sh - 1)
            val wy = (fy - y0).coerceIn(0f, 1f)
            for (x in 0 until dw) {
                val fx = (x + 0.5f) * sw / dw - 0.5f
                val x0 = fx.toInt().coerceIn(0, sw - 1)
                val x1 = (x0 + 1).coerceAtMost(sw - 1)
                val wx = (fx - x0).coerceIn(0f, 1f)
                val top = src[y0 * sw + x0] * (1 - wx) + src[y0 * sw + x1] * wx
                val bottom = src[y1 * sw + x0] * (1 - wx) + src[y1 * sw + x1] * wx
                out[y * dw + x] = (top * (1 - wy) + bottom * wy).toInt().coerceIn(0, 255)
            }
        }
        return out
    }

    /** Large-radius illumination estimate used for shadows and paper background. */
    fun backgroundEstimate(src: IntArray, w: Int, h: Int, factor: Int = 6): IntArray {
        val dims = OutDims(w, h)
        val small = downscale(src, w, h, factor, dims)
        val blurred = boxBlur(small, dims.width, dims.height, max(2, dims.width / 40))
        return upscaleBilinear(blurred, dims.width, dims.height, w, h)
    }

    /** Unsharp mask. amount 0..3, radius in pixels. */
    fun unsharp(src: IntArray, w: Int, h: Int, radius: Int, amount: Float): IntArray {
        if (amount <= 0f) return src.copyOf()
        val blur = boxBlur(src, w, h, radius)
        val out = IntArray(src.size)
        for (i in src.indices) {
            val v = src[i] + (src[i] - blur[i]) * amount
            out[i] = v.toInt().coerceIn(0, 255)
        }
        return out
    }

    /** 3x3 binomial smoothing (noise reduction without destroying thin strokes). */
    fun smooth3(src: IntArray, w: Int, h: Int): IntArray {
        val out = IntArray(src.size)
        for (y in 0 until h) {
            val row = y * w
            val up = if (y > 0) row - w else row
            val down = if (y < h - 1) row + w else row
            for (x in 0 until w) {
                val l = if (x > 0) x - 1 else x
                val r = if (x < w - 1) x + 1 else x
                val sum = src[up + l] + 2 * src[up + x] + src[up + r] +
                    2 * src[row + l] + 4 * src[row + x] + 2 * src[row + r] +
                    src[down + l] + 2 * src[down + x] + src[down + r]
                out[row + x] = sum / 16
            }
        }
        return out
    }

    fun globalMask(gray: IntArray, level: Int): IntArray {
        val out = IntArray(gray.size)
        for (i in gray.indices) out[i] = if (gray[i] < level) 0 else 255
        return out
    }

    /**
     * Adaptive (local mean) threshold. Pixels darker than their local mean by [bias] become
     * ink. Keeps thin lines that a global threshold loses on uneven scans.
     */
    fun adaptiveMask(gray: IntArray, w: Int, h: Int, window: Int, bias: Int): IntArray {
        val mean = boxBlur(gray, w, h, max(1, window / 2))
        val out = IntArray(gray.size)
        for (i in gray.indices) {
            out[i] = if (gray[i] < mean[i] - bias) 0 else 255
        }
        return out
    }

    /** Removes dark connected components smaller than [minSize] pixels. */
    fun removeSmallComponents(mask: IntArray, w: Int, h: Int, minSize: Int): IntArray {
        if (minSize <= 1) return mask
        val out = mask.copyOf()
        val visited = BooleanArray(mask.size)
        val stack = IntArray(mask.size)
        val component = IntArray(minSize.coerceAtLeast(16))
        for (start in mask.indices) {
            if (mask[start] != 0 || visited[start]) continue
            var top = 0
            stack[top++] = start
            visited[start] = true
            var count = 0
            var overflow = false
            while (top > 0) {
                val p = stack[--top]
                if (count < component.size) component[count] = p else overflow = true
                count++
                val x = p % w
                val y = p / w
                if (x > 0) {
                    val n = p - 1
                    if (mask[n] == 0 && !visited[n]) { visited[n] = true; stack[top++] = n }
                }
                if (x < w - 1) {
                    val n = p + 1
                    if (mask[n] == 0 && !visited[n]) { visited[n] = true; stack[top++] = n }
                }
                if (y > 0) {
                    val n = p - w
                    if (mask[n] == 0 && !visited[n]) { visited[n] = true; stack[top++] = n }
                }
                if (y < h - 1) {
                    val n = p + w
                    if (mask[n] == 0 && !visited[n]) { visited[n] = true; stack[top++] = n }
                }
            }
            if (count < minSize && !overflow) {
                for (i in 0 until count) out[component[i]] = 255
            }
        }
        return out
    }

    /**
     * Estimates document skew in degrees by maximising the variance of the horizontal ink
     * projection over a range of candidate angles.
     */
    fun estimateSkew(gray: IntArray, w: Int, h: Int): Float {
        if (w < 32 || h < 32) return 0f
        val dims = OutDims(w, h)
        val small = downscale(gray, w, h, max(1, w / 480), dims)
        val bw = dims.width
        val bh = dims.height
        var bestAngle = 0f
        var bestScore = -1.0
        val projection = DoubleArray(bh)
        var angle = -7f
        while (angle <= 7.0001f) {
            java.util.Arrays.fill(projection, 0.0)
            val rad = Math.toRadians(angle.toDouble())
            val tan = kotlin.math.tan(rad)
            for (y in 0 until bh) {
                var sum = 0
                val offset = ((y - bh / 2.0) * tan).toInt()
                for (x in 0 until bw) {
                    val sx = x + offset
                    if (sx in 0 until bw) {
                        val v = small[y * bw + sx]
                        sum += (255 - v)
                    }
                }
                projection[y] = sum.toDouble()
            }
            var mean = 0.0
            for (v in projection) mean += v
            mean /= bh
            var variance = 0.0
            for (v in projection) variance += (v - mean) * (v - mean)
            if (variance > bestScore) {
                bestScore = variance
                bestAngle = angle
            }
            angle += 0.5f
        }
        return bestAngle
    }

    /**
     * Finds the ink bounding box. Returns [left, top, right, bottom] or null when the page is
     * blank. [inkThreshold] is the maximum luma considered ink.
     */
    fun contentBounds(gray: IntArray, w: Int, h: Int, inkThreshold: Int = 200): IntArray? {
        val minInk = max(1, (w * 0.004).toInt())
        var left = w
        var right = -1
        var top = h
        var bottom = -1
        val colInk = IntArray(w)
        for (y in 0 until h) {
            val row = y * w
            var rowInk = 0
            for (x in 0 until w) {
                if (gray[row + x] < inkThreshold) {
                    rowInk++
                    colInk[x]++
                }
            }
            if (rowInk >= minInk) {
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
        if (bottom < 0) return null
        for (x in 0 until w) {
            if (colInk[x] >= minInk) {
                if (x < left) left = x
                if (x > right) right = x
            }
        }
        if (right < 0) return null
        return intArrayOf(left, top, right, bottom)
    }

    /** Normalises illumination: divides by a large-radius background estimate. */
    fun divideByBackground(gray: IntArray, background: IntArray, strength: Float): IntArray {
        val out = IntArray(gray.size)
        val k = strength.coerceIn(0f, 1f)
        for (i in gray.indices) {
            val bg = max(24, background[i])
            val normalised = (gray[i] * 255f / bg).toInt().coerceIn(0, 255)
            out[i] = (gray[i] * (1 - k) + normalised * k).toInt().coerceIn(0, 255)
        }
        return out
    }

    fun applyCurve(src: IntArray, lut: IntArray): IntArray {
        val out = IntArray(src.size)
        for (i in src.indices) out[i] = lut[src[i].coerceIn(0, 255)]
        return out
    }

    /** Builds the tone curve used for exposure/brightness/contrast/levels/gamma/darkening. */
    fun buildToneCurve(
        exposure: Float,
        brightness: Float,
        contrast: Float,
        blackPoint: Float,
        whitePoint: Float,
        gamma: Float,
        darkness: Float,
        textDarkening: Float,
        faintTextRecovery: Float
    ): IntArray {
        val lut = IntArray(256)
        val exposureGain = 2.0.pow(exposure.toDouble()).toFloat()
        val contrastGain = (1f + contrast / 100f).coerceIn(0.2f, 3f)
        val bp = (blackPoint.coerceIn(0f, 80f) * 2.55f)
        val wp = (whitePoint.coerceIn(20f, 100f) * 2.55f)
        val range = max(1f, wp - bp)
        val gammaExp = gamma.coerceIn(0.2f, 3f)
        val darkExp = 1f + (darkness.coerceIn(-100f, 100f) / 100f) * 0.9f
        val textExp = 1f + (textDarkening.coerceIn(0f, 100f) / 100f) * 1.2f
        val faintExp = 1f + (faintTextRecovery.coerceIn(0f, 100f) / 100f) * 2.5f
        for (i in 0..255) {
            var v = i.toFloat()
            v *= exposureGain
            v += brightness.coerceIn(-100f, 100f) * 2.55f
            v = (v - 128f) * contrastGain + 128f
            v = (v - bp) * 255f / range
            v = v.coerceIn(0f, 255f)
            if (gammaExp != 1f) v = 255f * (v / 255f).pow(gammaExp)
            if (darkExp != 1f) v = 255f * (v / 255f).pow(darkExp)
            if (textExp != 1f) v = 255f * (v / 255f).pow(textExp)
            if (faintExp != 1f) v = 255f * (v / 255f).pow(faintExp)
            lut[i] = v.toInt().coerceIn(0, 255)
        }
        return lut
    }

    fun rotate90(src: IntArray, w: Int, h: Int): Pair<IntArray, IntArray> {
        val out = IntArray(w * h)
        val nw = h
        val nh = w
        for (y in 0 until h) {
            for (x in 0 until w) {
                out[x * nw + (h - 1 - y)] = src[y * w + x]
            }
        }
        return out to intArrayOf(nw, nh)
    }

    fun distance(a: Int, b: Int): Int = abs(a - b)

    fun angleFromSlope(dx: Float, dy: Float): Float = atan(dy / max(0.0001f, dx)) * 180f / Math.PI.toFloat()

    fun rotationMatrixCos(deg: Float): Float = cos(Math.toRadians(deg.toDouble())).toFloat()
    fun rotationMatrixSin(deg: Float): Float = sin(Math.toRadians(deg.toDouble())).toFloat()
    fun hypot(x: Float, y: Float): Float = sqrt(x * x + y * y)
}
