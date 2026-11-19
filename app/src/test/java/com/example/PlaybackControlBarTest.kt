package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.ui.studio.TimelineDock
import com.example.ui.theme.AnimaStudioTheme
import com.example.viewmodel.WorkspaceUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlaybackControlBarTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun playbackControlBarSupportsPlayPausePrevAndNextFrameNavigation() {
        var state by mutableStateOf(
            WorkspaceUiState(
                frameCount = 5,
                currentFrame = 1,
                isPlaying = false,
                fps = 24
            )
        )

        composeRule.setContent {
            AnimaStudioTheme {
                TimelineDock(
                    state = state,
                    onSeekFrame = { idx -> state = state.copy(currentFrame = idx.coerceIn(0, state.frameCount - 1)) },
                    onTogglePlay = { state = state.copy(isPlaying = !state.isPlaying) },
                    onInsertFrame = {},
                    onDuplicateFrame = {},
                    onDeleteFrame = {},
                    onCycleFps = {},
                    onToggleOnion = {},
                    onToggleKeyframe = { _, _ -> },
                    onPlay = { state = state.copy(isPlaying = true) },
                    onPause = { state = state.copy(isPlaying = false) },
                    onPreviousFrame = {
                        state = state.copy(
                            isPlaying = false,
                            currentFrame = (state.currentFrame - 1).coerceAtLeast(0)
                        )
                    },
                    onNextFrame = {
                        state = state.copy(
                            isPlaying = false,
                            currentFrame = (state.currentFrame + 1).coerceAtMost(state.frameCount - 1)
                        )
                    }
                )
            }
        }

        // Verify bar and all 4 playback buttons exist
        composeRule.onNodeWithTag("playback_control_bar").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Previous Frame").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithContentDescription("Play").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithContentDescription("Pause").assertIsDisplayed().assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Next Frame").assertIsDisplayed().assertIsEnabled()

        // Step Next Frame: 1 -> 2
        composeRule.onNodeWithTag("next_frame_btn").performClick()
        assertEquals(2, state.currentFrame)

        // Step Previous Frame: 2 -> 1
        composeRule.onNodeWithTag("prev_frame_btn").performClick()
        assertEquals(1, state.currentFrame)

        // Click Play -> isPlaying = true, Pause enabled
        composeRule.onNodeWithTag("play_btn").performClick()
        assertTrue(state.isPlaying)
        composeRule.onNodeWithTag("pause_btn").assertIsEnabled()
        composeRule.onNodeWithTag("play_btn").assertIsNotEnabled()

        // Click Pause -> isPlaying = false
        composeRule.onNodeWithTag("pause_btn").performClick()
        assertFalse(state.isPlaying)
    }
}
