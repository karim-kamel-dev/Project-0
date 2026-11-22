package com.example

import android.graphics.*
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.example.ui.studio.AnimaStudioScreen
import com.example.ui.theme.AnimaStudioTheme
import com.example.viewmodel.StudioViewModel
import com.example.model.*
import com.example.engine.*
import org.junit.*
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],qualifiers="w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class InteractiveRegressionTest {
    private val dispatcher=kotlinx.coroutines.test.StandardTestDispatcher()
    @Before fun setup() { kotlinx.coroutines.Dispatchers.setMain(dispatcher) }
    @After fun teardown() { kotlinx.coroutines.Dispatchers.resetMain() }
    @get:Rule val rule=createAndroidComposeRule<ComponentActivity>()
    private fun capture(name:String) {
        rule.runOnUiThread {
            val view=rule.activity.window.decorView
            val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap));val file=File("build/reports/interactive/$name.png");file.parentFile?.mkdirs()
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) };bitmap.recycle()
        }
    }
    @Test fun closedOutlineDrawnByActualTouchKeepsFillInside() {
        val vm=StudioViewModel(null,"local")
        vm.updateToolOptions { it.copy(feathering=0f,strokeWidth=12f) };vm.updateOnionSkin { it.copy(enabled=false) };vm.toggleGrid()
        rule.setContent { AnimaStudioTheme { AnimaStudioScreen(vm) {} } }
        val canvas=rule.onNodeWithTag("hybrid_canvas_stage")
        canvas.performTouchInput {
            val a=androidx.compose.ui.geometry.Offset(width*.2f,height*.2f)
            down(a)
            val corners=listOf(androidx.compose.ui.geometry.Offset(width*.8f,height*.2f),androidx.compose.ui.geometry.Offset(width*.8f,height*.8f),androidx.compose.ui.geometry.Offset(width*.2f,height*.8f),a)
            var start=a
            for(end in corners) { for(i in 1..24) { advanceEventTime(8);moveTo(start+(end-start)*(i/24f)) };start=end }
            up()
        }
        rule.waitForIdle();capture("01-touch-outline")
        val s=vm.workspace.value.strokes.single()
        println("TOUCH_CLOSURE first=${s.points.first()} last=${s.points.last()}")
        vm.selectTool(StudioTool.FILL);vm.selectColor(0xFF2563EB)
        dispatcher.scheduler.runCurrent();rule.waitForIdle();canvas.performTouchInput { click(center) };dispatcher.scheduler.runCurrent();rule.waitForIdle();capture("02-touch-fill")
        val state=vm.workspace.value
        assertNotNull("This must be a real bucket operation, not a brush tap",state.strokes.last().fillSeed)
        val bitmap=StudioEngine.renderFrameToBitmap(960,540,0,state.layers,state.strokes,state.videoFrames,state.importedImages,state.grading,state.fxStack,state.anchors,true)
        assertEquals("Inside must receive the bucket color",0xFF2563EB.toInt(),bitmap.getPixel(480,270))
        assertEquals("Outside must remain transparent after a closed touch outline",0,Color.alpha(bitmap.getPixel(50,30)))
        bitmap.recycle()
    }
    private fun canvasPixel(x:Float=.5f,y:Float=.5f): Int {
        val bounds=rule.onNodeWithTag("hybrid_canvas_stage").fetchSemanticsNode().boundsInRoot
        var pixel=0
        rule.runOnUiThread {
            val view=rule.activity.window.decorView
            val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap));pixel=bitmap.getPixel((bounds.left+bounds.width*x).toInt(),(bounds.top+bounds.height*y).toInt());bitmap.recycle()
        }
        return pixel
    }
    @Test fun liveInkIsVisibleBeforeFingerLiftAndCommittedWithoutGap() {
        val vm=StudioViewModel(null,"local")
        vm.updateToolOptions { it.copy(feathering=0f,strokeWidth=40f) };vm.updateOnionSkin { it.copy(enabled=false) };vm.toggleGrid()
        rule.setContent { AnimaStudioTheme { AnimaStudioScreen(vm) {} } }
        val canvas=rule.onNodeWithTag("hybrid_canvas_stage")
        canvas.performTouchInput { down(androidx.compose.ui.geometry.Offset(width*.2f,height*.5f));advanceEventTime(16);moveTo(androidx.compose.ui.geometry.Offset(width*.5f,height*.5f)) }
        rule.waitForIdle();capture("03-live-ink-finger-down")
        assertTrue("Stroke must still be uncommitted while the finger is down",vm.workspace.value.strokes.isEmpty())
        assertNotEquals("Live ink must be drawn before UP",Color.WHITE,canvasPixel(.3f,.5f))
        canvas.performTouchInput { advanceEventTime(16);moveTo(androidx.compose.ui.geometry.Offset(width*.8f,height*.5f)) }
        rule.waitForIdle();capture("04-live-ink-moved")
        assertNotEquals("Ink must follow the next movement without UP",Color.WHITE,canvasPixel(.55f,.5f))
        canvas.performTouchInput { up() };dispatcher.scheduler.runCurrent();rule.waitForIdle();capture("05-live-ink-committed")
        assertEquals(1,vm.workspace.value.strokes.size)
        assertNotEquals(Color.WHITE,canvasPixel(.55f,.5f))
    }
    @Test fun actualPlayButtonDisplaysSuccessiveFramePixels() {
        val vm=StudioViewModel(null,"local")
        vm.updateOnionSkin { it.copy(enabled=false) };vm.toggleGrid();vm.setFps(12)
        val colors=listOf(0xFFFF0000L,0xFF00FF00L,0xFF0000FFL)
        for(f in 0..2) { vm.seekFrame(f);vm.selectColor(colors[f]);vm.fillCurrentFrame() }
        vm.seekFrame(0)
        rule.setContent { AnimaStudioTheme { AnimaStudioScreen(vm) {} } }
        rule.waitForIdle();capture("06-play-frame-0");assertEquals(Color.RED,canvasPixel())
        rule.mainClock.autoAdvance=false
        rule.onNodeWithTag("play_btn").performClick()
        dispatcher.scheduler.runCurrent()
        for(expected in 1..2) {
            dispatcher.scheduler.advanceTimeBy(84)
            dispatcher.scheduler.runCurrent()
            rule.mainClock.advanceTimeByFrame()
            rule.waitForIdle()
            val frame=vm.workspace.value.currentFrame
            println("PLAYBACK_DISPLAY expected=$expected actual=$frame pixel=${canvasPixel()}")
            capture("0${6+expected}-play-frame-$frame")
            assertEquals("Actual Play must advance one frame at a time in this sequence",expected,frame)
            assertEquals("Displayed pixels must match the current timeline frame",colors[frame].toInt(),canvasPixel())
        }
        rule.runOnUiThread { vm.pausePlayback() }
        rule.mainClock.autoAdvance=true
    }

    @Test fun liveEraserRevealsLowerLayerBeforeLiftAndAfterCommit() {
        val vm=StudioViewModel(null,"local")
        vm.updateOnionSkin { it.copy(enabled=false) };vm.toggleGrid()
        vm.selectColor(0xFFFF0000);vm.fillCurrentFrame()
        vm.addLayer(LayerType.RASTER);vm.selectColor(0xFF0000FF);vm.fillCurrentFrame()
        vm.selectTool(StudioTool.ERASER);vm.updateToolOptions { it.copy(feathering=0f,strokeWidth=150f) }
        rule.setContent { AnimaStudioTheme { AnimaStudioScreen(vm) {} } }
        val canvas=rule.onNodeWithTag("hybrid_canvas_stage")
        assertEquals(Color.BLUE,canvasPixel())
        canvas.performTouchInput { down(androidx.compose.ui.geometry.Offset(width*.2f,height*.5f));advanceEventTime(16);moveTo(androidx.compose.ui.geometry.Offset(width*.8f,height*.5f)) }
        rule.waitForIdle();capture("09-live-eraser-down")
        assertEquals("Live erasing must reveal the red lower layer, not the white canvas",Color.RED,canvasPixel(.3f,.5f))
        canvas.performTouchInput { up() };dispatcher.scheduler.runCurrent();rule.waitForIdle();capture("10-live-eraser-up")
        assertEquals(Color.RED,canvasPixel(.3f,.5f))
        val state=vm.workspace.value
        val bitmap=StudioEngine.renderFrameToBitmap(960,540,0,state.layers,state.strokes,state.videoFrames,state.importedImages,state.grading,state.fxStack,state.anchors,true)
        assertEquals(Color.RED,bitmap.getPixel(288,270));bitmap.recycle()
    }

}
