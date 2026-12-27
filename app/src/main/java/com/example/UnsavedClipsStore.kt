package com.example

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class UnsavedClipEntry(
    val jobId: String,
    val vodId: String,
    val vodTitle: String,
    val channelName: String,
    val thumbnailUrl: String,
    val clipLabel: String,
    val aspect: AspectMode,
    val qualityName: String,
    val filePath: String,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val sizeBytes: Long,
    val createdAtMs: Long,
    val reencodedFallback: Boolean = false,
    val exportPath: String = ""
)

class UnsavedClipsStore(filesDir: File) {

    val clipsDir = File(filesDir, "unsaved_clips")
    private val indexFile = File(clipsDir, "unsaved_index.json")
    private val lock = Any()

    fun outputFileForJob(jobId: String): File {
        if (!clipsDir.exists()) clipsDir.mkdirs()
        return File(clipsDir, "$jobId.mp4")
    }

    fun loadEntries(): List<UnsavedClipEntry> = synchronized(lock) {
        if (!indexFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(indexFile.readText(Charsets.UTF_8))
            val result = ArrayList<UnsavedClipEntry>(arr.length())
            var pruned = false
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val filePath = obj.optString("filePath", "")
                val file = File(filePath)
                if (filePath.isBlank() || !file.exists() || file.length() == 0L) {
                    pruned = true
                    continue
                }
                val aspectStr = obj.optString("aspect", AspectMode.LANDSCAPE.name)
                val aspect = runCatching { AspectMode.valueOf(aspectStr) }.getOrDefault(AspectMode.LANDSCAPE)
                result.add(
                    UnsavedClipEntry(
                        jobId = obj.optString("jobId", ""),
                        vodId = obj.optString("vodId", ""),
                        vodTitle = obj.optString("vodTitle", "Twitch VOD"),
                        channelName = obj.optString("channelName", ""),
                        thumbnailUrl = obj.optString("thumbnailUrl", ""),
                        clipLabel = obj.optString("clipLabel", "Clip"),
                        aspect = aspect,
                        qualityName = obj.optString("qualityName", ""),
                        filePath = filePath,
                        width = obj.optInt("width", 0),
                        height = obj.optInt("height", 0),
                        durationMs = obj.optLong("durationMs", 0L),
                        sizeBytes = obj.optLong("sizeBytes", file.length()),
                        createdAtMs = obj.optLong("createdAtMs", 0L),
                        reencodedFallback = obj.optBoolean("reencodedFallback", false),
                        exportPath = obj.optString("exportPath", "")
                    )
                )
            }
            val sorted = result.sortedByDescending { it.createdAtMs }
            if (pruned) {
                writeIndex(sorted)
            }
            sorted
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun addEntry(entry: UnsavedClipEntry): List<UnsavedClipEntry> = synchronized(lock) {
        val current = loadEntries().filterNot { it.jobId == entry.jobId }.toMutableList()
        current.add(0, entry)
        writeIndex(current)
        return current
    }

    fun removeEntry(jobId: String, deleteFile: Boolean = true): List<UnsavedClipEntry> = synchronized(lock) {
        val current = loadEntries()
        if (deleteFile) {
            current.firstOrNull { it.jobId == jobId }?.let {
                File(it.filePath).delete()
            }
        }
        val remaining = current.filterNot { it.jobId == jobId }
        writeIndex(remaining)
        return remaining
    }

    fun removeAll(jobIds: Set<String>, deleteFiles: Boolean = true): List<UnsavedClipEntry> = synchronized(lock) {
        val current = loadEntries()
        if (deleteFiles) {
            current.filter { it.jobId in jobIds }.forEach {
                File(it.filePath).delete()
            }
        }
        val remaining = current.filterNot { it.jobId in jobIds }
        writeIndex(remaining)
        return remaining
    }

    private fun writeIndex(entries: List<UnsavedClipEntry>) {
        if (!clipsDir.exists()) clipsDir.mkdirs()
        val arr = JSONArray()
        for (e in entries) {
            arr.put(
                JSONObject()
                    .put("jobId", e.jobId)
                    .put("vodId", e.vodId)
                    .put("vodTitle", e.vodTitle)
                    .put("channelName", e.channelName)
                    .put("thumbnailUrl", e.thumbnailUrl)
                    .put("clipLabel", e.clipLabel)
                    .put("aspect", e.aspect.name)
                    .put("qualityName", e.qualityName)
                    .put("filePath", e.filePath)
                    .put("width", e.width)
                    .put("height", e.height)
                    .put("durationMs", e.durationMs)
                    .put("sizeBytes", e.sizeBytes)
                    .put("createdAtMs", e.createdAtMs)
                    .put("reencodedFallback", e.reencodedFallback)
                    .put("exportPath", e.exportPath)
            )
        }
        indexFile.writeText(arr.toString(), Charsets.UTF_8)
    }
}
