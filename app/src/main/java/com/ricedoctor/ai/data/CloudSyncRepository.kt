package com.ricedoctor.ai.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.gson.Gson
import com.ricedoctor.ai.model.ScanHistoryItem
import com.ricedoctor.ai.model.SyncSummary
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.File

class CloudSyncRepository(private val context: Context) {
    private val gson = Gson()

    private fun isReady(): Boolean =
        FirebaseApp.getApps(context).isNotEmpty() ||
            runCatching { FirebaseApp.initializeApp(context) != null }.getOrDefault(false)

    private fun scansCollection(uid: String) =
        FirebaseFirestore.getInstance()
            .collection("users")
            .document(uid)
            .collection("scans")

    private fun encodeImageForCloud(imagePath: String, thumbnailPath: String): String? {
        val file = listOf(imagePath, thumbnailPath)
            .filter { it.isNotBlank() }
            .map { File(it) }
            .firstOrNull { it.exists() && it.isFile && it.length() > 0L }
            ?: return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            if (maxDim <= 0) return@runCatching null
            var sample = 1
            while (maxDim / (sample * 2) >= 480) sample *= 2
            val decoded = BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample }
            ) ?: return@runCatching null
            try {
                val factor = minOf(1f, 480f / maxOf(decoded.width, decoded.height))
                val scaled = if (factor < 1f) {
                    Bitmap.createScaledBitmap(
                        decoded,
                        maxOf(1, (decoded.width * factor).toInt()),
                        maxOf(1, (decoded.height * factor).toInt()),
                        true
                    )
                } else decoded
                try {
                    var quality = 68
                    var bytes: ByteArray
                    do {
                        val out = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                        bytes = out.toByteArray()
                        quality -= 12
                    } while (bytes.size > 180_000 && quality >= 30)
                    Base64.encodeToString(bytes, Base64.NO_WRAP)
                } finally {
                    if (scaled !== decoded) scaled.recycle()
                }
            } finally {
                decoded.recycle()
            }
        }.getOrNull()
    }

    suspend fun uploadScan(uid: String, item: ScanHistoryItem) {
        if (!isReady()) return
        val cloudItem = item.copy(imagePath = "", thumbnailPath = "")
        val payload = mutableMapOf<String, Any>(
            "id" to cloudItem.id,
            "timestamp" to cloudItem.prediction.timestamp,
            "classIndex" to cloudItem.prediction.classIndex,
            "vietnameseLabel" to cloudItem.prediction.vietnameseLabel,
            "field" to cloudItem.field,
            "note" to cloudItem.note,
            "payloadJson" to gson.toJson(cloudItem),
            "updatedAtMs" to System.currentTimeMillis()
        )
        encodeImageForCloud(item.imagePath, item.thumbnailPath)?.let { encoded ->
            payload["imageBase64"] = encoded
        }
        scansCollection(uid).document(cloudItem.id).set(payload, SetOptions.merge()).await()
    }

    suspend fun deleteScan(uid: String, id: String?) {
        if (!isReady()) return
        val col = scansCollection(uid)
        if (id != null) {
            col.document(id).delete().await()
        } else {
            val docs = col.get().await().documents
            docs.forEach { it.reference.delete().await() }
        }
    }

    suspend fun syncWithLocal(uid: String, history: HistoryRepository): SyncSummary {
        check(isReady()) { "Firebase chưa được cấu hình." }
        val localItems = history.list()
        val remoteDocs = try {
            withTimeout(12_000L) {
                scansCollection(uid).get(Source.SERVER).await().documents
            }
        } catch (e: FirebaseFirestoreException) {
            throw IllegalStateException("Không có kết nối mạng tới máy chủ Cloud.", e)
        } catch (e: Exception) {
            throw IllegalStateException("Không thể kết nối máy chủ Cloud. Vui lòng kiểm tra mạng.", e)
        }
        val remoteHasImage = mutableSetOf<String>()
        val remoteItems = remoteDocs.mapNotNull { doc ->
            val json = doc.getString("payloadJson") ?: return@mapNotNull null
            val parsed = runCatching { gson.fromJson(json, ScanHistoryItem::class.java) }.getOrNull()
                ?: return@mapNotNull null
            val imgBase64 = doc.getString("imageBase64")
            if (!imgBase64.isNullOrBlank()) {
                remoteHasImage.add(parsed.id)
                val restored = history.saveCloudImage(parsed.id, imgBase64)
                if (restored != null) {
                    parsed.copy(imagePath = restored.first, thumbnailPath = restored.second)
                } else {
                    parsed.copy(imagePath = "", thumbnailPath = "")
                }
            } else {
                parsed.copy(imagePath = "", thumbnailPath = "")
            }
        }

        val remoteIds = remoteItems.map { it.id }.toSet()
        var uploaded = 0
        localItems.forEach { local ->
            val hasLocalFile = local.imagePath.isNotBlank() && File(local.imagePath).exists()
            val needsUpload = local.id !in remoteIds || (hasLocalFile && local.id !in remoteHasImage)
            if (needsUpload) {
                uploadScan(uid, local)
                uploaded++
            }
        }

        val downloaded = history.mergeFromCloud(remoteItems)
        return SyncSummary(
            uploaded = uploaded,
            downloaded = downloaded,
            syncedAtMs = System.currentTimeMillis()
        )
    }
}
