package com.example

import android.graphics.*
import com.example.engine.*
import com.example.model.*
import com.example.viewmodel.WorkspaceUiState
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PreviewCacheTest {
    private fun scene() = WorkspaceUiState(frameCount=48, layers=listOf(StudioLayer("clip","Clip",LayerType.RASTER,clippingMask=true),StudioLayer("ink","Ink",LayerType.RASTER)), selectedLayerId="ink", showCheckerboard=true,
        onionSkin=OnionSkinSettings(enabled=false), strokes=listOf(
            CanvasStroke("base","ink",0,false,false,0xFFDC2626,180f,1f,0f,points=listOf(StrokePoint(.1f,.5f),StrokePoint(.8f,.5f))),
            CanvasStroke("clip","clip",0,false,false,0xFF2563EB,40f,.8f,0f,points=listOf(StrokePoint(.3f,.2f),StrokePoint(.3f,.8f)))
        ))
    private fun preview(cache:InteractivePreviewCache,state:WorkspaceUiState,draft:CanvasStroke?=null):Bitmap {
        val output=Bitmap.createBitmap(512,288,Bitmap.Config.ARGB_8888)
        cache.draw(Canvas(output),512,288,state,draft)
        return output
    }
    private fun expected(state:WorkspaceUiState,draft:CanvasStroke?=null) = StudioEngine.renderFrameToBitmap(512,288,state.currentFrame,state.layers,state.strokes+listOfNotNull(draft),state.videoFrames,state.importedImages,state.grading,state.fxStack,state.anchors,true)
    @Test fun cachedFramesAndChangedLayerVisibilityMatchSharedExportPixels() {
        val cache=InteractivePreviewCache();val original=scene()
        val states=listOf(original,original.copy(currentFrame=1),original.copy(layers=original.layers.map { if(it.id=="clip") it.copy(visible=false) else it }),original)
        for(state in states) {
            val actual=preview(cache,state);val expected=expected(state)
            assertTrue(actual.sameAs(expected));actual.recycle();expected.recycle()
        }
    }
    @Test fun cachedLiveDraftPreservesClippingAndLayerSafeErasing() {
        val cache=InteractivePreviewCache();val original=scene()
        val draft=CanvasStroke("draft","ink",0,false,true,0xFF000000,100f,1f,0f,points=listOf(StrokePoint(.2f,.5f),StrokePoint(.8f,.5f)))
        val actual=preview(cache,original,draft);val expected=expected(original,draft)
        assertTrue(actual.sameAs(expected));actual.recycle();expected.recycle()
        val restored=preview(cache,original);val unmodified=expected(original)
        assertTrue("Draft must not mutate the cached committed layer",restored.sameAs(unmodified));restored.recycle();unmodified.recycle()
    }
    @Test fun repeatedCacheEvictionNeverShowsAnotherFramesPixels() {
        val cache=InteractivePreviewCache();val base=scene().copy(layers=listOf(StudioLayer("ink","Ink",LayerType.RASTER)))
        val strokes=(0 until 48).map { f -> CanvasStroke("fill$f","ink",f,false,false,Color.rgb(f*5,255-f*5,f*3).toLong(),0f,1f,0f,points=emptyList(),fillSeed=StrokePoint(.5f,.5f),fillTolerance=0) }
        for(frame in (0 until 48)+(0 until 48)) {
            val actual=preview(cache,base.copy(currentFrame=frame,strokes=strokes))
            assertEquals(strokes[frame].colorArgb.toInt(),actual.getPixel(256,144));actual.recycle()
        }
    }
}
