package ru.yarsu.mobileai.ml

import android.graphics.Bitmap

/**
 * Препроцессинг под Keras MobileNetV2 / MobileNetV3 / ResNet50V2:
 * RGB, NHWC, значения в диапазоне [-1, 1] (pixel / 127.5 - 1).
 */
object Preprocessor {

    fun inputSize(spec: ModelSpec): Int = spec.inputSize

    fun newBuffer(spec: ModelSpec): FloatArray =
        FloatArray(spec.inputSize * spec.inputSize * 3)

    /** Заполняет переданный буфер, чтобы не аллоцировать ~600 КБ на каждый кадр. */
    fun fill(bitmap: Bitmap, spec: ModelSpec, out: FloatArray): FloatArray {
        val size = spec.inputSize
        require(out.size == size * size * 3) {
            "Неверный размер буфера: ${out.size}, ожидался ${size * size * 3}"
        }

        val cropped = centerCrop(bitmap)
        val scaled = if (cropped.width == size && cropped.height == size) {
            cropped
        } else {
            Bitmap.createScaledBitmap(cropped, size, size, true)
        }

        var readable: Bitmap? = null
        try {
            readable = when (scaled.config) {
                Bitmap.Config.ARGB_8888 -> scaled
                else -> requireNotNull(scaled.copy(Bitmap.Config.ARGB_8888, false)) {
                    "Не удалось привести Bitmap к ARGB_8888"
                }
            }

            val source = requireNotNull(readable)
            val pixels = IntArray(size * size)
            source.getPixels(pixels, 0, size, 0, 0, size, size)

            var offset = 0
            for (pixel in pixels) {
                out[offset++] = ((pixel shr 16) and 0xFF) / 127.5f - 1f
                out[offset++] = ((pixel shr 8) and 0xFF) / 127.5f - 1f
                out[offset++] = (pixel and 0xFF) / 127.5f - 1f
            }
            return out
        } finally {
            // Промежуточные bitmap'ы не должны ждать GC: в live-режиме они
            // создаются на каждом кадре, а входной bitmap принадлежит вызывающему.
            val readableBitmap = readable
            if (readableBitmap != null && readableBitmap !== scaled) {
                readableBitmap.recycle()
            }
            if (scaled !== cropped) scaled.recycle()
            if (cropped !== bitmap) cropped.recycle()
        }
    }

    fun preprocess(bitmap: Bitmap, spec: ModelSpec): FloatArray =
        fill(bitmap, spec, newBuffer(spec))

    private fun centerCrop(bitmap: Bitmap): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width == height) return bitmap
        val side = minOf(width, height)
        val x = (width - side) / 2
        val y = (height - side) / 2
        return Bitmap.createBitmap(bitmap, x, y, side, side)
    }
}
