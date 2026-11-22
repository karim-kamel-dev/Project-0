package com.example.engine

import android.graphics.*
import com.example.model.*
import kotlin.math.abs

/** The same software rasterizer is used by the editor preview and every export. */
object SceneRenderer {
    fun render(width: Int, height: Int, frame: Int, layers: List<StudioLayer>, strokes: List<CanvasStroke>,
               videoFrames: Map<Int, Bitmap>, images: Map<String, Bitmap>, anchors: List<TrackedAnchor>,
               grading: ColorGradingSettings, transparent: Boolean, activeDraftLayerId: String? = null, layerRaster: ((StudioLayer) -> Bitmap)? = null): Bitmap {
        require(width > 0 && height > 0 && width.toLong() * height <= 8_294_400L) { "Render exceeds 4K pixel budget." }
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val output = Canvas(result)
        if (!transparent) output.drawColor(Color.WHITE)
        val grade = if (layers.any { it.type == LayerType.ADJUSTMENT && it.visible }) ColorMatrixColorFilter(StudioEngine.buildGradingColorMatrix(grading)) else null
        var mask: Bitmap? = null
        try {
            for (layer in layers.reversed()) {
                fun visible(l: StudioLayer, visited: Set<String> = emptySet()): Boolean {
                    if (!l.visible || l.id in visited) return false
                    val parent = layers.firstOrNull { it.id == l.parentGroupId }
                    return parent == null || visible(parent, visited + l.id)
                }
                if (!visible(layer) || layer.type in listOf(LayerType.GROUP, LayerType.AUDIO, LayerType.ADJUSTMENT)) continue
                val hasPixels = layer.id == activeDraftLayerId || (if (layer.type == LayerType.VIDEO) videoFrames[frame] else images[layer.id]) != null ||
                    (layer.type != LayerType.VIDEO && strokes.any { it.layerId == layer.id && it.frameIndex == frame })
                if (!hasPixels) {
                    if (!layer.clippingMask) { mask?.recycle(); mask = null }
                    continue
                }
                val raw = layerRaster?.invoke(layer) ?: rasterLayer(width, height, frame, layer, strokes, videoFrames, images)
                try {
                    val positioned = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    try {
                        val anchor = anchors.firstOrNull { it.pinnedLayerId == layer.id }
                        val pos = anchor?.framePositions?.get(frame)
                        val base = anchor?.framePositions?.get(0)
                        val dx = layer.offsetX + if (pos != null && base != null) pos.first - base.first else 0f
                        val dy = layer.offsetY + if (pos != null && base != null) pos.second - base.second else 0f
                        val pc = Canvas(positioned)
                        pc.drawBitmap(raw, dx * width, dy * height, null)
                        if (layer.clippingMask) {
                            if (mask == null) positioned.eraseColor(Color.TRANSPARENT)
                            else pc.drawBitmap(mask!!, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
                        }
                        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            alpha = (layer.opacity.coerceIn(0f, 1f) * 255).toInt()
                            colorFilter = grade
                            xfermode = blend(layer.blendMode)
                        }
                        output.drawBitmap(positioned, 0f, 0f, paint)
                        if (!layer.clippingMask) {
                            mask?.recycle()
                            mask = positioned.copy(Bitmap.Config.ARGB_8888, false)
                        }
                    } finally { positioned.recycle() }
                } finally { if (layerRaster == null) raw.recycle() }
            }
        } catch (t: Throwable) { result.recycle(); throw t
        } finally { mask?.recycle() }
        return result
    }

    /** Unpositioned layer pixels shared by export and the bounded interactive preview cache. */
    fun rasterLayer(width: Int, height: Int, frame: Int, layer: StudioLayer, strokes: List<CanvasStroke>,
                    videoFrames: Map<Int, Bitmap>, images: Map<String, Bitmap>): Bitmap {
        val raw = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(raw)
        val image = if (layer.type == LayerType.VIDEO) videoFrames[frame] else images[layer.id]
        image?.let { canvas.drawBitmap(it, null, Rect(0,0,width,height), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)) }
        if (layer.type != LayerType.VIDEO) for (stroke in strokes.filter { it.layerId == layer.id && it.frameIndex == frame }) {
            if (stroke.fillSeed != null) floodFill(raw, (stroke.fillSeed.x * (width - 1)).toInt(), (stroke.fillSeed.y * (height - 1)).toInt(), stroke.colorArgb.toInt(), stroke.opacity, stroke.fillTolerance)
            else drawStroke(canvas, stroke, width, height)
        }
        return raw
    }

    fun layerOffset(layer: StudioLayer, frame: Int, anchors: List<TrackedAnchor>): Pair<Float, Float> {
        val anchor = anchors.firstOrNull { it.pinnedLayerId == layer.id }
        val pos = anchor?.framePositions?.get(frame); val base = anchor?.framePositions?.get(0)
        return (layer.offsetX + if (pos != null && base != null) pos.first - base.first else 0f) to
            (layer.offsetY + if (pos != null && base != null) pos.second - base.second else 0f)
    }

    private fun blend(mode: StudioBlendMode): PorterDuffXfermode? = when (mode) {
        StudioBlendMode.NORMAL -> null
        StudioBlendMode.MULTIPLY -> PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
        StudioBlendMode.SCREEN -> PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        StudioBlendMode.OVERLAY -> PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
        StudioBlendMode.ADD -> PorterDuffXfermode(PorterDuff.Mode.ADD)
    }

    fun drawStroke(canvas: Canvas, stroke: CanvasStroke, width: Int, height: Int) {
        if (stroke.points.isEmpty()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stroke.colorArgb.toInt()
            alpha = (stroke.opacity.coerceIn(0f, 1f) * Color.alpha(color)).toInt()
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            xfermode = if (stroke.alphaLocked) PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP) else if (stroke.isEraser) PorterDuffXfermode(PorterDuff.Mode.CLEAR) else blend(stroke.blendMode)
            if (!stroke.isEraser && stroke.feathering > .05f && !stroke.isVector) maskFilter = BlurMaskFilter((stroke.feathering * 14f * width / 1000f).coerceAtLeast(.2f), BlurMaskFilter.Blur.NORMAL)
        }
        fun brush(p: StrokePoint) = (stroke.baseWidth * width / 1000f * p.pressure.coerceIn(.1f, 1f)).coerceAtLeast(.3f)
        if (stroke.points.size == 1) {
            val p = stroke.points.first(); canvas.drawCircle(p.x * width, p.y * height, brush(p) / 2, paint); return
        }
        for (i in 1 until stroke.points.size) {
            val a = stroke.points[i - 1]; val b = stroke.points[i]
            paint.strokeWidth = (brush(a) + brush(b)) / 2f
            canvas.drawLine(a.x * width, a.y * height, b.x * width, b.y * height, paint)
        }
    }

    /** Tolerance-aware connected region fill; transparent pixels compare by alpha, not hidden RGB. */
    fun floodFill(bitmap: Bitmap, seedX: Int, seedY: Int, color: Int, opacity: Float, tolerance: Int) {
        val w = bitmap.width; val h = bitmap.height
        val sx = seedX.coerceIn(0, w - 1); val sy = seedY.coerceIn(0, h - 1)
        val pixels = IntArray(w * h); bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val target = pixels[sy * w + sx]; val tol = tolerance.coerceIn(0, 255)
        fun match(c: Int): Boolean {
            if (abs(Color.alpha(c) - Color.alpha(target)) > tol) return false
            if (Color.alpha(c) <= tol && Color.alpha(target) <= tol) return true
            return abs(Color.red(c) - Color.red(target)) <= tol && abs(Color.green(c) - Color.green(target)) <= tol && abs(Color.blue(c) - Color.blue(target)) <= tol
        }
        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var read = 0; var write = 0
        fun enqueue(i: Int) { if (!visited[i] && match(pixels[i])) { visited[i] = true; queue[write++] = i } }
        enqueue(sy * w + sx)
        val alpha = (opacity.coerceIn(0f, 1f) * 255).toInt()
        val replacement = (color and 0x00FFFFFF) or (alpha shl 24)
        while (read < write) {
            val i = queue[read++]; pixels[i] = replacement
            val x = i % w
            if (x > 0) enqueue(i - 1)
            if (x < w - 1) enqueue(i + 1)
            if (i >= w) enqueue(i - w)
            if (i < w * (h - 1)) enqueue(i + w)
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }
}
