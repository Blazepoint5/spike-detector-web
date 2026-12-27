package com.example

import android.util.JsonReader
import android.util.JsonToken
import java.io.InputStream
import java.io.InputStreamReader
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class ChatMessage(
    val offsetSec: Double,
    val userHash: Int,
    val hasEmote: Boolean,
    val text: String
)

class ChatData(
    val times: DoubleArray,
    val videoLength: Double,
    val messages: List<ChatMessage> = emptyList(),
    val fetchedStartSec: Double? = null,
    val fetchedEndSec: Double? = null
)

class Peak(
    val t: Int,
    val msgs: Int,
    val score: Double,
    val start: Int,
    val end: Int,
    val tag: String = "",
    val topWords: String = ""
)

class Analysis(
    val messageCount: Int,
    val lengthSeconds: Double,
    val counts: IntArray,
    val peaks: List<Peak>,
    val totalMessageCount: Int = messageCount,
    val rangeStartSec: Int? = null,
    val rangeEndSec: Int? = null
)

object SpikeDetector {

    private val SPACE_REGEX = Regex("\\s+")
    private val TOKEN_SPLIT = Regex("[^a-z0-9']+")

    private val GIVEAWAY_PHRASES = listOf(
        "giveaway", "pick me", "choose me", "me pls", "please me", "hope i win",
        "good luck", "gl everyone", "gl all", "my user", "username", "roblox",
        "count me", "entered", "free robux", "drop your"
    )
    private val CLIP_IT_PHRASES = listOf("clip it", "clip that", "clipped", "clipp")
    private val FUNNY_WORDS = setOf(
        "kekw", "lul", "lulw", "omegalul", "lmao", "lmfao", "haha", "hahaha",
        "hahahaha", "icant", "pepelaugh", "4head", "dead", "crying", "hilarious"
    )
    private val HYPE_WORDS = setOf(
        "pog", "poggers", "pogu", "pogchamp", "holy", "insane", "crazy", "noway",
        "omg", "wtf", "goat", "clutch", "cinema", "peak", "w", "ww", "www", "wwww",
        "fire", "goated", "unreal", "legendary", "massive", "huge"
    )
    private val SHOCK_WORDS = setOf(
        "monkas", "monkaw", "huh", "ayo", "ayoo", "nah", "bruh", "rip", "oof",
        "scuffed", "pepehands", "notlikethis", "l", "ll", "lll", "f", "cooked", "yikes", "bro",
        "no", "noo", "nooo", "noooo"
    )
    private val REACTION_WORDS = FUNNY_WORDS + HYPE_WORDS + SHOCK_WORDS + setOf("clip", "clipped", "yes", "no way", "lets go")
    private val STOP_WORDS = setOf(
        "the", "and", "that", "this", "for", "you", "are", "was", "with", "have",
        "not", "but", "what", "just", "its", "it's", "your", "can", "all", "get",
        "out", "got", "how", "why", "she", "him", "his", "her", "they", "them",
        "from", "into", "about", "like", "here", "there", "when", "who", "did",
        "does", "will", "been", "has", "had", "one", "two", "too", "very"
    )

    // Arrival waves / raids: "hi", "hiii", "hello chat", "hey guys", "hi kreek", "o7"
    private val GREET_CORE = Regex("^(h+i+|h+e+y+|he+l+o+|hola|o7|gm|gn|wb|welcome)[!.,]*$")
    private val GREET_FILLER = setOf("chat", "guys", "everyone", "all", "boys", "fam", "again", "back")

    private fun isGreeting(norm: String): Boolean {
        val toks = norm.split(' ').filter { it.isNotEmpty() }
        if (toks.isEmpty() || toks.size > 3) return false
        if (!toks.any { GREET_CORE.matches(it) }) return false
        if (toks.any { it in REACTION_WORDS }) return false
        val unknown = toks.count { !GREET_CORE.matches(it) && it !in GREET_FILLER }
        return unknown <= 1 // allows "hi kreek"
    }

    fun readChat(input: InputStream): ChatData {
        val messages = ArrayList<ChatMessage>()
        var videoLength = 0.0
        JsonReader(InputStreamReader(input, Charsets.UTF_8).buffered()).use { r ->
            r.beginObject()
            while (r.hasNext()) {
                when (r.nextName()) {
                    "comments" -> {
                        r.beginArray()
                        while (r.hasNext()) {
                            r.beginObject()
                            var offset = -1.0
                            var userHash = 0
                            var body = ""
                            var hasEmote = false
                            while (r.hasNext()) {
                                when (r.nextName()) {
                                    "content_offset_seconds" -> {
                                        if (r.peek() == JsonToken.NUMBER) offset = r.nextDouble() else r.skipValue()
                                    }
                                    "commenter" -> {
                                        if (r.peek() == JsonToken.BEGIN_OBJECT) {
                                            r.beginObject()
                                            while (r.hasNext()) {
                                                val k = r.nextName()
                                                if ((k == "_id" || k == "id") && r.peek() == JsonToken.STRING) {
                                                    userHash = r.nextString().hashCode()
                                                } else r.skipValue()
                                            }
                                            r.endObject()
                                        } else r.skipValue()
                                    }
                                    "message" -> {
                                        if (r.peek() == JsonToken.BEGIN_OBJECT) {
                                            r.beginObject()
                                            while (r.hasNext()) {
                                                when (r.nextName()) {
                                                    "body" -> {
                                                        if (r.peek() == JsonToken.STRING) {
                                                            body = r.nextString().trim().replace(SPACE_REGEX, " ").take(100)
                                                        } else r.skipValue()
                                                    }
                                                    "fragments" -> {
                                                        if (r.peek() == JsonToken.BEGIN_ARRAY) {
                                                            r.beginArray()
                                                            while (r.hasNext()) {
                                                                if (r.peek() == JsonToken.BEGIN_OBJECT) {
                                                                    r.beginObject()
                                                                    while (r.hasNext()) {
                                                                        if (r.nextName() == "emoticon" && r.peek() != JsonToken.NULL) {
                                                                            hasEmote = true
                                                                            r.skipValue()
                                                                        } else r.skipValue()
                                                                    }
                                                                    r.endObject()
                                                                } else r.skipValue()
                                                            }
                                                            r.endArray()
                                                        } else r.skipValue()
                                                    }
                                                    else -> r.skipValue()
                                                }
                                            }
                                            r.endObject()
                                        } else r.skipValue()
                                    }
                                    else -> r.skipValue()
                                }
                            }
                            r.endObject()
                            if (offset >= 0.0) {
                                messages.add(ChatMessage(offset, userHash, hasEmote, body))
                            }
                        }
                        r.endArray()
                    }
                    "video" -> {
                        if (r.peek() == JsonToken.BEGIN_OBJECT) {
                            r.beginObject()
                            while (r.hasNext()) {
                                if (r.nextName() == "length" && r.peek() == JsonToken.NUMBER) {
                                    videoLength = r.nextDouble()
                                } else r.skipValue()
                            }
                            r.endObject()
                        } else r.skipValue()
                    }
                    else -> r.skipValue()
                }
            }
            r.endObject()
        }
        if (messages.isEmpty()) {
            throw IllegalStateException("No chat messages found. Is this a TwitchDownloader chat .json?")
        }
        val times = DoubleArray(messages.size) { messages[it].offsetSec }
        return ChatData(times, videoLength, messages)
    }

    private fun medianDouble(a: DoubleArray, from: Int, toExclusive: Int): Double {
        if (from >= toExclusive) return 0.0
        val s = a.copyOfRange(from, toExclusive)
        s.sort()
        return s[s.size / 2]
    }

    private fun isSpamOrGiveaway(norm: String): Boolean {
        if (norm.isEmpty()) return false
        if (norm.startsWith("!")) return true
        if (norm == "im in" || norm == "i'm in") return true
        if (norm == "me" || norm == "mememe" || norm == "y" || norm == "n") return true
        if (norm.length <= 3 && norm.all { it.isDigit() }) return true
        if (norm.length == 1 && norm[0] in 'a'..'z' && norm != "w" && norm != "l" && norm != "f") return true
        if (norm.startsWith("@") && !norm.contains(' ')) return true
        return GIVEAWAY_PHRASES.any { norm.contains(it) }
    }

    private fun hasCapsOrPunctEnergy(raw: String): Boolean {
        if (raw.contains("!!") || raw.contains("??")) return true
        var letters = 0
        var upper = 0
        for (c in raw) {
            if (c.isLetter()) {
                letters++
                if (c.isUpperCase()) upper++
            }
        }
        return letters >= 4 && upper.toDouble() / letters >= 0.7
    }

    private fun containsReaction(norm: String): Boolean {
        if (norm.contains("no way") || norm.contains("let's go") || norm.contains("lets go")) return true
        if (norm.contains("💀") || norm.contains("😂") || norm.contains("🤣") || norm.contains("😭") ||
            norm.contains("🔥") || norm.contains("😱") || norm.contains("🤯") || norm.contains("😨")
        ) return true
        for (tok in norm.split(TOKEN_SPLIT)) {
            if (tok in REACTION_WORDS) return true
        }
        return false
    }

    private fun summarizePeak(msgs: List<ChatMessage>): Pair<String, String> {
        if (msgs.isEmpty()) return "" to ""
        var funny = 0
        var hype = 0
        var shock = 0
        var clipIt = 0
        var spam = 0
        var greet = 0
        val phraseCounts = HashMap<String, Int>()

        for (m in msgs) {
            val raw = m.text
            val norm = raw.lowercase().trim()
            if (norm.isEmpty()) continue
            if (isSpamOrGiveaway(norm)) {
                spam++
                continue
            }
            if (isGreeting(norm)) {
                greet++
                continue // keep greetings out of the top-words list
            }
            if (CLIP_IT_PHRASES.any { norm.contains(it) }) clipIt++
            if (norm.contains("💀") || norm.contains("😂") || norm.contains("🤣") || norm.contains("😭")) funny++
            if (norm.contains("🔥") || norm.contains("😱") || norm.contains("🤯") || norm.contains("🐐")) hype++
            if (norm.contains("😨") || norm.contains("😳")) shock++
            if (norm.contains("no way") || norm.contains("lets go") || norm.contains("let's go")) hype++

            for (tok in norm.split(TOKEN_SPLIT)) {
                if (tok.isEmpty()) continue
                when (tok) {
                    in FUNNY_WORDS -> funny++
                    in HYPE_WORDS -> hype++
                    in SHOCK_WORDS -> shock++
                }
                if (tok.length >= 2 && tok !in STOP_WORDS && !tok.all { it.isDigit() }) {
                    phraseCounts[tok] = (phraseCounts[tok] ?: 0) + 1
                }
            }
        }

        val tag = when {
            spam > msgs.size * 0.6 -> "🎁 Giveaway"
            greet > msgs.size * 0.4 -> "👋 Greetings"
            clipIt >= 3 -> "🎬 Clip It"
            funny >= hype && funny >= shock && funny >= 3 -> "😂 Funny"
            shock > hype && shock >= 3 -> "🤯 Shock"
            hype >= 3 -> "🔥 Hype"
            else -> "💬 Burst"
        }

        val topWords = phraseCounts.entries
            .sortedByDescending { it.value }
            .take(3)
            .joinToString(" · ") { it.key.uppercase() }

        return tag to topWords
    }

    fun findPeaks(
        chat: ChatData,
        bucket: Int = 10,
        top: Int = 5,
        before: Int = 20,
        after: Int = 10,
        gap: Int = 90,
        smartFilter: Boolean = true,
        maxGap: Int = 0,
        rangeStartSec: Int? = null,
        rangeEndSec: Int? = null,
        clampToRange: Boolean = true
    ): Analysis {
        val times = chat.times
        val rawLength = times.fold(chat.videoLength) { m, t -> max(m, t) }
        val length = max(rawLength, (rangeEndSec ?: 0).toDouble())
        val size = (ceil(length / bucket).toInt() + 1).coerceAtLeast(1)
        val counts = IntArray(size)
        for (t in times) {
            if (t < 0) continue
            val b = floor(t / bucket).toInt().coerceIn(0, size - 1)
            counts[b]++
        }

        val hasRange = rangeStartSec != null || rangeEndSec != null
        val effectiveRangeStart = rangeStartSec?.coerceIn(0, max(0, length.toInt()))
        val effectiveRangeEnd = rangeEndSec?.coerceIn((effectiveRangeStart ?: 0) + 1, max((effectiveRangeStart ?: 0) + 1, ceil(length).toInt()))
        val boundsStartSec = effectiveRangeStart ?: 0
        val boundsEndSec = effectiveRangeEnd ?: ceil(length).toInt().coerceAtLeast(boundsStartSec + 1)

        // Restrict rolling baseline window to populated/fetched data bounds so unfetched 0.0 regions
        // don't artificially collapse the median and inflate boundary scores.
        val dataStartBucket = chat.fetchedStartSec?.let {
            floor(it / bucket).toInt().coerceIn(0, size - 1)
        } ?: 0
        val dataEndBucket = chat.fetchedEndSec?.let {
            floor(it / bucket).toInt().coerceIn(dataStartBucket, size - 1)
        } ?: (size - 1)

        val useSmart = smartFilter && chat.messages.isNotEmpty()
        val effective = DoubleArray(size) { counts[it].toDouble() }
        val bucketsMsgs: Array<ArrayList<ChatMessage>>? = if (useSmart) Array(size) { ArrayList() } else null

        if (useSmart && bucketsMsgs != null) {
            for (m in chat.messages) {
                if (m.offsetSec < 0) continue
                val b = floor(m.offsetSec / bucket).toInt().coerceIn(0, size - 1)
                bucketsMsgs[b].add(m)
            }

            for (i in 0 until size) {
                val list = bucketsMsgs[i]
                if (list.isEmpty()) {
                    effective[i] = 0.0
                    continue
                }
                val total = list.size
                val users = HashSet<Int>(total)
                val normFreq = HashMap<String, Int>()
                var spamCount = 0
                var greetCount = 0
                var organicCount = 0
                var clipItCount = 0
                var emoteCount = 0

                for (m in list) {
                    if (m.userHash != 0) users.add(m.userHash)
                    if (m.hasEmote) emoteCount++
                    val norm = m.text.lowercase().trim()
                    if (norm.isNotEmpty()) {
                        normFreq[norm] = (normFreq[norm] ?: 0) + 1
                    }
                    if (isSpamOrGiveaway(norm)) {
                        spamCount++
                    } else if (isGreeting(norm)) {
                        greetCount++
                    } else {
                        val isClip = CLIP_IT_PHRASES.any { norm.contains(it) }
                        if (isClip) clipItCount++
                        if (isClip || m.hasEmote || hasCapsOrPunctEnergy(m.text) || containsReaction(norm)) {
                            organicCount++
                        }
                    }
                }

                val uniqueN = if (users.isNotEmpty()) users.size.toDouble() else total.toDouble()
                val basePeople = 0.8 * uniqueN + 0.2 * total

                val spamRatio = spamCount.toDouble() / total
                val spamFactor = (1.0 - 0.85 * spamRatio).coerceAtLeast(0.10)

                // Arrival wave: 25%+ greetings is basically a raid, not a moment
                val greetRatio = greetCount.toDouble() / total
                val greetFactor = (1.0 - 3.0 * greetRatio).coerceAtLeast(0.15)

                val organicRatio = organicCount.toDouble() / total
                val clipBoost = (clipItCount.toDouble() / total).coerceAtMost(0.6)
                val organicBoost = 1.0 + 0.8 * organicRatio + 0.6 * clipBoost

                // Clone spam or polls/votes: a few identical non-reaction messages dominate
                var clonePenalty = 1.0
                if (total >= 6) {
                    val top3 = normFreq.entries.sortedByDescending { it.value }.take(3)
                    val emoteRatio = emoteCount.toDouble() / total
                    val reactive = top3.any { containsReaction(it.key) }
                    val top1Share = (top3.firstOrNull()?.value ?: 0).toDouble() / total
                    val top3Share = top3.sumOf { it.value }.toDouble() / total
                    if (!reactive && emoteRatio < 0.15 &&
                        (top1Share >= 0.35 || (total >= 8 && top3Share >= 0.6))
                    ) {
                        clonePenalty = 0.2
                    }
                }

                effective[i] = basePeople * spamFactor * greetFactor * organicBoost * clonePenalty
            }
        }

        val around = (300.0 / bucket).roundToInt()
        val score = DoubleArray(size) { i ->
            val windowMin = if (hasRange && chat.fetchedStartSec != null) max(dataStartBucket, floor(boundsStartSec.toDouble() / bucket).toInt()) else dataStartBucket
            val windowMax = if (hasRange && chat.fetchedEndSec != null) min(dataEndBucket, floor(boundsEndSec.toDouble() / bucket).toInt()) else dataEndBucket
            val from = max(windowMin, i - around)
            val to = min(windowMax + 1, i + around + 1).coerceAtLeast(from + 1)
            effective[i] / (medianDouble(effective, from, to) + 1.0)
        }

        fun isBucketInTimeframe(idx: Int): Boolean {
            if (!hasRange) return true
            val bucketStart = idx * bucket
            val bucketEnd = bucketStart + bucket
            return if (boundsEndSec - boundsStartSec < bucket) {
                bucketEnd > boundsStartSec && bucketStart < boundsEndSec
            } else {
                bucketStart in boundsStartSec..boundsEndSec
            }
        }

        val order = counts.indices
            .filter { isBucketInTimeframe(it) }
            .sortedByDescending { score[it] }
        val selectedBuckets = ArrayList<Int>()
        for (i in order) {
            if (selectedBuckets.size >= top) break
            val t = i * bucket
            if (counts[i] < 5) continue
            if (useSmart && effective[i] < 3.0) continue
            if (selectedBuckets.any { abs(it * bucket - t) < gap }) continue
            selectedBuckets.add(i)
        }

        // Guarantee maxGap coverage across long quiet stretches if requested (maxGap > 0)
        val activeSpanSec = boundsEndSec - boundsStartSec
        if (maxGap > gap && activeSpanSec > maxGap) {
            var guard = 0
            while (guard++ < 50) {
                val sortedT = selectedBuckets.map { it * bucket }.sorted()
                val intervals = ArrayList<Pair<Int, Int>>()
                var prev = boundsStartSec
                for (pt in sortedT) {
                    if (pt - prev > maxGap) intervals.add(prev to pt)
                    prev = pt
                }
                if (boundsEndSec - prev > maxGap) intervals.add(prev to boundsEndSec)
                if (intervals.isEmpty()) break

                var added = false
                for ((a, b) in intervals) {
                    val best = order.firstOrNull { idx ->
                        val t = idx * bucket
                        t in (a + gap)..(b - gap) &&
                            counts[idx] >= 5 &&
                            (!useSmart || effective[idx] >= 3.0) &&
                            selectedBuckets.none { abs(it * bucket - t) < gap }
                    }
                    if (best != null) {
                        selectedBuckets.add(best)
                        added = true
                    }
                }
                if (!added) break
            }
        }

        selectedBuckets.sort()
        val peaks = selectedBuckets.map { i ->
            val t = i * bucket
            val rawS = max(0, t - before)
            val rawE = max(rawS + 1, t + after)
            val s: Int
            val e: Int
            if (hasRange && clampToRange) {
                val minAllowed = effectiveRangeStart ?: 0
                val maxAllowed = effectiveRangeEnd ?: Int.MAX_VALUE
                val clampedS = rawS.coerceIn(minAllowed, max(minAllowed, maxAllowed - 1))
                val clampedE = rawE.coerceIn(clampedS + 1, max(clampedS + 1, maxAllowed))
                s = clampedS
                e = clampedE
            } else {
                s = rawS
                e = rawE
            }
            val (tag, words) = if (useSmart && bucketsMsgs != null) {
                val windowMsgs = ArrayList<ChatMessage>()
                val fromB = max(0, floor(s.toDouble() / bucket).toInt())
                val toB = min(size - 1, floor(e.toDouble() / bucket).toInt())
                for (bi in fromB..toB) windowMsgs.addAll(bucketsMsgs[bi])
                summarizePeak(windowMsgs)
            } else "" to ""
            Peak(t, counts[i], Math.round(score[i] * 10) / 10.0, s, e, tag, words)
        }

        val inRangeMsgCount = if (!hasRange) {
            times.size
        } else {
            val lo = (effectiveRangeStart ?: 0).toDouble()
            val hi = (effectiveRangeEnd ?: Int.MAX_VALUE).toDouble()
            times.count { it >= lo && it <= hi }
        }

        return Analysis(
            messageCount = inRangeMsgCount,
            lengthSeconds = length,
            counts = counts,
            peaks = peaks,
            totalMessageCount = times.size,
            rangeStartSec = effectiveRangeStart,
            rangeEndSec = effectiveRangeEnd
        )
    }

    // Keyword search over chat. Returns best-first (rank order), not time order.
    fun searchKeywords(
        chat: ChatData,
        query: String,
        bucket: Int = 10,
        top: Int = 15,
        before: Int = 20,
        after: Int = 10,
        gap: Int = 60,
        minUsers: Int = 2,
        rangeStartSec: Int? = null,
        rangeEndSec: Int? = null,
        clampToRange: Boolean = true
    ): List<Peak> {
        if (chat.messages.isEmpty()) return emptyList()
        val terms = query.lowercase().split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        if (terms.isEmpty()) return emptyList()

        val rawLength = chat.times.fold(chat.videoLength) { m, t -> max(m, t) }
        val length = max(rawLength, (rangeEndSec ?: 0).toDouble())
        val size = (ceil(length / bucket).toInt() + 1).coerceAtLeast(1)
        val totals = IntArray(size)
        val hitCount = IntArray(size)
        val hitUsers = HashMap<Int, HashSet<Int>>()
        val samples = HashMap<Int, ArrayList<String>>()

        val hasRange = rangeStartSec != null || rangeEndSec != null
        val effectiveStart = rangeStartSec?.coerceIn(0, max(0, length.toInt()))
        val effectiveEnd = rangeEndSec?.coerceIn((effectiveStart ?: 0) + 1, max((effectiveStart ?: 0) + 1, ceil(length).toInt()))
        val boundsStartSec = effectiveStart ?: 0
        val boundsEndSec = effectiveEnd ?: ceil(length).toInt().coerceAtLeast(boundsStartSec + 1)

        fun isPlain(t: String) = t.all { it in 'a'..'z' || it in '0'..'9' || it == '\'' }

        chat.messages.forEachIndexed { idx, m ->
            if (m.offsetSec < 0) return@forEachIndexed
            if (hasRange && (m.offsetSec < boundsStartSec.toDouble() || m.offsetSec > boundsEndSec.toDouble())) {
                return@forEachIndexed
            }
            val b = floor(m.offsetSec / bucket).toInt().coerceIn(0, size - 1)
            totals[b]++
            val norm = m.text.lowercase()
            val tokens = norm.split(TOKEN_SPLIT).filter { it.isNotEmpty() }
            val hit = terms.any { term ->
                if (isPlain(term)) {
                    tokens.any { it == term || (term.length >= 4 && it.startsWith(term)) }
                } else norm.contains(term)
            }
            if (hit) {
                hitCount[b]++
                hitUsers.getOrPut(b) { HashSet() }.add(if (m.userHash != 0) m.userHash else -idx - 1)
                val s = samples.getOrPut(b) { ArrayList() }
                if (s.size < 3 && m.text !in s) s.add(m.text.take(24))
            }
        }

        val scored = hitUsers.entries
            .filter { (b, users) ->
                val t = b * bucket
                val inBounds = if (!hasRange) true else if (boundsEndSec - boundsStartSec < bucket) {
                    (t + bucket) > boundsStartSec && t < boundsEndSec
                } else {
                    t in boundsStartSec..boundsEndSec
                }
                inBounds && users.size >= minUsers
            }
            .map { (b, users) ->
                val share = hitCount[b].toDouble() / max(1, totals[b])
                b to users.size * (0.5 + share)
            }
            .sortedByDescending { it.second }

        val peaks = ArrayList<Peak>()
        for ((b, sc) in scored) {
            if (peaks.size >= top) break
            val t = b * bucket
            if (peaks.any { abs(it.t - t) < gap }) continue
            val rawS = max(0, t - before)
            val rawE = max(rawS + 1, t + after)
            val s: Int
            val e: Int
            if (hasRange && clampToRange) {
                val minAllowed = effectiveStart ?: 0
                val maxAllowed = effectiveEnd ?: Int.MAX_VALUE
                s = rawS.coerceIn(minAllowed, max(minAllowed, maxAllowed - 1))
                e = rawE.coerceIn(s + 1, max(s + 1, maxAllowed))
            } else {
                s = rawS
                e = rawE
            }
            peaks.add(
                Peak(
                    t, hitCount[b], Math.round(sc * 10) / 10.0,
                    s, e,
                    "🔎 ${hitUsers[b]!!.size} users",
                    samples[b]?.joinToString(" · ") ?: ""
                )
            )
        }
        return peaks
    }

    // Add inside object SpikeDetector (new function, nothing else changes)
    fun suggestBucket(
        chat: ChatData,
        rangeStartSec: Int? = null,
        rangeEndSec: Int? = null
    ): Int {
        val fullLength = chat.times.fold(chat.videoLength) { m, t -> max(m, t) }
        if (fullLength <= 0.0) return 10

        val effectiveStart = rangeStartSec?.toDouble()?.coerceIn(0.0, fullLength)
            ?: chat.fetchedStartSec?.coerceIn(0.0, fullLength)
            ?: 0.0
        val effectiveEnd = rangeEndSec?.toDouble()?.coerceIn(effectiveStart + 1.0, max(effectiveStart + 1.0, fullLength))
            ?: chat.fetchedEndSec?.coerceIn(effectiveStart + 1.0, max(effectiveStart + 1.0, fullLength))
            ?: fullLength

        val spanSec = (effectiveEnd - effectiveStart).coerceAtLeast(1.0)
        val countInSpan = if (effectiveStart <= 0.0 && effectiveEnd >= fullLength - 1.0) {
            chat.times.size
        } else {
            chat.times.count { it >= effectiveStart && it <= effectiveEnd }
        }
        val perMin = countInSpan / (spanSec / 60.0)
        return when {
            perMin >= 20 -> 10   // busy chat (KreekCraft is ~38/min)
            perMin >= 10 -> 20
            perMin >= 5 -> 30
            else -> 40
        }
    }

    fun hms(seconds: Double): String {
        val s = max(0L, Math.round(seconds))
        return "${s / 3600}:${((s / 60) % 60).toString().padStart(2, '0')}:${(s % 60).toString().padStart(2, '0')}"
    }

    private fun fmt(x: Double) = if (x % 1.0 == 0.0) x.toLong().toString() else x.toString()

    fun report(a: Analysis, bucket: Int = 10): String {
        val sb = StringBuilder()
        sb.append("${a.messageCount} chat messages, ${hms(a.lengthSeconds)} of stream\n\n")
        a.peaks.forEachIndexed { k, p ->
            val extra = if (p.tag.isNotEmpty()) "  [${p.tag}]" else ""
            sb.append("#${k + 1}  ${hms(p.t.toDouble())}  ${p.msgs} msgs in ${bucket}s  (${fmt(p.score)}x)$extra  -> clip ${hms(p.start.toDouble())} to ${hms(p.end.toDouble())}\n")
        }
        return sb.toString()
    }
}
