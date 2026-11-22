package com.example

import android.graphics.*
import com.example.engine.SceneRenderer
import com.example.engine.SceneTimeline
import com.example.engine.StudioEngine
import com.example.model.*
import com.example.viewmodel.*
import com.example.data.StudioRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalCoroutinesApi::class)
class AnimationCoreTest {
    private val dispatcher = UnconfinedTestDispatcher()
    @Before fun setup() { Dispatchers.setMain(dispatcher) }
    @After fun teardown() { Dispatchers.resetMain() }
    private fun stroke(id: String, layer: String, points: List<StrokePoint>, eraser: Boolean = false, color: Long = 0xFF000000) = CanvasStroke(id, layer, 0, false, eraser, color, 12f, 1f, 0f, points = points)
    private fun render(layers: List<StudioLayer>, strokes: List<CanvasStroke>) = SceneRenderer.render(200, 200, 0, layers, strokes, emptyMap(), emptyMap(), emptyList(), ColorGradingSettings(), true)

    @Test fun eraserClearsOnlyItsOwnLayer() {
        val top = StudioLayer("top", "Top", LayerType.RASTER)
        val base = StudioLayer("base", "Base", LayerType.RASTER)
        val seed = StrokePoint(.1f, .1f)
        val red = stroke("r", "base", emptyList(), color = 0xFFFF0000).copy(fillSeed = seed)
        val blue = stroke("b", "top", emptyList(), color = 0xFF0000FF).copy(fillSeed = seed)
        val erase = stroke("e", "top", listOf(StrokePoint(.2f, .5f), StrokePoint(.8f, .5f)), true).copy(baseWidth = 100f)
        val result = render(listOf(top, base), listOf(red, blue, erase))
        assertEquals(Color.RED, result.getPixel(100, 100))
        assertEquals(Color.BLUE, result.getPixel(100, 30))
        result.recycle()
    }

    @Test fun fillStaysInsideConnectedOutline() {
        val outline = stroke("o", "ink", listOf(StrokePoint(.2f,.2f), StrokePoint(.8f,.2f), StrokePoint(.8f,.8f), StrokePoint(.2f,.8f), StrokePoint(.2f,.2f))).copy(baseWidth = 40f)
        val fill = stroke("f", "ink", emptyList(), color = 0xFF00FF00).copy(fillSeed = StrokePoint(.5f,.5f), fillTolerance = 0)
        val result = render(listOf(StudioLayer("ink", "Ink", LayerType.RASTER)), listOf(outline, fill))
        assertEquals(Color.GREEN, result.getPixel(100,100))
        assertEquals(0, Color.alpha(result.getPixel(10,10)))
        assertEquals(Color.BLACK, result.getPixel(40,100))
        result.recycle()
    }

    @Test fun clippingAndAlphaLockPreserveUnderlyingSilhouette() {
        val base = stroke("base", "base", listOf(StrokePoint(.3f,.5f), StrokePoint(.7f,.5f))).copy(baseWidth = 200f)
        val top = stroke("top", "top", emptyList(), color = 0xFF00FF00).copy(fillSeed = StrokePoint(.1f,.1f))
        val image = render(listOf(StudioLayer("top","Clip",LayerType.RASTER,clippingMask=true), StudioLayer("base","Base",LayerType.RASTER)), listOf(base,top))
        assertEquals(Color.GREEN, image.getPixel(100,100)); assertEquals(0,Color.alpha(image.getPixel(10,10)))
        val lockStroke = top.copy(layerId="base", fillSeed=null, points=listOf(StrokePoint(0f,.5f),StrokePoint(1f,.5f)),baseWidth=400f,alphaLocked=true)
        val locked = render(listOf(StudioLayer("base","Base",LayerType.RASTER)),listOf(base,lockStroke))
        assertEquals(0,Color.alpha(locked.getPixel(10,10))); assertEquals(Color.GREEN,locked.getPixel(100,100))
        image.recycle(); locked.recycle()
    }

    @Test fun perPointPressureChangesWidth() {
        val s = stroke("s","ink", listOf(StrokePoint(.1f,.5f,.1f),StrokePoint(.3f,.5f,.1f),StrokePoint(.7f,.5f,1f),StrokePoint(.9f,.5f,1f))).copy(baseWidth=100f)
        val bmp = render(listOf(StudioLayer("ink","Ink",LayerType.RASTER)),listOf(s))
        assertEquals(0,Color.alpha(bmp.getPixel(40,105))); assertTrue(Color.alpha(bmp.getPixel(160,105)) > 200)
        bmp.recycle()
    }

    @Test fun timelineInsertsAndDeletesAllAddressedDataTogether() {
        val bitmap=Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888)
        val original=WorkspaceUiState(frameCount=4,currentFrame=1,strokes=listOf(stroke("s","ink",listOf(StrokePoint(.5f,.5f))).copy(frameIndex=2)),
            layers=listOf(StudioLayer("ink","Ink",LayerType.RASTER,keyframeTracks=LayerKeyframeTracks(setOf(2),setOf(3),setOf(1)))) ,
            videoFrames=mapOf(2 to bitmap),anchors=listOf(TrackedAnchor("a","Pin",mapOf(2 to (.2f to .3f)),"ink")))
        val inserted=SceneTimeline.insert(original,1)
        assertEquals(5,inserted.frameCount); assertEquals(3,inserted.strokes.single().frameIndex)
        assertTrue(3 in inserted.videoFrames); assertTrue(3 in inserted.anchors.single().framePositions)
        assertEquals(setOf(3),inserted.layers.single().keyframeTracks.transformFrames)
        val deleted=SceneTimeline.delete(inserted)
        assertEquals(original.strokes,deleted.strokes);assertEquals(original.videoFrames,deleted.videoFrames)
        assertEquals(original.anchors,deleted.anchors); assertEquals(original.layers,deleted.layers)
        bitmap.recycle()
    }

    @Test fun mainEditorUndoRestoresFrameAndLayerDeletionNotOnlyStrokes() {
        val vm=StudioViewModel(null,"local")
        vm.addStroke(listOf(StrokePoint(.2f,.2f),StrokePoint(.3f,.3f)))
        val drawn=vm.workspace.value
        vm.duplicateCurrentFrame(); assertEquals(17,vm.workspace.value.frameCount)
        vm.deleteCurrentFrame(); assertEquals(16,vm.workspace.value.frameCount)
        vm.undoStroke();assertEquals(17,vm.workspace.value.frameCount)
        vm.undoStroke();assertEquals(drawn.strokes,vm.workspace.value.strokes)
        vm.deleteLayer(drawn.selectedLayerId); assertTrue(vm.workspace.value.strokes.isEmpty())
        vm.undoStroke();assertEquals(drawn.strokes,vm.workspace.value.strokes)
        vm.redoStroke();assertTrue(vm.workspace.value.strokes.isEmpty())
    }

    @Test fun pngExportContainsEveryFrameAndMatchesSharedRenderer() = runBlocking {
        val context=RuntimeEnvironment.getApplication()
        val layer=StudioLayer("ink","Ink",LayerType.RASTER)
        val paths=listOf(stroke("a","ink",listOf(StrokePoint(.2f,.5f),StrokePoint(.8f,.5f))))
        val export=StudioEngine.exportProject(context,"Test",ResolutionPreset.HD_720,24,3,ExportFormat.PNG_SEQUENCE,listOf(layer),paths,emptyMap(),emptyMap(),ColorGradingSettings(),emptyList(),emptyList(),true){_,_,_->}.getOrThrow()
        assertEquals("application/zip",export.second)
        ZipFile(export.first).use { zip ->
            assertEquals(4,zip.size())
            val first=zip.getInputStream(zip.getEntry("frame_0001.png")).use { BitmapFactory.decodeStream(it) }
            val expected=StudioEngine.renderFrameToBitmap(1280,720,0,listOf(layer),paths,emptyMap(),emptyMap(),ColorGradingSettings(),emptyList(),emptyList(),true)
            assertTrue(first.sameAs(expected));first.recycle();expected.recycle()
        }
        export.first.delete(); Unit
    }

    @Test fun recoveryAndPortableBackupSurviveFreshRepositoryAndNeverOverwriteOriginal() = runBlocking {
        val context=RuntimeEnvironment.getApplication()
        File(context.filesDir,"studio-recovery").deleteRecursively()
        val repo=StudioRepository(context)
        val state=WorkspaceUiState(projectTitle="Recovery test",documentRevision=1,strokes=listOf(stroke("s","layer_ink",listOf(StrokePoint(.3f,.4f)))))
        repo.saveRecovery(state)
        val fresh=StudioRepository(context)
        val item=fresh.observeRecoveries().first().single()
        assertEquals(state.strokes,fresh.loadRecovery(item.id).strokes)
        val id=repo.saveWorkspace(state)
        repo.addFrameComment(id,emptyList(),1,"Remember the blink")
        val backup=repo.writeBackup(context,state.copy(projectId=id))
        val imported=fresh.readBackup(context,android.net.Uri.fromFile(backup))
        assertNotEquals(id,imported.projectId); assertEquals(state.strokes,imported.strokes)
        assertEquals("Remember the blink",fresh.observeFrameComments(imported.projectId!!,"local").first().single().body)
        assertEquals("Recovery test",fresh.loadWorkspace(id).projectTitle)
        backup.delete(); Unit
    }
}
