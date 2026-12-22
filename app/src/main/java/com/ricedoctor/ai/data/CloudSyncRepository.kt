package com.ricedoctor.ai.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.gson.Gson
import com.ricedoctor.ai.model.ScanHistoryItem
import com.ricedoctor.ai.model.SyncSummary
import kotlinx.coroutines.tasks.await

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

    suspend fun uploadScan(uid: String, item: ScanHistoryItem) {
        if (!isReady()) return
        val cloudItem = item.copy(imagePath = "", thumbnailPath = "")
        val payload = mapOf(
            "id" to cloudItem.id,
            "timestamp" to cloudItem.prediction.timestamp,
            "classIndex" to cloudItem.prediction.classIndex,
            "vietnameseLabel" to cloudItem.prediction.vietnameseLabel,
            "field" to cloudItem.field,
            "note" to cloudItem.note,
            "payloadJson" to gson.toJson(cloudItem),
            "updatedAtMs" to System.currentTimeMillis()
        )
        scansCollection(uid).document(cloudItem.id).set(payload).await()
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
        val remoteDocs = scansCollection(uid).get().await().documents
        val remoteItems = remoteDocs.mapNotNull { doc ->
            val json = doc.getString("payloadJson") ?: return@mapNotNull null
            runCatching { gson.fromJson(json, ScanHistoryItem::class.java) }.getOrNull()
        }

        val remoteIds = remoteItems.map { it.id }.toSet()
        var uploaded = 0
        localItems.filterNot { it.id in remoteIds }.forEach { local ->
            uploadScan(uid, local)
            uploaded++
        }

        val downloaded = history.mergeFromCloud(remoteItems)
        return SyncSummary(
            uploaded = uploaded,
            downloaded = downloaded,
            syncedAtMs = System.currentTimeMillis()
        )
    }
}
