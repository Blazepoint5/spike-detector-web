package com.example

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

data class VodHistoryEntry(
    val id: String,
    val vodId: String?,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String,
    val lengthSeconds: Double,
    val importedFileName: String?,
    val analyzedAtMs: Long,
    val messageCount: Int,
    val peakCount: Int,
    val topPeakScore: Double,
    val binFileName: String,
    val rangeStartSec: Int? = null,
    val rangeEndSec: Int? = null,
    val fetchedStartSec: Double? = null,
    val fetchedEndSec: Double? = null
)

class HistoryStore(filesDir: File) {

    private val historyDir = File(filesDir, "history")
    private val indexFile = File(historyDir, "history_index.json")
    private val lock = Any()

    fun loadIndex(): List<VodHistoryEntry> = synchronized(lock) {
        if (!indexFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(indexFile.readText(Charsets.UTF_8))
            val result = ArrayList<VodHistoryEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").takeIf { it.isNotBlank() } ?: continue
                val binName = obj.optString("binFileName", "").takeIf { it.isNotBlank() } ?: continue
                val binFile = File(historyDir, binName)
                if (!binFile.exists() || binFile.length() == 0L) continue
                result.add(
                    VodHistoryEntry(
                        id = id,
                        vodId = obj.optString("vodId", "").takeIf { it.isNotBlank() },
                        title = obj.optString("title", "Untitled VOD"),
                        channelName = obj.optString("channelName", ""),
                        thumbnailUrl = obj.optString("thumbnailUrl", ""),
                        lengthSeconds = obj.optDouble("lengthSeconds", 0.0),
                        importedFileName = obj.optString("importedFileName", "").takeIf { it.isNotBlank() },
                        analyzedAtMs = obj.optLong("analyzedAtMs", 0L),
                        messageCount = obj.optInt("messageCount", 0),
                        peakCount = obj.optInt("peakCount", 0),
                        topPeakScore = obj.optDouble("topPeakScore", 0.0),
                        binFileName = binName,
                        rangeStartSec = if (obj.has("rangeStartSec") && !obj.isNull("rangeStartSec")) obj.optInt("rangeStartSec") else null,
                        rangeEndSec = if (obj.has("rangeEndSec") && !obj.isNull("rangeEndSec")) obj.optInt("rangeEndSec") else null,
                        fetchedStartSec = if (obj.has("fetchedStartSec") && !obj.isNull("fetchedStartSec")) obj.optDouble("fetchedStartSec") else null,
                        fetchedEndSec = if (obj.has("fetchedEndSec") && !obj.isNull("fetchedEndSec")) obj.optDouble("fetchedEndSec") else null
                    )
                )
            }
            result.sortedByDescending { it.analyzedAtMs }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun saveEntry(
        vodInfo: VodInfo?,
        importedFileName: String?,
        chatData: ChatData,
        analysis: Analysis,
        limit: Int
    ): List<VodHistoryEntry> = synchronized(lock) {
        if (!historyDir.exists()) historyDir.mkdirs()

        val id = when {
            vodInfo != null -> "vod_${vodInfo.vodId}"
            !importedFileName.isNullOrBlank() -> "json_${(importedFileName.hashCode().toLong() and 0xffffffffL)}"
            else -> "chat_${System.currentTimeMillis()}"
        }
        val binFileName = "$id.bin"
        val binFile = File(historyDir, binFileName)
        writeBinaryChat(binFile, chatData)

        val newEntry = VodHistoryEntry(
            id = id,
            vodId = vodInfo?.vodId,
            title = vodInfo?.title?.ifBlank { "VOD ${vodInfo.vodId}" }
                ?: importedFileName
                ?: "Local Chat",
            channelName = vodInfo?.channelName.orEmpty(),
            thumbnailUrl = vodInfo?.thumbnailUrl.orEmpty(),
            lengthSeconds = vodInfo?.lengthSeconds ?: analysis.lengthSeconds,
            importedFileName = importedFileName,
            analyzedAtMs = System.currentTimeMillis(),
            messageCount = analysis.messageCount,
            peakCount = analysis.peaks.size,
            topPeakScore = analysis.peaks.maxOfOrNull { it.score } ?: 0.0,
            binFileName = binFileName,
            rangeStartSec = analysis.rangeStartSec,
            rangeEndSec = analysis.rangeEndSec,
            fetchedStartSec = chatData.fetchedStartSec,
            fetchedEndSec = chatData.fetchedEndSec
        )

        val current = loadIndex().filterNot { it.id == id }.toMutableList()
        current.add(0, newEntry)
        return trimAndPersist(current, limit)
    }

    fun applyLimit(limit: Int): List<VodHistoryEntry> = synchronized(lock) {
        val current = loadIndex()
        return trimAndPersist(current, limit)
    }

    fun updateEntryMetadata(
        vodInfo: VodInfo?,
        importedFileName: String?,
        analysis: Analysis
    ): List<VodHistoryEntry> = synchronized(lock) {
        val id = when {
            vodInfo != null -> "vod_${vodInfo.vodId}"
            !importedFileName.isNullOrBlank() -> "json_${(importedFileName.hashCode().toLong() and 0xffffffffL)}"
            else -> return loadIndex()
        }
        val current = loadIndex()
        val updated = current.map { entry ->
            if (entry.id == id) {
                entry.copy(
                    messageCount = analysis.messageCount,
                    peakCount = analysis.peaks.size,
                    topPeakScore = analysis.peaks.maxOfOrNull { it.score } ?: 0.0,
                    rangeStartSec = analysis.rangeStartSec,
                    rangeEndSec = analysis.rangeEndSec
                )
            } else {
                entry
            }
        }
        writeIndex(updated)
        return updated
    }

    fun deleteEntry(id: String): List<VodHistoryEntry> = synchronized(lock) {
        val current = loadIndex()
        val removed = current.filter { it.id == id }
        removed.forEach { File(historyDir, it.binFileName).delete() }
        val remaining = current.filterNot { it.id == id }
        writeIndex(remaining)
        return remaining
    }

    fun loadChatData(entry: VodHistoryEntry): ChatData? = synchronized(lock) {
        val binFile = File(historyDir, entry.binFileName)
        if (!binFile.exists()) return null
        return try {
            DataInputStream(BufferedInputStream(binFile.inputStream(), 16 * 1024)).use { input ->
                val version = input.readInt()
                when (version) {
                    1 -> {
                        val videoLength = input.readDouble()
                        val count = input.readInt().coerceAtLeast(0)
                        val times = DoubleArray(count)
                        for (i in 0 until count) {
                            times[i] = input.readDouble()
                        }
                        ChatData(times, videoLength)
                    }
                    2 -> {
                        val videoLength = input.readDouble()
                        val count = input.readInt().coerceAtLeast(0)
                        val times = DoubleArray(count)
                        for (i in 0 until count) {
                            times[i] = input.readDouble()
                        }
                        val msgCount = input.readInt().coerceAtLeast(0)
                        val messages = ArrayList<ChatMessage>(msgCount)
                        for (i in 0 until msgCount) {
                            val offset = input.readDouble()
                            val userHash = input.readInt()
                            val hasEmote = input.readBoolean()
                            val text = input.readUTF()
                            messages.add(ChatMessage(offset, userHash, hasEmote, text))
                        }
                        ChatData(times, videoLength, messages)
                    }
                    BIN_VERSION -> {
                        val videoLength = input.readDouble()
                        val fetchedStart = input.readDouble().takeIf { it >= 0.0 }
                        val fetchedEnd = input.readDouble().takeIf { it >= 0.0 }
                        val count = input.readInt().coerceAtLeast(0)
                        val times = DoubleArray(count)
                        for (i in 0 until count) {
                            times[i] = input.readDouble()
                        }
                        val msgCount = input.readInt().coerceAtLeast(0)
                        val messages = ArrayList<ChatMessage>(msgCount)
                        for (i in 0 until msgCount) {
                            val offset = input.readDouble()
                            val userHash = input.readInt()
                            val hasEmote = input.readBoolean()
                            val text = input.readUTF()
                            messages.add(ChatMessage(offset, userHash, hasEmote, text))
                        }
                        ChatData(times, videoLength, messages, fetchedStart, fetchedEnd)
                    }
                    else -> null
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun trimAndPersist(entries: List<VodHistoryEntry>, limit: Int): List<VodHistoryEntry> {
        val safeLimit = limit.coerceAtLeast(1)
        val sorted = entries.sortedByDescending { it.analyzedAtMs }
        val kept = sorted.take(safeLimit)
        val evicted = sorted.drop(safeLimit)
        evicted.forEach { File(historyDir, it.binFileName).delete() }
        writeIndex(kept)
        return kept
    }

    private fun writeBinaryChat(dest: File, chatData: ChatData) {
        val tmp = File(historyDir, "${dest.name}.tmp")
        DataOutputStream(BufferedOutputStream(tmp.outputStream(), 16 * 1024)).use { out ->
            out.writeInt(BIN_VERSION)
            out.writeDouble(chatData.videoLength)
            out.writeDouble(chatData.fetchedStartSec ?: -1.0)
            out.writeDouble(chatData.fetchedEndSec ?: -1.0)
            out.writeInt(chatData.times.size)
            for (t in chatData.times) {
                out.writeDouble(t)
            }
            out.writeInt(chatData.messages.size)
            for (m in chatData.messages) {
                out.writeDouble(m.offsetSec)
                out.writeInt(m.userHash)
                out.writeBoolean(m.hasEmote)
                out.writeUTF(m.text.take(200))
            }
        }
        if (dest.exists()) dest.delete()
        tmp.renameTo(dest)
    }

    private fun writeIndex(entries: List<VodHistoryEntry>) {
        if (!historyDir.exists()) historyDir.mkdirs()
        val arr = JSONArray()
        for (e in entries) {
            val obj = JSONObject()
                .put("id", e.id)
                .put("vodId", e.vodId ?: "")
                .put("title", e.title)
                .put("channelName", e.channelName)
                .put("thumbnailUrl", e.thumbnailUrl)
                .put("lengthSeconds", e.lengthSeconds)
                .put("importedFileName", e.importedFileName ?: "")
                .put("analyzedAtMs", e.analyzedAtMs)
                .put("messageCount", e.messageCount)
                .put("peakCount", e.peakCount)
                .put("topPeakScore", e.topPeakScore)
                .put("binFileName", e.binFileName)
            if (e.rangeStartSec != null) obj.put("rangeStartSec", e.rangeStartSec)
            if (e.rangeEndSec != null) obj.put("rangeEndSec", e.rangeEndSec)
            if (e.fetchedStartSec != null) obj.put("fetchedStartSec", e.fetchedStartSec)
            if (e.fetchedEndSec != null) obj.put("fetchedEndSec", e.fetchedEndSec)
            arr.put(obj)
        }
        indexFile.writeText(arr.toString(), Charsets.UTF_8)
    }

    companion object {
        private const val BIN_VERSION = 3
    }
}
