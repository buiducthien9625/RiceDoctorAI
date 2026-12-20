package com.ricedoctor.ai.ai

import android.graphics.Bitmap
import com.ricedoctor.ai.model.ImageQualityResult
import kotlin.math.sqrt

object ImageQualityAnalyzer {
    // Đo độ sáng, độ tương phản và phương sai Laplacian trên ảnh thu nhỏ.
    fun analyze(bitmap: Bitmap): ImageQualityResult {
        val size = 128
        val scaled = Bitmap.createScaledBitmap(bitmap, size, size, true)
        val pixels = IntArray(size * size)
        scaled.getPixels(pixels, 0, size, 0, 0, size, size)
        if (scaled !== bitmap) scaled.recycle()
        val gray = pixels.map { 0.299 * ((it shr 16) and 255) + 0.587 * ((it shr 8) and 255) + 0.114 * (it and 255) }
        val mean = gray.average()
        val contrast = sqrt(gray.map { (it - mean) * (it - mean) }.average())
        val lap = ArrayList<Double>()
        for (y in 1 until size - 1) for (x in 1 until size - 1) {
            val i = y * size + x
            lap.add(gray[i-1] + gray[i+1] + gray[i-size] + gray[i+size] - 4 * gray[i])
        }
        val lm = lap.average()
        val sharpness = lap.map { (it-lm)*(it-lm) }.average()
        val warnings = buildList {
            if (mean < 45 || mean > 225) add("Ánh sáng chưa phù hợp.")
            if (contrast < 20) add("Ảnh có độ tương phản thấp.")
            if (sharpness < 55) add("Ảnh có thể bị mờ.")
            if (minOf(bitmap.width, bitmap.height) < 224) add("Độ phân giải ảnh thấp.")
        }
        return ImageQualityResult(mean, contrast, sharpness, bitmap.width, bitmap.height, warnings)
    }
}
