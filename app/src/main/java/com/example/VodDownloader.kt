package com.example

import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class VodQuality(
    val name: String,
    val groupId: String,
    val resolution: String,
    val fps: Double,
    val bandwidth: Int,
    val codecs: String,
    val url: String
)

data class DownloadedSegment(
    val dir: File,
    val playlistFile: File,
    val vodId: String,
    val qualityName: String,
    val requestedStartSec: Double,
    val requestedEndSec: Double,
    val actualStartSec: Double,
    val actualEndSec: Double,
    val clipStartMs: Long,
    val clipEndMs: Long,
    val chunkCount: Int,
    val totalBytes: Long,
    val isFmp4: Boolean,
    val resolution: String = "",
    val codecs: String = "",
    val discontinuities: Int = 0,
    val distinctInits: Int = 0
)

object VodDownloader {
    private const val GQL = "https://gql.twitch.tv/gql"
    private const val CLIENT_ID = "kimne78kx3ncx6brgo4mv6wki5h1ko"

    private val ATTR_REGEX = Regex("""([A-Z0-9-]+)=("([^"]*)"|([^,]*))""")
    private val HEIGHT_REGEX = Regex("""(\d{3,4})p""")

    private data class MediaSeg(
        val index: Int,
        val duration: Double,
        val startSec: Double,
        val endSec: Double,
        val url: String,
        val mapUrl: String?,
        val discontinuityBefore: Boolean
    )

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun httpPost(url: String, body: String, headers: Map<String, String> = emptyMap()): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15000
            c.readTimeout = 20000
            c.setRequestProperty("Content-Type", "application/json")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.doOutput = true
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw IOException("HTTP $code: ${text.take(300)}")
            return text
        } finally {
            c.disconnect()
        }
    }

    private fun httpGetText(url: String): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "GET"
            c.connectTimeout = 15000
            c.readTimeout = 25000
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            return code to text
        } finally {
            c.disconnect()
        }
    }

    private fun httpDownloadFile(url: String, dest: File, isCancelled: () -> Boolean): Long {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "GET"
            c.connectTimeout = 15000
            c.readTimeout = 30000
            val code = c.responseCode
            if (code !in 200..299) {
                val err = c.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                throw IOException("HTTP $code downloading segment: ${err.take(200)}")
            }
            var total = 0L
            val buf = ByteArray(16 * 1024)
            c.inputStream.use { input ->
                dest.outputStream().use { output ->
                    while (true) {
                        if (isCancelled()) throw IllegalStateException("Cancelled")
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        total += n
                    }
                }
            }
            return total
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
                if (++attempt > 5) throw e
                Thread.sleep(700L * attempt)
            }
        }
    }

    private fun parseAttrs(line: String): Map<String, String> {
        val map = HashMap<String, String>()
        for (m in ATTR_REGEX.findAll(line)) {
            val key = m.groupValues[1]
            val valQuoted = m.groupValues[3]
            val valRaw = m.groupValues[4]
            map[key] = if (m.groupValues[2].startsWith("\"")) valQuoted else valRaw
        }
        return map
    }

    private fun getPlaybackToken(vodId: String): Pair<String, String> {
        val query = "query PlaybackAccessToken_Template(\$login: String!, \$isLive: Boolean!, \$vodID: ID!, \$isVod: Boolean!, \$playerType: String!) { " +
            "streamPlaybackAccessToken(channelName: \$login, params: {platform: \"web\", playerBackend: \"mediaplayer\", playerType: \$playerType}) @include(if: \$isLive) { value signature __typename } " +
            "videoPlaybackAccessToken(id: \$vodID, params: {platform: \"web\", playerBackend: \"mediaplayer\", playerType: \$playerType}) @include(if: \$isVod) { value signature __typename }}"

        val payload = JSONObject()
            .put("operationName", "PlaybackAccessToken_Template")
            .put("query", query)
            .put(
                "variables", JSONObject()
                    .put("isLive", false)
                    .put("login", "")
                    .put("isVod", true)
                    .put("vodID", vodId)
                    .put("playerType", "embed")
            )
            .toString()

        val resp = withRetry { httpPost(GQL, payload, mapOf("Client-ID" to CLIENT_ID)) }
        val root = JSONObject(resp)
        if (root.has("errors")) {
            throw IllegalStateException("Twitch error: " + root.getJSONArray("errors").toString().take(300))
        }
        val tok = root.optJSONObject("data")?.optJSONObject("videoPlaybackAccessToken")
            ?: throw IllegalStateException("No playback token for VOD $vodId (deleted, expired, or private)")
        val value = tok.optString("value", "")
        val sig = tok.optString("signature", "")
        if (value.isEmpty() || sig.isEmpty()) {
            throw IllegalStateException("Empty playback token for VOD $vodId")
        }
        return value to sig
    }

    fun fetchQualities(vodLinkOrId: String): List<VodQuality> {
        val vodId = ChatFetcher.parseVodId(vodLinkOrId)
        val (token, sig) = getPlaybackToken(vodId)
        val masterUrl = "https://usher.ttvnw.net/vod/v2/$vodId.m3u8" +
            "?sig=${enc(sig)}&token=${enc(token)}" +
            "&allow_source=true&allow_audio_only=false&include_unavailable=true" +
            "&platform=web&player_backend=mediaplayer&playlist_include_framerate=true" +
            "&supported_codecs=h265,h264"

        val (code, m3u8) = withRetry { httpGetText(masterUrl) }
        if (code == 403 && (m3u8.contains("vod_manifest_restricted") || m3u8.contains("unauthorized_entitlements"))) {
            throw IllegalStateException("Sub-only VOD (requires subscriber authorization)")
        }
        if (code !in 200..299) {
            throw IOException("HTTP $code fetching master playlist: ${m3u8.take(250)}")
        }

        val mediaNames = HashMap<String, String>()
        val qualities = ArrayList<VodQuality>()
        val lines = m3u8.lines()
        var pendingStreamAttrs: Map<String, String>? = null

        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXT-X-MEDIA:") -> {
                    val attrs = parseAttrs(line.removePrefix("#EXT-X-MEDIA:"))
                    if (attrs["TYPE"] == "VIDEO") {
                        val gid = attrs["GROUP-ID"] ?: ""
                        val name = attrs["NAME"] ?: gid
                        if (gid.isNotEmpty()) mediaNames[gid] = name
                    }
                }
                line.startsWith("#EXT-X-STREAM-INF:") -> {
                    pendingStreamAttrs = parseAttrs(line.removePrefix("#EXT-X-STREAM-INF:"))
                }
                !line.startsWith("#") && pendingStreamAttrs != null -> {
                    val attrs = pendingStreamAttrs
                    pendingStreamAttrs = null
                    val gid = attrs["VIDEO"] ?: ""
                    if (gid == "audio_only") continue
                    val res = attrs["RESOLUTION"] ?: ""
                    val bw = attrs["BANDWIDTH"]?.toIntOrNull() ?: 0
                    val fps = attrs["FRAME-RATE"]?.toDoubleOrNull() ?: 0.0
                    val codecs = attrs["CODECS"] ?: ""
                    val name = mediaNames[gid] ?: if (res.isNotEmpty()) res else gid
                    qualities.add(VodQuality(name, gid, res, fps, bw, codecs, line))
                }
            }
        }

        if (qualities.isEmpty()) {
            throw IllegalStateException("No video qualities found in VOD playlist")
        }
        qualities.sortWith(
            compareByDescending<VodQuality> { it.groupId == "chunked" || it.name.contains("source", ignoreCase = true) }
                .thenByDescending { it.bandwidth }
        )
        return qualities
    }

    // Picks a lightweight 360p/480p HLS variant for instant pre-clip streaming preview
    fun pickPreviewQuality(qualities: List<VodQuality>): VodQuality {
        return qualities.firstOrNull { it.resolution.endsWith("x360") || it.name.contains("360") }
            ?: qualities.firstOrNull { it.resolution.endsWith("x480") || it.name.contains("480") }
            ?: qualities.last()
    }

    private fun matchQuality(qualities: List<VodQuality>, preferred: String?): VodQuality {
        if (preferred.isNullOrBlank()) return qualities.first()
        val p = preferred.trim()
        qualities.firstOrNull {
            it.groupId.equals(p, true) || it.name.equals(p, true) || it.resolution.equals(p, true)
        }?.let { return it }
        qualities.firstOrNull {
            it.name.contains(p, true) ||
                (it.resolution.isNotEmpty() && p.contains(it.resolution, true)) ||
                (it.groupId.isNotEmpty() && p.contains(it.groupId, true))
        }?.let { return it }
        val h = HEIGHT_REGEX.find(p.lowercase())?.groupValues?.get(1)
        if (h != null) {
            qualities.firstOrNull {
                it.resolution.endsWith("x$h") || it.name.contains(h) || it.groupId.contains(h)
            }?.let { return it }
        }
        return qualities.first()
    }

    fun downloadMoment(
        vodLinkOrId: String,
        startSec: Double,
        endSec: Double,
        outDir: File,
        preferredQuality: String? = null,
        onProgress: (doneChunks: Int, totalChunks: Int, bytes: Long) -> Unit = { _, _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): DownloadedSegment {
        require(endSec > startSec) { "endSec ($endSec) must be > startSec ($startSec)" }
        val vodId = ChatFetcher.parseVodId(vodLinkOrId)
        val qualities = fetchQualities(vodId)
        val quality = matchQuality(qualities, preferredQuality)

        if (isCancelled()) throw IllegalStateException("Cancelled")
        val (code, mediaM3u8) = withRetry(isCancelled) { httpGetText(quality.url) }
        if (code !in 200..299) {
            throw IOException("HTTP $code fetching media playlist: ${mediaM3u8.take(250)}")
        }

        val baseUrl = URL(quality.url)
        var targetDuration = 10
        var version = 6
        var currentMapUrl: String? = null
        var pendingDiscontinuity = false
        var pendingDuration: Double? = null
        var cursorSec = 0.0
        val segments = ArrayList<MediaSeg>()

        for (raw in mediaM3u8.lines()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXT-X-VERSION:") -> {
                    version = line.removePrefix("#EXT-X-VERSION:").trim().toIntOrNull() ?: version
                }
                line.startsWith("#EXT-X-TARGETDURATION:") -> {
                    targetDuration = line.removePrefix("#EXT-X-TARGETDURATION:").trim().toIntOrNull() ?: targetDuration
                }
                line.startsWith("#EXT-X-KEY:") -> {
                    val attrs = parseAttrs(line.removePrefix("#EXT-X-KEY:"))
                    val method = attrs["METHOD"] ?: "NONE"
                    if (method != "NONE") {
                        throw IllegalStateException("Encrypted VOD segments ($method) are not supported")
                    }
                }
                line.startsWith("#EXT-X-MAP:") -> {
                    val attrs = parseAttrs(line.removePrefix("#EXT-X-MAP:"))
                    val uri = attrs["URI"]
                    if (!uri.isNullOrEmpty()) {
                        currentMapUrl = URL(baseUrl, uri).toString()
                    }
                }
                line == "#EXT-X-DISCONTINUITY" -> {
                    pendingDiscontinuity = true
                }
                line.startsWith("#EXTINF:") -> {
                    pendingDuration = line.removePrefix("#EXTINF:").substringBefore(",").trim().toDoubleOrNull()
                }
                !line.startsWith("#") && pendingDuration != null -> {
                    val dur = pendingDuration
                    pendingDuration = null
                    val segUrl = URL(baseUrl, line).toString()
                    segments.add(
                        MediaSeg(
                            index = segments.size,
                            duration = dur,
                            startSec = cursorSec,
                            endSec = cursorSec + dur,
                            url = segUrl,
                            mapUrl = currentMapUrl,
                            discontinuityBefore = pendingDiscontinuity
                        )
                    )
                    pendingDiscontinuity = false
                    cursorSec += dur
                }
            }
        }

        if (segments.isEmpty()) throw IllegalStateException("No segments found in media playlist")
        val selected = segments.filter { it.endSec > startSec && it.startSec < endSec }
        if (selected.isEmpty()) {
            throw IllegalStateException("Time range ${startSec}s..${endSec}s is outside VOD duration (${cursorSec.toInt()}s)")
        }

        if (outDir.exists()) {
            outDir.listFiles()?.forEach { it.delete() }
        } else {
            outDir.mkdirs()
        }

        val uniqueMaps = selected.mapNotNull { it.mapUrl }.distinct()
        val mapFileNames = HashMap<String, String>()
        var totalBytes = 0L
        val totalToDownload = uniqueMaps.size + selected.size
        var doneCount = 0

        uniqueMaps.forEachIndexed { idx, mapUrl ->
            val name = "init_$idx.mp4"
            val dest = File(outDir, name)
            totalBytes += withRetry(isCancelled) { httpDownloadFile(mapUrl, dest, isCancelled) }
            mapFileNames[mapUrl] = name
            doneCount++
            onProgress(doneCount, totalToDownload, totalBytes)
        }

        val isFmp4 = uniqueMaps.isNotEmpty()
        val localSegNames = ArrayList<String>(selected.size)

        selected.forEachIndexed { i, seg ->
            val pathPart = URL(seg.url).path
            val ext = when {
                pathPart.endsWith(".mp4", ignoreCase = true) -> "mp4"
                pathPart.endsWith(".m4s", ignoreCase = true) -> "m4s"
                else -> "ts"
            }
            val name = "seg_%04d.%s".format(i, ext)
            val dest = File(outDir, name)
            totalBytes += withRetry(isCancelled) { httpDownloadFile(seg.url, dest, isCancelled) }
            localSegNames.add(name)
            doneCount++
            onProgress(doneCount, totalToDownload, totalBytes)
        }

        val playlistFile = File(outDir, "playlist.m3u8")
        val sb = StringBuilder()
        sb.append("#EXTM3U\n")
        sb.append("#EXT-X-VERSION:$version\n")
        sb.append("#EXT-X-TARGETDURATION:$targetDuration\n")
        sb.append("#EXT-X-MEDIA-SEQUENCE:0\n")
        sb.append("#EXT-X-PLAYLIST-TYPE:VOD\n")
        var activeMap: String? = null
        selected.forEachIndexed { i, seg ->
            if (i > 0 && seg.discontinuityBefore) {
                sb.append("#EXT-X-DISCONTINUITY\n")
            }
            if (seg.mapUrl != null && seg.mapUrl != activeMap) {
                activeMap = seg.mapUrl
                sb.append("#EXT-X-MAP:URI=\"${mapFileNames[seg.mapUrl]}\"\n")
            }
            sb.append("#EXTINF:${"%.3f".format(java.util.Locale.US, seg.duration)},\n")
            sb.append("${localSegNames[i]}\n")
        }
        sb.append("#EXT-X-ENDLIST\n")
        playlistFile.writeText(sb.toString(), Charsets.UTF_8)

        val actualStart = selected.first().startSec
        val actualEnd = selected.last().endSec
        val clipStartMs = ((startSec - actualStart).coerceAtLeast(0.0) * 1000.0).toLong()
        val clipEndMs = ((endSec - actualStart).coerceAtMost(actualEnd - actualStart) * 1000.0).toLong()

        return DownloadedSegment(
            dir = outDir,
            playlistFile = playlistFile,
            vodId = vodId,
            qualityName = quality.name.ifEmpty { quality.resolution },
            requestedStartSec = startSec,
            requestedEndSec = endSec,
            actualStartSec = actualStart,
            actualEndSec = actualEnd,
            clipStartMs = clipStartMs,
            clipEndMs = clipEndMs,
            chunkCount = selected.size,
            totalBytes = totalBytes,
            isFmp4 = isFmp4,
            resolution = quality.resolution,
            codecs = quality.codecs,
            discontinuities = selected.count { it.discontinuityBefore },
            distinctInits = uniqueMaps.size
        )
    }
}
