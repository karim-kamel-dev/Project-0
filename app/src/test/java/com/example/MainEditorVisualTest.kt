package com.example

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.onAllNodesWithContentDescription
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
}
