package com.boardified.printing.enhance

import android.graphics.Bitmap
import android.graphics.Matrix
import com.boardified.printing.domain.EnhanceParams
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Applies [EnhanceParams] to a rendered page. All processing happens on the device; the
 * source bitmap is never modified. Large pages are capped to a safe working resolution so
 * that a multi-page job cannot exhaust memory.
 */
object EnhancementEngine {

    const val PRINT_MAX_DIMENSION = 2400
    const val PREVIEW_MAX_DIMENSION = 1000

    fun enhance(source: Bitmap, params: EnhanceParams, maxDimension: Int = PRINT_MAX_DIMENSION): Bitmap {
        var bmp = source
        if (max(bmp.width, bmp.height) > maxDimension) {
            val scale = maxDimension.toFloat() / max(bmp.width, bmp.height)
            val nw = max(1, (bmp.width * scale).toInt())
            val nh = max(1, (bmp.height * scale).toInt())
            bmp = Bitmap.createScaledBitmap(bmp, nw, nh, true)
        }
        if (params.deskew) bmp = deskew(bmp)
        if (params.borderRemoval) bmp = cropBorders(bmp)

        val w = bmp.width
        val h = bmp.height
        if (w < 2 || h < 2) return bmp

        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        val gray = ImageOps.luma(pixels)
        var work = gray

        if (params.noiseReduction > 0f) {
            work = blend(work, ImageOps.smooth3(work, w, h), (params.noiseReduction / 100f) * 0.9f)
        }

        val illumination = max(params.backgroundRemoval, params.shadowRemoval)
        if (illumination > 0f) {
            val background = ImageOps.backgroundEstimate(work, w, h)
            work = ImageOps.divideByBackground(work, background, (illumination / 100f) * 0.95f)
        }

        if (params.paperWhitening > 0f) {
            val knee = (200f - (params.paperWhitening / 100f) * 45f).coerceIn(140f, 250f).toInt()
            val lut = IntArray(256) { i ->
                if (i >= knee) 255 else i
            }
            work = ImageOps.applyCurve(work, lut)
        }

        val curve = ImageOps.buildToneCurve(
            exposure = params.exposure,
            brightness = params.brightness,
            contrast = params.contrast,
            blackPoint = params.blackPoint,
            whitePoint = params.whitePoint,
            gamma = params.gamma,
            darkness = params.darkness,
            textDarkening = params.textDarkening,
            faintTextRecovery = params.faintTextRecovery
        )
        work = ImageOps.applyCurve(work, curve)

        if (params.localContrast > 0f) {
            val radius = max(2, w / 120)
            work = ImageOps.unsharp(work, w, h, radius, (params.localContrast / 100f) * 0.9f)
        }
        if (params.edgeSharpening > 0f) {
            work = ImageOps.unsharp(work, w, h, 1, (params.edgeSharpening / 100f) * 1.2f)
        }

        if (params.blackAndWhite) {
            val level = (params.threshold.coerceIn(0f, 100f) * 2.55f).toInt().coerceIn(1, 254)
            var mask = ImageOps.globalMask(work, level)
            if (params.adaptiveThreshold > 0f) {
                val window = max(9, w / 24)
                val bias = 4 + (params.adaptiveThreshold / 100f * 28f).toInt()
                val adaptive = ImageOps.adaptiveMask(work, w, h, window, bias)
                mask = IntArray(w * h) { i ->
                    if (adaptive[i] == 0 || (params.thinLinePreservation > 40f && mask[i] == 0)) 0 else 255
                }
            }
            if (params.speckleRemoval > 0) {
                mask = ImageOps.removeSmallComponents(mask, w, h, params.speckleRemoval * 3)
            }
            if (params.fineDetailPreservation > 0f) {
                val k = (params.fineDetailPreservation / 100f) * 0.25f
                mask = blend(mask, work, k)
            }
            writeGrayscale(pixels, mask, w, h)
        } else {
            if (params.speckleRemoval > 0) {
                var mask = ImageOps.globalMask(work, 110)
                mask = ImageOps.removeSmallComponents(mask, w, h, params.speckleRemoval * 3)
                for (i in mask.indices) if (mask[i] != 0 && work[i] < 110) work[i] = 255
            }
            if (params.grayscale) {
                writeGrayscale(pixels, work, w, h)
            } else {
                writeColour(pixels, gray, work, w, h)
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    /** Fast preview used while dragging sliders. */
    fun preview(source: Bitmap, params: EnhanceParams): Bitmap =
        enhance(source, params, PREVIEW_MAX_DIMENSION)

    fun rotate(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees % 360 == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    fun deskew(bitmap: Bitmap): Bitmap {
        val sampleW = min(bitmap.width, 640)
        val sampleH = max(1, (bitmap.height.toFloat() * sampleW / bitmap.width).toInt())
        val sample = Bitmap.createScaledBitmap(bitmap, sampleW, sampleH, true)
        val pixels = IntArray(sampleW * sampleH)
        sample.getPixels(pixels, 0, sampleW, 0, 0, sampleW, sampleH)
        val angle = ImageOps.estimateSkew(ImageOps.luma(pixels), sampleW, sampleH)
        if (abs(angle) < 0.4f) return bitmap
        val matrix = Matrix().apply { postRotate(-angle) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        return cropBorders(rotated)
    }

    fun cropBorders(bitmap: Bitmap): Bitmap {
        val sampleW = min(bitmap.width, 700)
        val sampleH = max(1, (bitmap.height.toFloat() * sampleW / bitmap.width).toInt())
        val sample = Bitmap.createScaledBitmap(bitmap, sampleW, sampleH, true)
        val pixels = IntArray(sampleW * sampleH)
        sample.getPixels(pixels, 0, sampleW, 0, 0, sampleW, sampleH)
        val bounds = ImageOps.contentBounds(ImageOps.luma(pixels), sampleW, sampleH) ?: return bitmap
        val scaleX = bitmap.width.toFloat() / sampleW
        val scaleY = bitmap.height.toFloat() / sampleH
        val marginX = (bitmap.width * 0.01f).toInt()
        val marginY = (bitmap.height * 0.01f).toInt()
        val left = (bounds[0] * scaleX).toInt() - marginX
        val top = (bounds[1] * scaleY).toInt() - marginY
        val right = ((bounds[2] + 1) * scaleX).toInt() + marginX
        val bottom = ((bounds[3] + 1) * scaleY).toInt() + marginY
        val l = left.coerceIn(0, bitmap.width - 2)
        val t = top.coerceIn(0, bitmap.height - 2)
        val r = right.coerceIn(l + 2, bitmap.width)
        val b = bottom.coerceIn(t + 2, bitmap.height)
        if (r - l >= bitmap.width * 0.98f && b - t >= bitmap.height * 0.98f) return bitmap
        return Bitmap.createBitmap(bitmap, l, t, r - l, b - t)
    }

    private fun blend(a: IntArray, b: IntArray, k: Float): IntArray {
        val f = k.coerceIn(0f, 1f)
        if (f == 0f) return a
        val out = IntArray(a.size)
        for (i in a.indices) out[i] = (a[i] * (1 - f) + b[i] * f).toInt().coerceIn(0, 255)
        return out
    }

    private fun writeGrayscale(pixels: IntArray, gray: IntArray, w: Int, h: Int) {
        for (i in 0 until w * h) {
            val v = gray[i].coerceIn(0, 255)
            pixels[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
    }

    private fun writeColour(pixels: IntArray, original: IntArray, adjusted: IntArray, w: Int, h: Int) {
        for (i in 0 until w * h) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val base = original[i].coerceAtLeast(1)
            val ratio = adjusted[i].toFloat() / base
            val nr = (r * ratio).toInt().coerceIn(0, 255)
            val ng = (g * ratio).toInt().coerceIn(0, 255)
            val nb = (b * ratio).toInt().coerceIn(0, 255)
            pixels[i] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
        }
    }
}
