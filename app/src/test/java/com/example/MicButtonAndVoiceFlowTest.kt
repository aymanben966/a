package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.data.local.ListenMode
import com.example.data.local.TasbihDatabase
import com.example.domain.ArabicTextNormalizer
import com.example.domain.MicStatus
import com.example.ui.components.EmeraldMicButton
import com.example.ui.theme.TasbihTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MicButtonAndVoiceFlowTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun emeraldMicButton_usesUpdatedPermissionStateWithoutStaleClosure() {
        var hasPermission by mutableStateOf(false)
        var requestPermCalls = 0
        var toggleMicCalls = 0

        composeRule.setContent {
            TasbihTheme {
                EmeraldMicButton(
                    micStatus = MicStatus.Stopped,
                    listenMode = ListenMode.CONTINUOUS,
                    isAvailable = true,
                    onTapToggle = {
                        if (!hasPermission) requestPermCalls++ else toggleMicCalls++
                    },
                    onHoldStart = {},
                    onHoldEnd = {},
                )
            }
        }

        // First tap without permission -> requests permission
        composeRule.onNodeWithTag("mic_primary_button").performClick()
        assertEquals(1, requestPermCalls)
        assertEquals(0, toggleMicCalls)

        // Simulate user granting permission
        hasPermission = true
        composeRule.waitForIdle()

        // Second tap MUST call toggleMicCalls (no stale lambda!)
        composeRule.onNodeWithTag("mic_primary_button").performClick()
        assertEquals(1, requestPermCalls)
        assertEquals(1, toggleMicCalls)
    }

    @Test
    fun streamingPartialSubhanAlone_doesNotPrematurelyTriggerCounter() {
        val library = TasbihDatabase.defaultDhikrSeed().mapIndexed { idx, item ->
            item.copy(id = (idx + 1).toLong())
        }
        val partial = ArabicTextNormalizer.matchUtterance("سبحان", library)
        assertTrue(partial.isEmpty())

        val complete = ArabicTextNormalizer.matchUtterance("سبحان الله وبحمده", library)
        assertEquals(1, complete.size)
        assertEquals("سبحان الله وبحمده", complete.first().dhikr.title)
    }
}
