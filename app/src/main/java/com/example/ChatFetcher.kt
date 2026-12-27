package com.example

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max

data class VodInfo(
    val vodId: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String,
    val lengthSeconds: Double
)

data class ChatFetchResult(
    val vodInfo: VodInfo,
    val chatData: ChatData
)

object ChatFetcher {
    private const val GQL = "https://gql.twitch.tv/gql"
    private const val CHAT_CLIENT_ID = "kd1unb4b3q4t58fwlpcbzcbnm76a8fp"
    private const val WEB_CLIENT_ID = "kimne78kx3ncx6brgo4mv6wki5h1ko"
    private const val HASH = "b70a3591ff0f4e0313d126c6a1502d79a1c02baebb288227c582044aa76adf6a"
    private val SPACE_REGEX = Regex("\\s+")

    fun parseVodId(input: String): String {
        val s = input.trim()
        Regex("videos/(\\d+)").find(s)?.let { return it.groupValues[1] }
        if (s.isNotEmpty() && s.all { it.isDigit() }) {
            if (s.length > 12) {
                throw IllegalArgumentException("That looks like two VOD IDs stuck together. Clear the box and paste one.")
            }
            return s
        }
        throw IllegalArgumentException("Could not find a VOD id in: $input")
    }

    private fun commentBody(vodId: String, offsetSec: Int?, cursor: String?): String {
        val vars = JSONObject().put("videoID", vodId)
        if (cursor == null) {
            vars.put("contentOffsetSeconds", offsetSec ?: 0)
        } else {
            vars.put("cursor", cursor)
        }
        return JSONObject()
            .put("operationName", "VideoCommentsByOffsetOrCursor")
            .put("variables", vars)
            .put(
                "extensions", JSONObject().put(
                    "persistedQuery", JSONObject().put("version", 1).put("sha256Hash", HASH)
                )
            )
            .toString()
    }

    private fun post(payload: String, clientId: String): String {
        val c = URL(GQL).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15000
            c.readTimeout = 20000
            c.setRequestProperty("Client-ID", clientId)
            c.setRequestProperty("Content-Type", "application/json")
            c.doOutput = true
            c.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw IOException("HTTP $code: ${text.take(300)}")
            return text
        } finally {
            c.disconnect()
        }
    }

    private fun <T> withRetry(isCancelled: () -> Boolean = { false }, block: () -> T): T {
        var attempt = 0
        while (true) {
            if (isCancelled()) throw IllegalStateException("Cancelled")
            try {
                return block()
            } catch (e: IOException) {
                if (++attempt > 10) throw e
                Thread.sleep(500L * attempt)
            }
        }
    }

    private fun parseRoot(text: String): JSONObject {
        val t = text.trim()
        return if (t.startsWith("[")) JSONArray(t).getJSONObject(0) else JSONObject(t)
    }

    fun fetchVodInfo(vodLinkOrId: String, isCancelled: () -> Boolean = { false }): VodInfo {
        val vodId = parseVodId(vodLinkOrId)
        val query = "query{video(id:\"$vodId\"){title,thumbnailURLs(height:360,width:640),lengthSeconds,owner{displayName}}}"
        val payload = JSONObject().put("query", query).put("variables", JSONObject()).toString()
        val root = parseRoot(withRetry(isCancelled) { post(payload, WEB_CLIENT_ID) })
        if (root.has("errors")) {
            throw IllegalStateException("Twitch error: " + root.getJSONArray("errors").toString().take(300))
        }
        val video = root.optJSONObject("data")?.optJSONObject("video")
            ?: throw IllegalStateException("VOD not found (expired, deleted or sub-only)")
        val title = video.optString("title", "Untitled VOD")
        val length = video.optDouble("lengthSeconds", 0.0)
        val channel = video.optJSONObject("owner")?.optString("displayName", "") ?: ""
        val thumbs = video.optJSONArray("thumbnailURLs")
        val thumbUrl = if (thumbs != null && thumbs.length() > 0) thumbs.optString(0, "") else ""
        return VodInfo(vodId, title, channel, thumbUrl, length)
    }

    private data class SliceMsg(val id: String, val msg: ChatMessage)

    private fun fetchSlice(
        vodId: String,
        startSec: Int,
        minAllowedSec: Double,
        stopAfterSec: Double,
        hasUpperBound: Boolean,
        isCancelled: () -> Boolean,
        onPageCount: (Int, Double) -> Unit
    ): List<SliceMsg> {
        val out = ArrayList<SliceMsg>()
        var cursor: String? = null
        var nullCount = 0

        while (true) {
            if (isCancelled()) throw IllegalStateException("Cancelled")
            val body = commentBody(vodId, if (cursor == null) startSec else null, cursor)
            val root = parseRoot(withRetry(isCancelled) { post(body, CHAT_CLIENT_ID) })
            if (root.has("errors")) {
                throw IllegalStateException("Twitch error: " + root.getJSONArray("errors").toString().take(300))
            }
            val video = root.optJSONObject("data")?.optJSONObject("video")
                ?: throw IllegalStateException("VOD not found (expired, deleted or sub-only)")

            val comments = video.optJSONObject("comments")
            val edges = comments?.optJSONArray("edges")
            if (comments == null || edges == null) {
                if (++nullCount > 10) throw IllegalStateException("Twitch kept returning empty chat pages")
                Thread.sleep(100L * nullCount)
                continue
            }
            nullCount = 0
            if (edges.length() == 0) break

            var addedInPage = 0
            var lastOffset = 0.0
            var reachedEnd = false

            for (i in 0 until edges.length()) {
                val e = edges.getJSONObject(i)
                val cur = e.optString("cursor", "")
                if (cur.isNotEmpty()) cursor = cur
                val node = e.optJSONObject("node") ?: continue
                if (node.isNull("commenter")) continue
                if (!node.has("contentOffsetSeconds")) continue

                val offset = node.getDouble("contentOffsetSeconds")
                lastOffset = offset
                if (hasUpperBound && offset > stopAfterSec) {
                    reachedEnd = true
                    break
                }
                if (offset < minAllowedSec) continue

                val userId = node.optJSONObject("commenter")?.optString("id", "") ?: ""
                var hasEmote = false
                val frags = node.optJSONObject("message")?.optJSONArray("fragments")
                val text = if (frags != null && frags.length() > 0) {
                    val sb = StringBuilder()
                    for (j in 0 until frags.length()) {
                        val f = frags.optJSONObject(j) ?: continue
                        if (!f.isNull("emote")) hasEmote = true
                        sb.append(f.optString("text", ""))
                    }
                    sb.toString().trim().replace(SPACE_REGEX, " ").take(100)
                } else ""

                val id = node.optString("id", "")
                out.add(SliceMsg(id, ChatMessage(offset, userId.hashCode(), hasEmote, text)))
                addedInPage++
            }

            if (addedInPage > 0) onPageCount(addedInPage, lastOffset)
            if (reachedEnd) break

            val hasNext = comments.optJSONObject("pageInfo")?.optBoolean("hasNextPage", false) ?: false
            if (!hasNext || cursor == null) break
        }
        return out
    }

    fun fetchChatWithInfo(
        vodLinkOrId: String,
        rangeStartSec: Int? = null,
        rangeEndSec: Int? = null,
        onProgress: (Int, Double) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): ChatFetchResult {
        val info = fetchVodInfo(vodLinkOrId, isCancelled)
        val totalLen = info.lengthSeconds

        val hasBoundedStart = rangeStartSec != null && rangeStartSec > 0
        val hasBoundedEnd = rangeEndSec != null && (totalLen <= 0.0 || rangeEndSec.toDouble() < totalLen - 1.0)
        val fetchStart = if (hasBoundedStart) {
            rangeStartSec!!.toDouble().coerceIn(0.0, max(0.0, totalLen - 1.0))
        } else {
            0.0
        }
        val fetchEnd = if (rangeEndSec != null) {
            val upperLimit = if (totalLen > 0.0) totalLen else max(fetchStart + 1.0, rangeEndSec.toDouble())
            rangeEndSec.toDouble().coerceIn(fetchStart + 1.0, max(fetchStart + 1.0, upperLimit))
        } else {
            totalLen
        }
        val isPartial = hasBoundedStart || hasBoundedEnd
        val spanLen = if (fetchEnd > fetchStart) (fetchEnd - fetchStart) else totalLen

        val workerCount = when {
            spanLen <= 300.0 -> 1
            spanLen <= 1800.0 -> 3
            spanLen <= 7200.0 -> 5
            else -> 8
        }

        val collectedCount = AtomicInteger(0)
        val progressLock = Any()
        var maxOffsetSeen = fetchStart

        val reportProgress: (Int, Double) -> Unit = { delta, offset ->
            val total = collectedCount.addAndGet(delta)
            val maxOff = synchronized(progressLock) {
                if (offset > maxOffsetSeen) maxOffsetSeen = offset
                maxOffsetSeen
            }
            onProgress(total, maxOff)
        }

        val allSlices: List<List<SliceMsg>>
        if (workerCount == 1) {
            allSlices = listOf(
                fetchSlice(
                    vodId = info.vodId,
                    startSec = fetchStart.toInt(),
                    minAllowedSec = fetchStart,
                    stopAfterSec = if (hasBoundedEnd) fetchEnd else Double.POSITIVE_INFINITY,
                    hasUpperBound = hasBoundedEnd,
                    isCancelled = isCancelled,
                    onPageCount = reportProgress
                )
            )
        } else {
            val step = spanLen / workerCount
            val pool = Executors.newFixedThreadPool(workerCount)
            try {
                val tasks = (0 until workerCount).map { idx ->
                    val rawStart = (fetchStart + idx * step).toInt()
                    val startSec = if (idx == 0) fetchStart.toInt() else max(fetchStart.toInt(), rawStart - 2)
                    val isLast = (idx == workerCount - 1)
                    val hasUpper = !isLast || hasBoundedEnd
                    val stopAfter = when {
                        isLast && hasBoundedEnd -> fetchEnd
                        isLast -> Double.POSITIVE_INFINITY
                        else -> (fetchStart + (idx + 1) * step) + 2.0
                    }
                    Callable {
                        fetchSlice(
                            vodId = info.vodId,
                            startSec = startSec,
                            minAllowedSec = fetchStart,
                            stopAfterSec = stopAfter,
                            hasUpperBound = hasUpper,
                            isCancelled = isCancelled,
                            onPageCount = reportProgress
                        )
                    }
                }
                val futures = pool.invokeAll(tasks)
                allSlices = futures.map { it.get() }
            } catch (e: Exception) {
                pool.shutdownNow()
                val cause = e.cause ?: e
                if (cause is RuntimeException) throw cause
                throw IllegalStateException(cause.message ?: "Chat fetch failed", cause)
            } finally {
                pool.shutdownNow()
            }
        }

        val seenIds = HashMap<String, ChatMessage>(collectedCount.get().coerceAtLeast(64))
        val noIdMsgs = ArrayList<ChatMessage>()
        for (slice in allSlices) {
            for (s in slice) {
                if (hasBoundedEnd && s.msg.offsetSec > fetchEnd) continue
                if (hasBoundedStart && s.msg.offsetSec < fetchStart) continue
                if (s.id.isNotEmpty()) {
                    seenIds[s.id] = s.msg
                } else {
                    noIdMsgs.add(s.msg)
                }
            }
        }

        val totalSize = seenIds.size + noIdMsgs.size
        if (totalSize == 0) {
            val rangeHint = if (isPartial) " in ${SpikeDetector.hms(fetchStart)} – ${SpikeDetector.hms(fetchEnd)}" else ""
            throw IllegalStateException("No chat messages found for VOD ${info.vodId}$rangeHint")
        }

        val merged = ArrayList<ChatMessage>(totalSize)
        merged.addAll(seenIds.values)
        merged.addAll(noIdMsgs)
        merged.sortBy { it.offsetSec }

        val times = DoubleArray(totalSize) { merged[it].offsetSec }
        return ChatFetchResult(
            vodInfo = info,
            chatData = ChatData(
                times = times,
                videoLength = totalLen,
                messages = merged,
                fetchedStartSec = if (isPartial) fetchStart else null,
                fetchedEndSec = if (isPartial) fetchEnd else null
            )
        )
    }

    fun fetchChat(
        vodLinkOrId: String,
        onProgress: (Int, Double) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): ChatData {
        return fetchChatWithInfo(vodLinkOrId, onProgress = onProgress, isCancelled = isCancelled).chatData
    }
}
