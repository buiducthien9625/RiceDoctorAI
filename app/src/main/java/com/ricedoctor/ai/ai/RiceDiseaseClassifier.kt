package com.ricedoctor.ai.ai

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import com.ricedoctor.ai.model.*
import com.ricedoctor.ai.domain.PredictionProcessor
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.channels.FileChannel

class RiceDiseaseClassifier(private val context: Context, private val diseases: List<DiseaseInfo>) : AutoCloseable {
    private var interpreter: Interpreter? = null
    private var labels = emptyList<String>()
    fun loadLabels(): List<String> = context.assets.open("labels.txt").bufferedReader().use { it.readLines().map(String::trim).filter(String::isNotEmpty) }

    @Synchronized fun initializeModel() {
        if (interpreter != null) return
        labels = loadLabels()
        val mapped = context.assets.openFd("rice_disease_model.tflite").use { fd ->
            FileInputStream(fd.fileDescriptor).channel.use { it.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength) }
        }
        val candidate = Interpreter(mapped, Interpreter.Options().setNumThreads(2))
        try { validateModel(candidate); interpreter = candidate } catch (e: Exception) { candidate.close(); throw e }
    }

    private fun validateModel(model: Interpreter) {
        require(model.inputTensorCount == 1 && model.outputTensorCount == 1)
        require(model.getInputTensor(0).shape().contentEquals(intArrayOf(1,224,224,3)))
        require(model.getOutputTensor(0).shape().contentEquals(intArrayOf(1,6)))
        require(model.getInputTensor(0).dataType() == DataType.FLOAT32 && model.getOutputTensor(0).dataType() == DataType.FLOAT32)
        require(labels.size == 6 && labels == diseases.sortedBy { it.id }.map { it.englishName })
    }

    fun preprocessImage(bitmap: Bitmap) = ImagePreprocessor.preprocessImage(bitmap)

    // Đồng bộ Interpreter vì đối tượng này không an toàn khi chạy nhiều luồng cùng lúc.
    @Synchronized fun classify(bitmap: Bitmap, quality: ImageQualityResult, threshold: Float): PredictionResult {
        initializeModel()
        val input = preprocessImage(bitmap)
        val output = Array(1) { FloatArray(labels.size) }
        val start = SystemClock.elapsedRealtime()
        checkNotNull(interpreter).run(input, output)
        val elapsed = SystemClock.elapsedRealtime() - start
        val predictions = getTopPredictions(output[0])
        val top = predictions.first()
        return PredictionResult(top.classIndex, top.englishLabel, top.vietnameseLabel, top.confidence,
            predictions, elapsed, quality, System.currentTimeMillis(), PredictionProcessor.isLowConfidence(top.confidence, threshold))
    }

    fun getTopPredictions(scores: FloatArray): List<ClassPrediction> {
        return PredictionProcessor.rank(scores, labels, diseases)
    }
    @Synchronized override fun close() { interpreter?.close(); interpreter = null }
}
