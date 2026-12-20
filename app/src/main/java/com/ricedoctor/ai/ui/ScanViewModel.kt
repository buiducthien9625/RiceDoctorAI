package com.ricedoctor.ai.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ricedoctor.ai.ai.*
import com.ricedoctor.ai.data.*
import com.ricedoctor.ai.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import java.util.concurrent.Executors

sealed interface ScanState {
    data object ModelLoading : ScanState
    data object Idle : ScanState
    data object CheckingImageQuality : ScanState
    data object ImageSelected : ScanState
    data object Processing : ScanState
    data class Success(val item: ScanHistoryItem) : ScanState
    data class LowConfidence(val item: ScanHistoryItem) : ScanState
    data class Error(val message: String) : ScanState
}

class ScanViewModel(application: Application) : AndroidViewModel(application) {
    val settings = SettingsRepository(application)
    val knowledge = DiseaseKnowledgeRepository(application)
    val history = HistoryRepository(application)
    private val classifier = RiceDiseaseClassifier(application, knowledge.diseases)
    private val aiDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val mutableState = MutableStateFlow<ScanState>(ScanState.ModelLoading)
    val state = mutableState.asStateFlow()
    var bitmap: Bitmap? = null
        private set
    var quality: ImageQualityResult? = null
        private set
    var growthStage = "Không xác định"
    var current: ScanHistoryItem? = null
        private set
    var modelReady = false
        private set
    var lastInference: Long? = null
        private set
    var historyError: String? = null
        private set
    private var working = false

    init { initialize() }
    fun initialize() {
        if (working) return
        working = true
        mutableState.value = ScanState.ModelLoading
        viewModelScope.launch {
            try {
                withContext(aiDispatcher) { classifier.initializeModel() }
                modelReady = true
                mutableState.value = if (bitmap == null) ScanState.Idle else ScanState.ImageSelected
            } catch (e: Exception) {
                Log.e("RiceDoctor", "Model", e)
                mutableState.value = ScanState.Error("Không thể tải mô hình AI. Hãy thử lại.")
            } finally { working = false }
        }
    }
    fun select(uri: Uri) {
        if (working) return
        working = true
        mutableState.value = ScanState.CheckingImageQuality
        viewModelScope.launch {
            try {
                val selected = withContext(Dispatchers.IO) {
                    val app = getApplication<Application>()
                    try { ImagePreprocessor.decode(app, uri) }
                    finally {
                        if (uri.authority == app.packageName + ".files" &&
                            (uri.path?.startsWith("/shared/camera_") == true || uri.path?.startsWith("/shared/sample_") == true))
                            runCatching { app.contentResolver.delete(uri, null, null) }
                    }
                }
                val assessment = withContext(Dispatchers.Default) { ImageQualityAnalyzer.analyze(selected) }
                bitmap = selected
                quality = assessment
                current = null
                mutableState.value = ScanState.ImageSelected
            } catch (e: Exception) {
                Log.e("RiceDoctor", "Image", e)
                mutableState.value = ScanState.Error("Không đọc được ảnh. Vui lòng chọn ảnh khác.")
            } catch (e: OutOfMemoryError) {
                mutableState.value = ScanState.Error("Ảnh quá lớn. Vui lòng chọn ảnh nhỏ hơn.")
            } finally { working = false }
            if (settings.autoAnalyze && state.value == ScanState.ImageSelected && quality?.warnings.isNullOrEmpty()) analyze()
        }
    }
    fun clear() {
        if (working) return
        bitmap = null; quality = null; current = null
        mutableState.value = ScanState.Idle
    }
    // Suy luận trên luồng nền và lưu tự động chỉ một bản ghi cho mỗi lần quét.
    fun analyze() {
        if (working) return
        val image = bitmap ?: return
        val assessment = quality ?: return
        val stage = growthStage
        working = true
        historyError = null
        mutableState.value = ScanState.Processing
        viewModelScope.launch {
            try {
                val prediction = withContext(aiDispatcher) { classifier.classify(image, assessment, settings.threshold) }
                modelReady = true
                lastInference = prediction.inferenceTimeMs
                var item = ScanHistoryItem(UUID.randomUUID().toString(), "", "", prediction, stage, knowledge.disease(prediction.classIndex).spreadLevelLabel)
                if (settings.autoSave) {
                    try { item = withContext(Dispatchers.IO) { history.save(item, image) } }
                    catch (e: Exception) { historyError = "Chưa lưu được lịch sử. Bạn có thể thử lưu lại."; Log.e("RiceDoctor", "Save", e) }
                }
                current = item
                mutableState.value = if (prediction.isLowConfidence) ScanState.LowConfidence(item) else ScanState.Success(item)
            } catch (e: Exception) {
                Log.e("RiceDoctor", "Inference", e)
                mutableState.value = ScanState.Error("Phân tích thất bại. Hãy kiểm tra ảnh và thử lại.")
            } catch (e: OutOfMemoryError) {
                mutableState.value = ScanState.Error("Thiết bị không đủ bộ nhớ để phân tích.")
            } finally { working = false }
        }
    }
    fun openHistory(item: ScanHistoryItem) {
        current = item
    }
    fun consumeResult() { mutableState.value = if (bitmap != null) ScanState.ImageSelected else ScanState.Idle }
    suspend fun saveCurrent(): ScanHistoryItem {
        val item = requireNotNull(current)
        if (item.imagePath.isNotEmpty()) return item
        val image = requireNotNull(bitmap)
        return withContext(Dispatchers.IO) { history.save(item, image) }.also { current = it }
    }
    fun forgetDeletedHistory(id: String?) {
        if (current?.imagePath?.isNotEmpty() == true && (id == null || current?.id == id)) current=null
    }
    override fun onCleared() {
        aiDispatcher.executor.execute { classifier.close(); aiDispatcher.close() }
        super.onCleared()
    }
}
