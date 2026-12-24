package com.ricedoctor.ai.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import android.util.Base64
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.ricedoctor.ai.model.*
import java.io.File

class DiseaseKnowledgeRepository(context: Context) {
    private val gson = Gson()
    val diseases: List<DiseaseInfo> = context.assets.open("diseases_info.json").bufferedReader().use {
        gson.fromJson(it, object : TypeToken<List<DiseaseInfo>>() {}.type)
    }
    val stages: List<GrowthStage> = context.assets.open("growth_stage_tips.json").bufferedReader().use {
        gson.fromJson(it, object : TypeToken<List<GrowthStage>>() {}.type)
    }
    fun disease(index: Int) = diseases.first { it.id == index }
    fun stage(name: String) = stages.firstOrNull { it.name == name }?.tip.orEmpty()
}

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    var autoAnalyze: Boolean
        get() = prefs.getBoolean("autoAnalyze", false)
        set(v) { prefs.edit().putBoolean("autoAnalyze", v).apply() }
    var autoSave: Boolean
        get() = prefs.getBoolean("autoSave", true)
        set(v) { prefs.edit().putBoolean("autoSave", v).apply() }
    var threshold: Float
        get() = prefs.getFloat("threshold", .65f)
        set(v) { prefs.edit().putFloat("threshold", v).apply() }
    var theme: Int
        get() = prefs.getInt("theme", -1)
        set(v) { prefs.edit().putInt("theme", v).apply() }
    var onboarding: Boolean
        get() = prefs.getBoolean("onboarding_v2", false)
        set(v) { prefs.edit().putBoolean("onboarding_v2", v).apply() }
    var animation: Boolean
        get() = prefs.getBoolean("animation", true)
        set(v) { prefs.edit().putBoolean("animation", v).apply() }
    var lastSyncMs: Long
        get() = prefs.getLong("lastSyncMs", 0L)
        set(v) { prefs.edit().putLong("lastSyncMs", v).apply() }
}

class HistoryRepository(context: Context) {
    private val dir = File(context.filesDir, "scans").apply { mkdirs() }
    private val storage = AtomicFile(File(context.filesDir, "history.json"))
    private val gson = Gson()
    private var cleaned = false
    @Synchronized fun list(): List<ScanHistoryItem> {
        val items = if (!storage.baseFile.exists() && !File(storage.baseFile.path + ".bak").exists()) emptyList()
            else storage.openRead().bufferedReader().use { gson.fromJson<List<ScanHistoryItem>>(it, object : TypeToken<List<ScanHistoryItem>>() {}.type) ?: emptyList() }
        if (!cleaned) {
            val used = items.flatMap { listOf(it.imagePath, it.thumbnailPath) }.toSet()
            dir.listFiles()?.filter { it.isFile && it.name.endsWith(".jpg") && it.absolutePath !in used }?.forEach { it.delete() }
            cleaned = true
        }
        return items
    }
    // AtomicFile bảo vệ metadata khi tiến trình bị dừng giữa thao tác ghi.
    private fun write(items: List<ScanHistoryItem>) {
        val output = storage.startWrite()
        try { output.write(gson.toJson(items).toByteArray(Charsets.UTF_8)); storage.finishWrite(output) }
        catch (e: Exception) { storage.failWrite(output); throw e }
    }
    @Synchronized fun save(item: ScanHistoryItem, bitmap: Bitmap): ScanHistoryItem {
        val items = list()
        items.firstOrNull { it.id == item.id }?.let { return it }
        val image = File(dir, item.id + ".jpg")
        val thumb = File(dir, item.id + "_thumb.jpg")
        try {
            image.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it)) }
            val factor = minOf(1f, 240f / maxOf(bitmap.width, bitmap.height))
            val tiny = Bitmap.createScaledBitmap(bitmap, maxOf(1,(bitmap.width*factor).toInt()), maxOf(1,(bitmap.height*factor).toInt()), true)
            try { thumb.outputStream().use { check(tiny.compress(Bitmap.CompressFormat.JPEG, 80, it)) } }
            finally { if (tiny !== bitmap) tiny.recycle() }
            val saved = item.copy(imagePath = image.absolutePath, thumbnailPath = thumb.absolutePath)
            write(listOf(saved) + items)
            return saved
        } catch (e: Exception) { image.delete(); thumb.delete(); throw e }
    }
    @Synchronized fun saveCloudImage(id: String, base64: String): Pair<String, String>? {
        if (base64.isBlank()) return null
        val image = File(dir, id + ".jpg")
        val thumb = File(dir, id + "_thumb.jpg")
        if (image.exists() && thumb.exists() && image.length() > 0L) {
            return image.absolutePath to thumb.absolutePath
        }
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            try {
                image.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it)) }
                val factor = minOf(1f, 240f / maxOf(bitmap.width, bitmap.height))
                val tiny = Bitmap.createScaledBitmap(bitmap, maxOf(1, (bitmap.width * factor).toInt()), maxOf(1, (bitmap.height * factor).toInt()), true)
                try { thumb.outputStream().use { check(tiny.compress(Bitmap.CompressFormat.JPEG, 80, it)) } }
                finally { if (tiny !== bitmap) tiny.recycle() }
                image.absolutePath to thumb.absolutePath
            } finally {
                bitmap.recycle()
            }
        } catch (_: Exception) {
            image.delete()
            thumb.delete()
            null
        }
    }
    @Synchronized fun update(item: ScanHistoryItem) = write(list().map { if (it.id == item.id) item else it })
    @Synchronized fun mergeFromCloud(remoteItems: List<ScanHistoryItem>): Int {
        if (remoteItems.isEmpty()) return 0
        val local = list()
        val localById = local.associateBy { it.id }.toMutableMap()
        var added = 0
        remoteItems.forEach { remote ->
            val existing = localById[remote.id]
            if (existing == null) {
                localById[remote.id] = remote
                added++
            } else {
                val missingLocalImg = existing.imagePath.isBlank() || !File(existing.imagePath).exists()
                val newImagePath = if (missingLocalImg && remote.imagePath.isNotBlank()) remote.imagePath else existing.imagePath
                val newThumbPath = if (missingLocalImg && remote.thumbnailPath.isNotBlank()) remote.thumbnailPath else existing.thumbnailPath
                if (existing.field != remote.field || existing.note != remote.note || newImagePath != existing.imagePath || newThumbPath != existing.thumbnailPath) {
                    localById[remote.id] = existing.copy(
                        field = remote.field.ifBlank { existing.field },
                        note = remote.note.ifBlank { existing.note },
                        imagePath = newImagePath,
                        thumbnailPath = newThumbPath
                    )
                }
            }
        }
        val merged = localById.values.sortedByDescending { it.prediction.timestamp }
        write(merged)
        return added
    }
    @Synchronized fun delete(id: String?) {
        val old = list()
        val remaining = if (id == null) emptyList() else old.filterNot { it.id == id }
        write(remaining)
        val used = remaining.flatMap { listOf(it.imagePath, it.thumbnailPath) }.toSet()
        old.filterNot { it in remaining }.flatMap { listOf(it.imagePath, it.thumbnailPath) }.filterNot { it in used }.forEach { File(it).delete() }
    }
    fun bytes() = dir.listFiles()?.sumOf { it.length() } ?: 0L
}
