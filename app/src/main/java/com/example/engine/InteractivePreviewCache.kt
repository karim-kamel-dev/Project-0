package com.example.engine

import android.graphics.*
import com.example.model.*
import com.example.viewmodel.WorkspaceUiState

/** UI-thread preview. No cancelled per-point/per-frame jobs; live ink appears in the same draw pass. */
class InteractivePreviewCache {
    private class Bitmaps(private val budget: Long) {
        private val entries = LinkedHashMap<Any, Bitmap>(16,.75f,true)
        private var bytes = 0L
        fun get(key: Any): Bitmap? = entries[key]
        fun put(key: Any, value: Bitmap): Bitmap {
            entries.remove(key)?.let { bytes -= it.allocationByteCount }
            entries[key] = value; bytes += value.allocationByteCount
            while (bytes > budget && entries.size > 1) {
                val iterator = entries.entries.iterator(); val old = iterator.next(); bytes -= old.value.allocationByteCount; iterator.remove()
            }
            // Evicted displayed bitmaps are GC-owned, not recycled while Android may still draw them.
            return value
        }
    }
    private data class RawKey(val width: Int, val height: Int, val layerId: String, val strokes: List<CanvasStroke>, val image: Bitmap?)
    private data class FrameKey(val width: Int, val height: Int, val frame: Int, val layers: List<StudioLayer>, val strokes: List<CanvasStroke>,
        val video: Map<Int,Bitmap>, val images: Map<String,Bitmap>, val anchors: List<TrackedAnchor>, val grading: ColorGradingSettings, val fx: List<FxEffectItem>)
    private val layers = Bitmaps(12_000_000)
    private val frames = Bitmaps(12_000_000)
    private fun frame(state: WorkspaceUiState, index: Int, width: Int, height: Int, draft: CanvasStroke? = null, onion: Boolean = false): Bitmap {
        val visibleLayers = if (onion) state.layers.filter { it.type in listOf(LayerType.RASTER,LayerType.VECTOR,LayerType.GROUP) } else state.layers
        val grading = if (onion) ColorGradingSettings() else state.grading
        val fx = if (onion) emptyList() else state.fxStack
        val key = FrameKey(width,height,index,visibleLayers,state.strokes,if(onion) emptyMap() else state.videoFrames,if(onion) emptyMap() else state.importedImages,state.anchors,grading,fx)
        if (draft == null) frames.get(key)?.let { return it }
        val temporary = mutableListOf<Bitmap>()
        try {
            val result = SceneRenderer.render(width,height,index,visibleLayers,state.strokes,key.video,key.images,state.anchors,grading,true,draft?.layerId) { layer ->
                val strokes = state.strokes.filter { it.layerId == layer.id && it.frameIndex == index }
                val image = if (layer.type == LayerType.VIDEO) key.video[index] else key.images[layer.id]
                val rawKey = RawKey(width,height,layer.id,strokes,image)
                val base = layers.get(rawKey) ?: layers.put(rawKey,SceneRenderer.rasterLayer(width,height,index,layer,strokes,key.video,key.images))
                if (draft != null && draft.layerId == layer.id && layer.type in listOf(LayerType.RASTER,LayerType.VECTOR)) {
                    base.copy(Bitmap.Config.ARGB_8888,true).also { bitmap -> SceneRenderer.drawStroke(Canvas(bitmap),draft,width,height); temporary.add(bitmap) }
                } else base
            }
            StudioEngine.applyFxToCanvas(Canvas(result),width,height,index,fx,grading)
            return if (draft == null) frames.put(key,result) else result
        } finally { temporary.forEach { it.recycle() } }
    }
    fun draw(canvas: Canvas, screenWidth: Int, screenHeight: Int, state: WorkspaceUiState, draft: CanvasStroke?) {
        val width = minOf(screenWidth,512).coerceAtLeast(1)
        val height = (width.toLong()*state.resolutionPreset.heightPx/state.resolutionPreset.widthPx).toInt().coerceAtLeast(1)
        val target = Rect(0,0,screenWidth,screenHeight)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (!state.showCheckerboard) canvas.drawColor(Color.WHITE)
        if (state.onionSkin.enabled && !state.isPlaying) {
            for (index in (state.currentFrame-state.onionSkin.prevFrames)..(state.currentFrame+state.onionSkin.nextFrames)) {
                if (index !in 0 until state.frameCount || index == state.currentFrame) continue
                val skin = frame(state,index,width,height,onion=true)
                paint.alpha = (255*state.onionSkin.opacity/kotlin.math.abs(state.currentFrame-index)).toInt()
                paint.colorFilter = PorterDuffColorFilter(if(index < state.currentFrame) 0xFFDC2626.toInt() else 0xFF2563EB.toInt(),PorterDuff.Mode.SRC_IN)
                canvas.drawBitmap(skin,null,target,paint)
            }
        }
        paint.alpha=255;paint.colorFilter=null
        val current = frame(state,state.currentFrame,width,height,draft)
        canvas.drawBitmap(current,null,target,paint)
        // A draft result is not cached, and Android's drawing pipeline owns its lifetime after this pass.
    }
}
