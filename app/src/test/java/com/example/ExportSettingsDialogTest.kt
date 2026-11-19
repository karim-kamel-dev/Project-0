package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.model.ExportFormat
import com.example.model.ExportState
import com.example.model.ResolutionPreset
import com.example.ui.studio.ExportStudioDialog
import com.example.ui.theme.AnimaStudioTheme
import com.example.viewmodel.WorkspaceUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExportSettingsDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun exportSettingsDialogAllowsSelectingResolutionFpsFormatAndTriggeringExport() {
        var workspaceState by mutableStateOf(
            WorkspaceUiState(
                projectTitle = "Walk Cycle",
                resolutionPreset = ResolutionPreset.FHD_1080,
                fps = 24,
                frameCount = 12
            )
        )
        var exportedFormat: ExportFormat? = null
        var exportedAlpha: Boolean? = null

        composeRule.setContent {
            AnimaStudioTheme {
                ExportStudioDialog(
                    state = workspaceState,
                    exportState = ExportState.Idle,
                    onSelectResolution = { preset ->
                        workspaceState = workspaceState.copy(resolutionPreset = preset)
                    },
                    onSelectFps = { rate ->
                        workspaceState = workspaceState.copy(fps = rate)
                    },
                    onStartExport = { format, alpha ->
                        exportedFormat = format
                        exportedAlpha = alpha
                    },
                    onDismiss = {}
                )
            }
        }

        // Formal dialog title & footer Start Export button are always displayed
        composeRule.onNodeWithText("Export Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Start Export").assertIsDisplayed()

        // Scroll to and verify PNG, MP4, GIF format cards
        composeRule.onNodeWithTag("export_format_png").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("export_format_mp4").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("export_format_gif").performScrollTo().assertIsDisplayed()

        // Select 4K resolution, 60 FPS, and GIF format
        composeRule.onNodeWithTag("export_res_uhd_4k").performScrollTo().performClick()
        composeRule.onNodeWithTag("export_fps_60").performScrollTo().performClick()
        composeRule.onNodeWithTag("export_format_gif").performScrollTo().performClick()

        // Trigger export via Start Export button
        composeRule.onNodeWithTag("start_export_button").performClick()

        assertEquals(ResolutionPreset.UHD_4K, workspaceState.resolutionPreset)
        assertEquals(60, workspaceState.fps)
        assertEquals(ExportFormat.TRANSPARENT_GIF, exportedFormat)
        assertEquals(true, exportedAlpha)
    }
}
