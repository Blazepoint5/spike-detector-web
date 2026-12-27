package com.example

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class SavedClipEntry(
    val id: String,
    val vodId: String,
    val vodTitle: String,
    val channelName: String = "",
    val thumbnailUrl: String,
    val peakLabel: String,
    val aspect: AspectMode,
    val qualityName: String,
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L,
    val sizeBytes: Long,
    val savedAt: Long,
    val mediaStoreUri: String,
    val reencodedFallback: Boolean = false,
    val exportPath: String = ""
)

class SavedClipsStore(filesDir: File) {

    private val savedDir = File(filesDir, "saved_clips")
    private val indexFile = File(savedDir, "saved_index.json")
    private val lock = Any()

    fun loadEntries(): List<SavedClipEntry> = synchronized(lock) {
        if (!indexFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(indexFile.readText(Charsets.UTF_8))
            val result = ArrayList<SavedClipEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").takeIf { it.isNotBlank() } ?: continue
                val uri = obj.optString("mediaStoreUri", "").takeIf { it.isNotBlank() } ?: continue
                val aspectStr = obj.optString("aspect", AspectMode.LANDSCAPE.name)
                val aspect = runCatching { AspectMode.valueOf(aspectStr) }.getOrDefault(AspectMode.LANDSCAPE)
                result.add(
                    SavedClipEntry(
                        id = id,
                        vodId = obj.optString("vodId", ""),
                        vodTitle = obj.optString("vodTitle", "Twitch VOD"),
                        channelName = obj.optString("channelName", ""),
                        thumbnailUrl = obj.optString("thumbnailUrl", ""),
                        peakLabel = obj.optString("peakLabel", "Clip"),
                        aspect = aspect,
                        qualityName = obj.optString("qualityName", ""),
                        width = obj.optInt("width", 0),
                        height = obj.optInt("height", 0),
                        durationMs = obj.optLong("durationMs", 0L),
                        sizeBytes = obj.optLong("sizeBytes", 0L),
                        savedAt = obj.optLong("savedAt", 0L),
                        mediaStoreUri = uri,
                        reencodedFallback = obj.optBoolean("reencodedFallback", false),
                        exportPath = obj.optString("exportPath", "")
                    )
                )
            }
            result.sortedByDescending { it.savedAt }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun addEntry(entry: SavedClipEntry): List<SavedClipEntry> = synchronized(lock) {
        val current = loadEntries().filterNot { it.id == entry.id }.toMutableList()
        current.add(0, entry)
        writeIndex(current)
        return current
    }

    fun addEntries(entries: List<SavedClipEntry>): List<SavedClipEntry> = synchronized(lock) {
        if (entries.isEmpty()) return loadEntries()
        val newIds = entries.map { it.id }.toSet()
        val current = loadEntries().filterNot { it.id in newIds }.toMutableList()
        current.addAll(0, entries.sortedByDescending { it.savedAt })
        writeIndex(current)
        return current
    }

    fun removeEntry(id: String): List<SavedClipEntry> = synchronized(lock) {
        val remaining = loadEntries().filterNot { it.id == id }
        writeIndex(remaining)
        return remaining
    }

    fun removeEntries(ids: Set<String>): List<SavedClipEntry> = synchronized(lock) {
        if (ids.isEmpty()) return loadEntries()
        val remaining = loadEntries().filterNot { it.id in ids }
        writeIndex(remaining)
        return remaining
    }

    private fun writeIndex(entries: List<SavedClipEntry>) {
        if (!savedDir.exists()) savedDir.mkdirs()
        val arr = JSONArray()
        for (e in entries) {
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("vodId", e.vodId)
                    .put("vodTitle", e.vodTitle)
                    .put("channelName", e.channelName)
                    .put("thumbnailUrl", e.thumbnailUrl)
                    .put("peakLabel", e.peakLabel)
                    .put("aspect", e.aspect.name)
                    .put("qualityName", e.qualityName)
                    .put("width", e.width)
                    .put("height", e.height)
                    .put("durationMs", e.durationMs)
                    .put("sizeBytes", e.sizeBytes)
                    .put("savedAt", e.savedAt)
                    .put("mediaStoreUri", e.mediaStoreUri)
                    .put("reencodedFallback", e.reencodedFallback)
                    .put("exportPath", e.exportPath)
            )
        }
        val tmp = File(savedDir, "saved_index.json.tmp")
        tmp.writeText(arr.toString(), Charsets.UTF_8)
        if (indexFile.exists()) indexFile.delete()
        tmp.renameTo(indexFile)
    }
}
