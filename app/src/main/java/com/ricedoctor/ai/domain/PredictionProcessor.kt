package com.ricedoctor.ai.domain

import com.ricedoctor.ai.model.ClassPrediction
import com.ricedoctor.ai.model.DiseaseInfo
import kotlin.math.abs

object PredictionProcessor {
    // Giữ nguyên index của tensor khi sắp xếp, kiểm tra phân phối Softmax.
    fun rank(scores: FloatArray, labels: List<String>, diseases: List<DiseaseInfo>): List<ClassPrediction> {
        require(scores.size == labels.size && scores.all { it.isFinite() && it in 0f..1f })
        require(abs(scores.sum() - 1f) < 0.01f)
        return scores.mapIndexed { i, score ->
            ClassPrediction(i, labels[i], diseases.first { it.id == i }.vietnameseName, score)
        }.sortedByDescending { it.confidence }
    }

    fun isLowConfidence(confidence: Float, threshold: Float) = confidence < threshold
}
