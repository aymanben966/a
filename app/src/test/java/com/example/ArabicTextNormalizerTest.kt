package com.example

import com.example.data.local.TasbihDatabase
import com.example.domain.ArabicTextNormalizer
import com.example.domain.DhikrDebounceTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicTextNormalizerTest {

    private val library = TasbihDatabase.defaultDhikrSeed().mapIndexed { idx, item ->
        item.copy(id = (idx + 1).toLong())
    }

    @Test
    fun normalize_stripsTashkeelAndUnifiesLetters() {
        assertEquals("سبحان الله", ArabicTextNormalizer.normalize("سُبْحَانَ اللَّهِ"))
        assertEquals("لا اله الا الله", ArabicTextNormalizer.normalize("لَا إِلَٰهَ إِلَّا اللَّه"))
        assertEquals("صلي الله عليه وسلم", ArabicTextNormalizer.normalize("صلى الله عليه وسلم"))
        assertEquals(
            "لا حول ولا قوه الا بالله",
            ArabicTextNormalizer.normalize("لا حول ولا قوة إلا بالله"),
        )
    }

    @Test
    fun matchUtterance_prefersLongestPhraseWithoutDoubleCounting() {
        val matches = ArabicTextNormalizer.matchUtterance("سبحان الله وبحمده", library)
        assertEquals(1, matches.size)
        assertEquals("سبحان الله وبحمده", matches.first().dhikr.title)
    }

    @Test
    fun matchUtterance_countsRepeatedOccurrences() {
        val matches = ArabicTextNormalizer.matchUtterance("سبحان الله سبحان الله", library)
        assertEquals(1, matches.size)
        assertEquals("سبحان الله", matches.first().dhikr.title)
        assertEquals(2, matches.first().occurrenceCount)
    }

    @Test
    fun matchUtterance_handlesCompactMergedAndSlightTypos() {
        val compact = ArabicTextNormalizer.matchUtterance("الحمدلله", library)
        assertTrue(compact.any { it.dhikr.title == "الحمد لله" })

        val typo = ArabicTextNormalizer.matchUtterance("اصتغفر الله", library)
        assertTrue(typo.any { it.dhikr.title == "أستغفر الله" })
    }

    @Test
    fun matchUtterance_focusModeFiltersOtherDhikr() {
        val hamdId = library.first { it.title == "الحمد لله" }.id
        val matches = ArabicTextNormalizer.matchUtterance(
            rawUtterance = "سبحان الله",
            candidates = library,
            focusModeOnlyDhikrId = hamdId,
        )
        assertTrue(matches.isEmpty())
    }

    @Test
    fun debounceTracker_preventsDuplicateCountingAcrossPartialsAndCooldown() {
        val tracker = DhikrDebounceTracker()
        val firstMatch = ArabicTextNormalizer.matchUtterance("سبحان الله", library)

        val accepted1 = tracker.filterNewMatches(firstMatch, nowMs = 1_000L, cooldownMs = 800L, isFinalResult = false)
        assertEquals(1, accepted1.first().occurrenceCount)

        // Repeated partial during same utterance must be ignored
        val accepted2 = tracker.filterNewMatches(firstMatch, nowMs = 1_200L, cooldownMs = 800L, isFinalResult = false)
        assertTrue(accepted2.isEmpty())

        // Final result closes utterance
        val acceptedFinal = tracker.filterNewMatches(firstMatch, nowMs = 1_400L, cooldownMs = 800L, isFinalResult = true)
        assertTrue(acceptedFinal.isEmpty())

        // Echo within cooldown window after final must be suppressed
        val echo = tracker.filterNewMatches(firstMatch, nowMs = 1_500L, cooldownMs = 800L, isFinalResult = false)
        assertTrue(echo.isEmpty())

        // After cooldown elapses, new utterance counts normally
        val next = tracker.filterNewMatches(firstMatch, nowMs = 2_000L, cooldownMs = 800L, isFinalResult = false)
        assertEquals(1, next.first().occurrenceCount)
    }
}
