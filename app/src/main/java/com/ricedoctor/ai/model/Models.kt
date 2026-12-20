package com.ricedoctor.ai.model

data class DiseaseInfo(
    val id: Int, val englishName: String, val vietnameseName: String,
    val scientificName: String, val causeType: String, val shortDescription: String,
    val description: String, val symptoms: List<String>, val favorableConditions: List<String>,
    val spreadLevelLabel: String, val spreadRank: Int?, val spreadScore: Int,
    val severityScore: Double?, val severityLevel: String, val diseaseEffects: List<String>,
    val cultivationMeasures: List<String>, val recommendedTreatments: List<String>,
    val preventionTips: List<String>, val growthStageTips: String,
    val referenceSources: List<String>, val disclaimer: String, val imageAsset: String?
)
data class ClassPrediction(val classIndex: Int, val englishLabel: String, val vietnameseLabel: String, val confidence: Float)
data class ImageQualityResult(val brightness: Double, val contrast: Double, val sharpness: Double, val width: Int, val height: Int, val warnings: List<String>)
data class PredictionResult(
    val classIndex: Int, val englishLabel: String, val vietnameseLabel: String,
    val confidence: Float, val allPredictions: List<ClassPrediction>, val inferenceTimeMs: Long,
    val imageQuality: ImageQualityResult, val timestamp: Long, val isLowConfidence: Boolean
)
data class ScanHistoryItem(
    val id: String, val imagePath: String, val thumbnailPath: String,
    val prediction: PredictionResult, val growthStage: String, val spreadLevel: String,
    val field: String = "", val note: String = ""
)
data class GrowthStage(val name: String, val tip: String)
