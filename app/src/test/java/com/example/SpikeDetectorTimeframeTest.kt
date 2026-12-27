package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpikeDetectorTimeframeTest {

    @Test
    fun parseFlexibleTimestamp_supportsAllFormats() {
        assertEquals(4860, parseFlexibleTimestamp("1:21:00"))
        assertEquals(4860, parseFlexibleTimestamp("1h 21m"))
        assertEquals(4860, parseFlexibleTimestamp("1h21m"))
        assertEquals(4860, parseFlexibleTimestamp("h1 m21"))
        assertEquals(4860, parseFlexibleTimestamp("4860"))
        assertEquals(11700, parseFlexibleTimestamp("3h 15m"))
        assertEquals(11710, parseFlexibleTimestamp("h3 m15 s10"))
        assertEquals(460, parseFlexibleTimestamp("07:40"))
        assertEquals(95, parseFlexibleTimestamp("1m 35s"))
        assertNull(parseFlexibleTimestamp(""))
        assertNull(parseFlexibleTimestamp("abc"))
        assertNull(parseFlexibleTimestamp("1h 2h"))
        assertNull(parseFlexibleTimestamp("1x 2y"))
    }

    @Test
    fun formatCompactDuration_formatsCleanly() {
        assertEquals("1h 21m", formatCompactDuration(4860))
        assertEquals("1h 54m", formatCompactDuration(11700 - 4860))
        assertEquals("1m 35s", formatCompactDuration(95))
        assertEquals("0s", formatCompactDuration(0))
    }

    @Test
    fun timeframeRange_isBoundedInside_handlesFullAndPartialChat() {
        val fullChat = ChatData(
            times = doubleArrayOf(10.0, 5000.0),
            videoLength = 18000.0
        )
        assertTrue(TimeframeRange(4860, 11700).isBoundedInside(fullChat))
        assertTrue(TimeframeRange(null, null).isBoundedInside(fullChat))

        val partialChat = ChatData(
            times = doubleArrayOf(4860.0, 9000.0),
            videoLength = 18000.0,
            fetchedStartSec = 4860.0,
            fetchedEndSec = 11700.0
        )
        assertTrue(TimeframeRange(4860, 11700).isBoundedInside(partialChat))
        assertTrue(TimeframeRange(5400, 10800).isBoundedInside(partialChat))
        assertFalse(TimeframeRange(3600, 11700).isBoundedInside(partialChat))
        assertFalse(TimeframeRange(4860, 12600).isBoundedInside(partialChat))
        assertFalse(TimeframeRange(null, null).isBoundedInside(partialChat))
    }

    @Test
    fun findPeaks_filtersToTimeframeAndClampsEdges() {
        // 5-hour VOD (18000s) with huge outer spikes at 600s and 16000s,
        // and moderate spikes inside [1:21:00 = 4860s .. 3:15:00 = 11700s]
        val times = ArrayList<Double>()
        val msgs = ArrayList<ChatMessage>()
        fun addBurst(centerSec: Int, count: Int, text: String) {
            for (i in 0 until count) {
                val t = (centerSec + (i % 5)).toDouble()
                times.add(t)
                msgs.add(ChatMessage(offsetSec = t, userHash = i + 1, hasEmote = true, text = text))
            }
        }

        // Steady baseline across 5h
        for (s in 0 until 18000 step 30) {
            times.add(s.toDouble())
            msgs.add(ChatMessage(offsetSec = s.toDouble(), userHash = (s % 50) + 1000, hasEmote = false, text = "chatting"))
        }

        // Huge spikes OUTSIDE [4860, 11700]
        addBurst(600, 80, "KEKW")
        addBurst(16000, 90, "POG")

        // Spikes INSIDE [4860, 11700], including one right at boundary 4860s
        addBurst(4860, 30, "insane pog")
        addBurst(8000, 40, "lmao kekw")

        val chat = ChatData(
            times = times.toDoubleArray(),
            videoLength = 18000.0,
            messages = msgs
        )

        val clamped = SpikeDetector.findPeaks(
            chat = chat,
            bucket = 10,
            top = 5,
            before = 20,
            after = 10,
            gap = 90,
            smartFilter = true,
            rangeStartSec = 4860,
            rangeEndSec = 11700,
            clampToRange = true
        )

        assertEquals(4860, clamped.rangeStartSec)
        assertEquals(11700, clamped.rangeEndSec)
        assertTrue(clamped.peaks.isNotEmpty())
        assertTrue(clamped.peaks.all { it.t in 4860..11700 })
        assertTrue(clamped.peaks.all { it.start >= 4860 && it.end <= 11700 && it.end > it.start })
        assertTrue(clamped.messageCount < clamped.totalMessageCount)

        // When clampToRange = false, the boundary peak at 4860s keeps its pre-roll before 4860
        val unclamped = SpikeDetector.findPeaks(
            chat = chat,
            bucket = 10,
            top = 5,
            before = 20,
            after = 10,
            gap = 90,
            smartFilter = true,
            rangeStartSec = 4860,
            rangeEndSec = 11700,
            clampToRange = false
        )
        val boundaryPeak = unclamped.peaks.firstOrNull { it.t == 4860 }
        assertTrue(boundaryPeak != null && boundaryPeak.start == 4840)
    }

    @Test
    fun findPeaks_partialFetchDoesNotInflateBoundaryScoresFromLeadingZeros() {
        // Simulate partial fetch where only [4860..11700] has chat data inside an 18000s VOD.
        // Every bucket inside [4860..11700] has uniform density (~6 msgs / 10s), so score shouldn't spike wildly at 4860s.
        val times = ArrayList<Double>()
        for (s in 4860..11700 step 2) {
            times.add(s.toDouble())
        }
        val partialChat = ChatData(
            times = times.toDoubleArray(),
            videoLength = 18000.0,
            fetchedStartSec = 4860.0,
            fetchedEndSec = 11700.0
        )

        val analysis = SpikeDetector.findPeaks(
            chat = partialChat,
            bucket = 10,
            top = 5,
            smartFilter = false,
            rangeStartSec = 4860,
            rangeEndSec = 11700,
            clampToRange = true
        )
        val edgePeak = analysis.peaks.firstOrNull { it.t == 4860 }
        if (edgePeak != null) {
            // 5 msgs/10s divided by (median 5 + 1) = ~0.8x, NOT 5 / (0 + 1) = 5.0x
            assertTrue("Expected edge score < 2.0, got ${edgePeak.score}", edgePeak.score < 2.0)
        }
    }

    @Test
    fun searchKeywords_respectsTimeframeBoundsAndClamps() {
        val msgs = listOf(
            ChatMessage(offsetSec = 100.0, userHash = 1, hasEmote = false, text = "kekw"),
            ChatMessage(offsetSec = 102.0, userHash = 2, hasEmote = false, text = "kekw"),
            ChatMessage(offsetSec = 4865.0, userHash = 1, hasEmote = false, text = "kekw"),
            ChatMessage(offsetSec = 4867.0, userHash = 2, hasEmote = false, text = "kekw"),
            ChatMessage(offsetSec = 15000.0, userHash = 1, hasEmote = false, text = "kekw"),
            ChatMessage(offsetSec = 15002.0, userHash = 2, hasEmote = false, text = "kekw")
        )
        val chat = ChatData(
            times = msgs.map { it.offsetSec }.toDoubleArray(),
            videoLength = 18000.0,
            messages = msgs
        )

        val results = SpikeDetector.searchKeywords(
            chat = chat,
            query = "kekw",
            bucket = 10,
            before = 20,
            after = 10,
            rangeStartSec = 4860,
            rangeEndSec = 11700,
            clampToRange = true
        )

        assertEquals(1, results.size)
        assertEquals(4860, results.first().t)
        assertEquals(4860, results.first().start)
        assertTrue(results.first().end <= 11700)
    }

    @Test
    fun suggestBucket_usesActiveTimeframeSpanInsteadOfFullVod() {
        // 5-hour VOD (18000s), but chat is busy only in [4860..4980] (2 minutes with 60 msgs = 30/min)
        val times = DoubleArray(60) { 4860.0 + it * 2.0 }
        val chat = ChatData(times = times, videoLength = 18000.0)

        // Full VOD rate is 60 / 300min = 0.2/min -> 40s
        assertEquals(40, SpikeDetector.suggestBucket(chat))
        // Timeframe rate in [4860..4980] is 60 / 2min = 30/min -> 10s
        assertEquals(10, SpikeDetector.suggestBucket(chat, rangeStartSec = 4860, rangeEndSec = 4980))
    }
}
