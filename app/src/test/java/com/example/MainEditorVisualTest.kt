package com.example

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onRoot
import com.example.ui.studio.AnimaStudioScreen
import com.example.ui.theme.AnimaStudioTheme
import com.example.viewmodel.StudioViewModel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MainEditorVisualTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @Test fun captureMainEditorAtPhoneSize() {
        val vm = StudioViewModel(null, "local")
        vm.addStroke(listOf(com.example.model.StrokePoint(.2f,.25f),com.example.model.StrokePoint(.8f,.25f),com.example.model.StrokePoint(.8f,.75f),com.example.model.StrokePoint(.2f,.75f),com.example.model.StrokePoint(.2f,.25f)))
        vm.selectColor(0xFF2563EB)
        vm.fillCurrentFrame(.5f,.5f)
        rule.setContent { AnimaStudioTheme { AnimaStudioScreen(vm) {} } }
        rule.waitUntil(10000) { rule.onAllNodesWithContentDescription("Shared scene preview").fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        val target = File("build/reports/visual/kk-studio-dev-screen.png")
        target.parentFile.mkdirs()
        rule.runOnUiThread {
            val view = rule.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }
    @Test fun phoneScrollsReachOffscreenActionsAndBrushControls() {
        val vm = StudioViewModel(null, "local")
        rule.setContent { AnimaStudioTheme { AnimaStudioScreen(vm) {} } }
        rule.onNodeWithTag("development_actions_scroll").performTouchInput { swipeLeft() }
        rule.onNodeWithText("Import .kkstudio").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Backup project").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("brush_options_scroll").performTouchInput { swipeLeft() }
        rule.onNodeWithText("Curve: S-Curve").performScrollTo().assertIsDisplayed().performClick()
        org.junit.Assert.assertEquals(com.example.model.PressureCurve.LINEAR, vm.workspace.value.toolOptions.pressureCurve)
        rule.onNodeWithTag("playback_control_bar").performTouchInput { swipeLeft() }
        rule.onNodeWithTag("playback_frame_readout").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("utility_actions_scroll").performTouchInput { swipeLeft() }
        rule.onNodeWithTag("local_projects_btn").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("export_modal_btn").performScrollTo().assertIsDisplayed().performClick()
        rule.onNodeWithTag("export_settings_dialog").assertIsDisplayed()
        rule.onNodeWithTag("start_export_button").assertIsDisplayed()
    }

}
