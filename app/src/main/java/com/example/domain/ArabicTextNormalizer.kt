package com.example.domain

import com.example.data.local.DhikrEntity
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class MatchedDhikrEvent(
    val dhikr: DhikrEntity,
    val matchedPhrase: String,
    val occurrenceCount: Int = 1,
)

/**
 * Arabic text normalization, flexible intent matching, and partial/final utterance deduplication.
 *
 * Normalization steps:
 * - Strips Arabic diacritics (tashkeel), dagger alef, and tatweel
 * - Unifies Alef variants (أ إ آ ٱ -> ا)
 * - Unifies Alef Maqsura / Yaa (ى -> ي)
 * - Unifies Taa Marbuta (ة -> ه)
 * - Unifies Hamza carriers lightly (ؤ -> و, ئ -> ي)
 * - Collapses extra whitespace and punctuation
 */
object ArabicTextNormalizer {

    private val TASHKEEL_REGEX = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
    private val NON_ARABIC_OR_SPACE_REGEX = Regex("[^\\u0600-\\u06FF0-9a-zA-Z\\s]")
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private val REPEATED_CHARS_REGEX = Regex("([\\u0621-\\u064A])\\1{2,}")

    fun normalize(input: String): String {
        if (input.isBlank()) return ""
        var text = input.replace(TASHKEEL_REGEX, "")
        text = text
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ٱ', 'ا')
            .replace('ى', 'ي')
            .replace('ة', 'ه')
            .replace('ؤ', 'و')
            .replace('ئ', 'ي')
            .replace('ﷺ', ' ')
            .replace("الله", "الله")
        text = text.replace(NON_ARABIC_OR_SPACE_REGEX, " ")
        text = text.replace(REPEATED_CHARS_REGEX, "$1$1")
        return text.replace(MULTI_SPACE_REGEX, " ").trim().lowercase()
    }

    /**
     * Removes spaces for catching merged STT outputs like "الحمدلله" or "سبحانلله".
     */
    fun compact(normalized: String): String = normalized.replace(" ", "")

    /**
     * Matches an Arabic utterance against active Dhikr items.
     * Uses longest-phrase-first scanning so "سبحان الله وبحمده" does NOT also count "سبحان الله".
     * Supports multiple occurrences inside a single utterance (e.g., "سبحان الله سبحان الله").
     */
    fun matchUtterance(
        rawUtterance: String,
        candidates: List<DhikrEntity>,
        focusModeOnlyDhikrId: Long? = null,
    ): List<MatchedDhikrEvent> {
        val normalizedInput = normalize(rawUtterance)
        if (normalizedInput.length < 3) return emptyList()

        val activeCandidates = if (focusModeOnlyDhikrId != null) {
            candidates.filter { it.id == focusModeOnlyDhikrId }
        } else {
            candidates.filter { it.isAutoDetectEnabled }
        }
        if (activeCandidates.isEmpty()) return emptyList()

        // Build list of (normalizedPattern, dhikr) sorted longest-first
        data class PatternEntry(
            val normalized: String,
            val compacted: String,
            val dhikr: DhikrEntity,
            val tokenCount: Int,
        )

        val entries = activeCandidates.flatMap { dhikr ->
            val rawPhrases = buildList {
                add(dhikr.title)
                add(dhikr.displayVocalized)
                addAll(dhikr.synonymsList())
            }
            rawPhrases
                .map { normalize(it) }
                .filter { it.length >= 3 }
                .distinct()
                .map { norm ->
                    PatternEntry(
                        normalized = norm,
                        compacted = compact(norm),
                        dhikr = dhikr,
                        tokenCount = norm.split(" ").size,
                    )
                }
        }.sortedWith(
            compareByDescending<PatternEntry> { it.normalized.length }
                .thenByDescending { it.tokenCount }
        )

        // Track consumed character spans to avoid double-counting shorter sub-phrases
        val consumed = BooleanArray(normalizedInput.length)
        val countsByDhikr = linkedMapOf<Long, Pair<DhikrEntity, Int>>()
        val samplePhraseByDhikr = mutableMapOf<Long, String>()

        // Pass 1: Exact normalized substring scan (longest-first, non-overlapping)
        for (entry in entries) {
            var searchFrom = 0
            while (searchFrom <= normalizedInput.length - entry.normalized.length) {
                val idx = normalizedInput.indexOf(entry.normalized, startIndex = searchFrom)
                if (idx == -1) break
                val end = idx + entry.normalized.length
                val overlaps = (idx until end).any { consumed[it] }
                val validLeft = idx == 0 || normalizedInput[idx - 1] == ' '
                val validRight = end == normalizedInput.length || normalizedInput[end] == ' '

                if (!overlaps && (validLeft || validRight)) {
                    for (i in idx until end) consumed[i] = true
                    val prev = countsByDhikr[entry.dhikr.id]?.second ?: 0
                    countsByDhikr[entry.dhikr.id] = entry.dhikr to (prev + 1)
                    samplePhraseByDhikr.putIfAbsent(entry.dhikr.id, entry.normalized)
                }
                searchFrom = idx + max(1, entry.normalized.length)
            }
        }

        // Pass 2: If nothing matched yet, try compact (no-space) match for merged STT tokens
        if (countsByDhikr.isEmpty()) {
            val compactedInput = compact(normalizedInput)
            val compactConsumed = BooleanArray(compactedInput.length)
            for (entry in entries) {
                if (entry.compacted.length < 4) continue
                var searchFrom = 0
                while (searchFrom <= compactedInput.length - entry.compacted.length) {
                    val idx = compactedInput.indexOf(entry.compacted, startIndex = searchFrom)
                    if (idx == -1) break
                    val end = idx + entry.compacted.length
                    if ((idx until end).none { compactConsumed[it] }) {
                        for (i in idx until end) compactConsumed[i] = true
                        val prev = countsByDhikr[entry.dhikr.id]?.second ?: 0
                        countsByDhikr[entry.dhikr.id] = entry.dhikr to (prev + 1)
                        samplePhraseByDhikr.putIfAbsent(entry.dhikr.id, entry.normalized)
                    }
                    searchFrom = idx + max(1, entry.compacted.length)
                }
            }
        }

        // Pass 3: Fuzzy Levenshtein similarity fallback for slight pronunciation/STT noise
        if (countsByDhikr.isEmpty()) {
            val inputTokens = normalizedInput.split(" ").filter { it.isNotEmpty() }
            var bestMatch: Pair<PatternEntry, Double>? = null

            for (entry in entries) {
                if (entry.tokenCount > inputTokens.size + 1) continue
                val windowSize = entry.tokenCount.coerceAtMost(inputTokens.size)
                if (windowSize <= 0) continue

                for (start in 0..(inputTokens.size - windowSize)) {
                    val windowText = inputTokens.subList(start, start + windowSize).joinToString(" ")
                    val score = similarity(compact(windowText), entry.compacted)
                    val threshold = if (entry.compacted.length <= 7) 0.78 else 0.74
                    if (score >= threshold) {
                        if (bestMatch == null || score > bestMatch.second) {
                            bestMatch = entry to score
                        }
                    }
                }
            }

            if (bestMatch != null) {
                val entry = bestMatch.first
                countsByDhikr[entry.dhikr.id] = entry.dhikr to 1
                samplePhraseByDhikr[entry.dhikr.id] = entry.normalized
            }
        }

        return countsByDhikr.values.map { (dhikr, count) ->
            MatchedDhikrEvent(
                dhikr = dhikr,
                matchedPhrase = samplePhraseByDhikr[dhikr.id] ?: dhikr.title,
                occurrenceCount = count,
            )
        }
    }

    fun similarity(a: String, b: String): Double {
        if (a == b) return 1.0
        val maxLen = max(a.length, b.length)
        if (maxLen == 0) return 1.0
        val dist = levenshteinDistance(a, b)
        return (1.0 - dist.toDouble() / maxLen.toDouble()).coerceIn(0.0, 1.0)
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        if (abs(a.length - b.length) > 12) return max(a.length, b.length)
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)

        for (i in 1..a.length) {
            curr[0] = i
            val ca = a[i - 1]
            for (j in 1..b.length) {
                val cost = if (ca == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost,
                )
            }
            System.arraycopy(curr, 0, prev, 0, prev.size)
        }
        return prev[b.length]
    }
}

/**
 * Prevents duplicate counting from:
 * 1. Repeated partial updates during a single SpeechRecognizer session
 * 2. Echoes / repeated bursts inside the user-configured cooldown window
 */
class DhikrDebounceTracker {

    private val countedInCurrentSession = mutableMapOf<Long, Int>()
    private val lastCountTimestamp = mutableMapOf<Long, Long>()

    fun beginNewSession() {
        countedInCurrentSession.clear()
    }

    fun filterNewMatches(
        matches: List<MatchedDhikrEvent>,
        nowMs: Long,
        cooldownMs: Long,
        isFinalResult: Boolean,
    ): List<MatchedDhikrEvent> {
        val output = mutableListOf<MatchedDhikrEvent>()

        for (match in matches) {
            val id = match.dhikr.id
            val alreadyCounted = countedInCurrentSession[id] ?: 0
            val delta = match.occurrenceCount - alreadyCounted

            if (delta > 0) {
                val lastAt = lastCountTimestamp[id] ?: 0L
                val passedCooldown = (nowMs - lastAt) >= cooldownMs
                // Allow immediate delta if user clearly uttered a second repetition in the same burst
                if (passedCooldown || alreadyCounted > 0) {
                    countedInCurrentSession[id] = match.occurrenceCount
                    lastCountTimestamp[id] = nowMs
                    output.add(match.copy(occurrenceCount = delta))
                }
            }
        }

        if (isFinalResult) {
            countedInCurrentSession.clear()
        }
        return output
    }
}
