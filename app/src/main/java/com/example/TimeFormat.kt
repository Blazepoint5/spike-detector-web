package com.example

// Accepts "19:07:40", "07:40", or plain seconds "68860". Returns seconds or null if invalid.
fun parseTimestamp(input: String): Int? {
    val parts = input.trim().split(':')
    if (parts.isEmpty() || parts.size > 3) return null
    if (parts.any { it.isEmpty() || !it.all(Char::isDigit) }) return null
    val n = parts.map { it.toLongOrNull() ?: return null }
    val total = when (n.size) {
        1 -> n[0]
        2 -> n[0] * 60 + n[1]
        else -> n[0] * 3600 + n[1] * 60 + n[2]
    }
    return if (total <= Int.MAX_VALUE) total.toInt() else null
}

// 68860 -> "19:07:40"
fun formatTimestamp(totalSec: Int): String {
    val s = totalSec.coerceAtLeast(0)
    return "${s / 3600}:${((s / 60) % 60).toString().padStart(2, '0')}:${(s % 60).toString().padStart(2, '0')}"
}

/**
 * Formats seconds cleanly for human timeframe readouts, e.g. 4860 -> "1h 21m", 95 -> "1m 35s".
 */
fun formatCompactDuration(totalSec: Int): String {
    val s = totalSec.coerceAtLeast(0)
    val h = s / 3600
    val m = (s / 60) % 60
    val sec = s % 60
    return buildList {
        if (h > 0) add("${h}h")
        if (m > 0) add("${m}m")
        if (sec > 0 || isEmpty()) add("${sec}s")
    }.joinToString(" ")
}

private val SUFFIX_HMS_TOKEN = Regex("(\\d+)\\s*([hms])")
private val PREFIX_HMS_TOKEN = Regex("([hms])\\s*(\\d+)")
private val FULL_SUFFIX_HMS = Regex("^\\s*(?:\\d+\\s*[hms]\\s*)+$")
private val FULL_PREFIX_HMS = Regex("^\\s*(?:[hms]\\s*\\d+\\s*)+$")

/**
 * Flexible timestamp parser for timeframe fields.
 * Supports:
 * - "1:21:00", "07:40", "4860"
 * - "1h 21m", "1h21m30s", "3h 15m", "45m", "90s"
 * - "h1 m21", "h3 m15 s10"
 */
fun parseFlexibleTimestamp(input: String): Int? {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return null

    parseTimestamp(trimmed)?.let { return it }

    val lower = trimmed.lowercase()
    val hasUnitLetter = lower.any { it == 'h' || it == 'm' || it == 's' }
    if (!hasUnitLetter) return null

    val isSuffix = FULL_SUFFIX_HMS.matches(lower)
    val isPrefix = !isSuffix && FULL_PREFIX_HMS.matches(lower)
    if (!isSuffix && !isPrefix) return null

    var total = 0L
    val seenUnits = HashSet<Char>(3)
    val matches = if (isSuffix) SUFFIX_HMS_TOKEN.findAll(lower) else PREFIX_HMS_TOKEN.findAll(lower)
    for (m in matches) {
        val valueStr = if (isSuffix) m.groupValues[1] else m.groupValues[2]
        val unit = (if (isSuffix) m.groupValues[2] else m.groupValues[1])[0]
        val value = valueStr.toLongOrNull() ?: return null
        if (!seenUnits.add(unit)) return null
        total += when (unit) {
            'h' -> value * 3600L
            'm' -> value * 60L
            else -> value
        }
    }

    return if (total in 0L..Int.MAX_VALUE.toLong()) total.toInt() else null
}

