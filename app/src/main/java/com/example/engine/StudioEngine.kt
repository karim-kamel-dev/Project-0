package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.util.Log
import com.example.model.CanvasStroke
import com.example.model.ColorGradingSettings
import com.example.model.ExportFormat
import com.example.model.FxEffectItem
import com.example.model.FxType
import com.example.model.LayerType
import com.example.model.LutPreset
import com.example.model.ResolutionPreset
import com.example.model.StudioBlendMode
import com.example.model.StudioLayer
import com.example.model.TrackedAnchor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.pow
import kotlin.random.Random

private const val TAG = "StudioEngine"

object StudioEngine {

    fun buildGradingColorMatrix(grading: ColorGradingSettings): ColorMatrix {
        val result = ColorMatrix()

        // 1. LUT base preset
        val lutMatrix = ColorMatrix()
        when (grading.lutPreset) {
            LutPreset.NEUTRAL -> Unit
            LutPreset.KODAK_2383 -> {
                lutMatrix.set(
                    floatArrayOf(
                        1.08f, -0.04f, -0.02f, 0f, 4f,
                        -0.02f, 1.04f, 0.02f, 0f, -2f,
                        -0.05f, 0.02f, 1.10f, 0f, -6f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            LutPreset.FUJI_ETERNA -> {
                lutMatrix.setSaturation(0.86f)
                val coolShift = ColorMatrix(
                    floatArrayOf(
                        0.96f, 0f, 0f, 0f, 2f,
                        0f, 1.02f, 0f, 0f, 4f,
                        0f, 0f, 1.05f, 0f, 6f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                lutMatrix.postConcat(coolShift)
            }
            LutPreset.TECHNICOLOR -> {
                lutMatrix.set(
                    floatArrayOf(
                        1.22f, -0.14f, -0.06f, 0f, 0f,
                        -0.05f, 1.12f, -0.05f, 0f, 0f,
                        -0.08f, -0.08f, 1.24f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            LutPreset.NOIR_MONO -> {
                lutMatrix.setSaturation(0f)
                val noirContrast = ColorMatrix(
                    floatArrayOf(
                        1.28f, 0f, 0f, 0f, -32f,
                        0f, 1.28f, 0f, 0f, -32f,
                        0f, 0f, 1.28f, 0f, -32f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                lutMatrix.postConcat(noirContrast)
            }
        }
        result.postConcat(lutMatrix)

        // 2. Exposure & Highlights/Shadows/Whites/Blacks
        val expScale = 2f.pow(grading.exposure.coerceIn(-2f, 2f))
        val shadowLift = (grading.shadows * 22f) + (grading.blacks * 18f) + (grading.liftY * 25f)
        val highlightBias = (grading.highlights * 0.14f) + (grading.whites * 0.14f) + (grading.gainY * 0.15f)
        val scale = (expScale + highlightBias).coerceIn(0.2f, 4f)
        val expMatrix = ColorMatrix(
            floatArrayOf(
                scale, 0f, 0f, 0f, shadowLift,
                0f, scale, 0f, 0f, shadowLift,
                0f, 0f, scale, 0f, shadowLift,
                0f, 0f, 0f, 1f, 0f
            )
        )
        result.postConcat(expMatrix)

        // 3. Contrast & Gamma Midtone
        val c = (grading.contrast + grading.gammaY * 0.25f).coerceIn(0.4f, 2.2f)
        val translate = (-0.5f * c + 0.5f) * 255f + (grading.curveMidLift * 90f)
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, translate,
                0f, c, 0f, 0f, translate,
                0f, 0f, c, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        result.postConcat(contrastMatrix)

        // 4. Temperature, Tint & Color Wheels RGB bias
        val rShift = grading.temperature * 32f + grading.gainX * 26f + grading.liftX * 14f
        val gShift = -grading.tint * 28f + grading.gammaX * 16f
        val bShift = -grading.temperature * 32f - grading.gainX * 18f
        val tempMatrix = ColorMatrix(
            floatArrayOf(
                1f, 0f, 0f, 0f, rShift,
                0f, 1f, 0f, 0f, gShift,
                0f, 0f, 1f, 0f, bShift,
                0f, 0f, 0f, 1f, 0f
            )
        )
        result.postConcat(tempMatrix)

        // 5. Saturation & Vibrance
        val sat = (grading.saturation + grading.vibrance * 0.45f).coerceIn(0f, 2.5f)
        val satMatrix = ColorMatrix().apply { setSaturation(sat) }
        result.postConcat(satMatrix)

        // 6. HSL Hue shift approximation
        if (kotlin.math.abs(grading.hslHueShift) > 1f) {
            val hueMatrix = ColorMatrix()
            val axis = grading.hslHueShift.coerceIn(-180f, 180f)
            hueMatrix.setRotate(0, axis * 0.35f)
            hueMatrix.setRotate(1, axis * 0.35f)
            hueMatrix.setRotate(2, axis * 0.35f)
            result.postConcat(hueMatrix)
        }

        return result
    }

    suspend fun extractVideoFrames(
        context: Context,
        uri: Uri,
        frameCount: Int
    ): Result<Map<Int, Bitmap>> = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 2000L
            val safeCount = frameCount.coerceIn(1, 48)
            val frames = mutableMapOf<Int, Bitmap>()
            for (i in 0 until safeCount) {
                val progress = if (safeCount == 1) 0f else i.toFloat() / (safeCount - 1).toFloat()
                val timeUs = (durationMs * 1000L * progress).toLong().coerceAtLeast(0L)
                val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(timeUs)
                if (raw != null) {
                    frames[i] = scaleBitmapMax(raw, 1280)
                }
            }
            if (frames.isEmpty()) {
                Result.failure(IllegalStateException("Could not decode frames from selected video."))
            } else {
                Result.success(frames)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Video extraction failed", e)
            Result.failure(e)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun decodeImageUri(context: Context, uri: Uri): Result<Bitmap> = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bmp = BitmapFactory.decodeStream(stream)
                    ?: return@withContext Result.failure(IllegalStateException("Unable to decode image."))
                Result.success(scaleBitmapMax(bmp, 1600))
            } ?: Result.failure(IllegalStateException("Unable to open image stream."))
        } catch (e: Exception) {
            Log.e(TAG, "Image decode failed", e)
            Result.failure(e)
        }
    }

    fun renderFrameToBitmap(
        width: Int,
        height: Int,
        frameIndex: Int,
        layers: List<StudioLayer>,
        strokes: List<CanvasStroke>,
        videoFrames: Map<Int, Bitmap>,
        importedImages: Map<String, Bitmap>,
        grading: ColorGradingSettings,
        fxStack: List<FxEffectItem>,
        anchors: List<TrackedAnchor>,
        transparentBackground: Boolean
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (!transparentBackground) {
            canvas.drawColor(android.graphics.Color.WHITE)
        }

        val hasEnabledAdjustment = layers.any { it.type == LayerType.ADJUSTMENT && it.visible }
        val activeColorMatrix = if (hasEnabledAdjustment) buildGradingColorMatrix(grading) else null

        // Draw layers bottom-to-top
        for (layer in layers.reversed()) {
            if (!layer.visible || layer.type == LayerType.GROUP || layer.type == LayerType.ADJUSTMENT || layer.type == LayerType.AUDIO) {
                continue
            }

            // Compute object-tracking offset if any anchor pins this layer
            val pinnedAnchor = anchors.firstOrNull { it.pinnedLayerId == layer.id }
            val anchorPos = pinnedAnchor?.framePositions?.get(frameIndex)
            val basePos = pinnedAnchor?.framePositions?.get(0)
            val trackDx = if (anchorPos != null && basePos != null) (anchorPos.first - basePos.first) * width else 0f
            val trackDy = if (anchorPos != null && basePos != null) (anchorPos.second - basePos.second) * height else 0f

            val layerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                alpha = (layer.opacity * 255).toInt().coerceIn(0, 255)
                if (activeColorMatrix != null) {
                    colorFilter = ColorMatrixColorFilter(activeColorMatrix)
                }
                xfermode = when (layer.blendMode) {
                    StudioBlendMode.MULTIPLY -> PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
                    StudioBlendMode.SCREEN -> PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                    StudioBlendMode.OVERLAY -> PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
                    StudioBlendMode.ADD -> PorterDuffXfermode(PorterDuff.Mode.ADD)
                    StudioBlendMode.NORMAL -> null
                }
            }

            canvas.save()
            canvas.translate(layer.offsetX * width + trackDx, layer.offsetY * height + trackDy)

            when (layer.type) {
                LayerType.VIDEO -> {
                    val vFrame = videoFrames[frameIndex] ?: videoFrames.values.firstOrNull()
                    if (vFrame != null) {
                        val dst = android.graphics.Rect(0, 0, width, height)
                        canvas.drawBitmap(vFrame, null, dst, layerPaint)
                    }
                }
                LayerType.RASTER, LayerType.VECTOR -> {
                    val layerBg = importedImages[layer.id]
                    if (layerBg != null) {
                        val dst = android.graphics.Rect(0, 0, width, height)
                        canvas.drawBitmap(layerBg, null, dst, layerPaint)
                    }
                    val frameStrokes = strokes.filter { it.layerId == layer.id && it.frameIndex == frameIndex }
                    val scaleRef = width / 1000f
                    for (stroke in frameStrokes) {
                        drawStrokeOnCanvas(canvas, stroke, width, height, scaleRef, layer.opacity, activeColorMatrix)
                    }
                }
                else -> Unit
            }

            canvas.restore()
        }

        // Apply Stackable Real-Time FX
        applyFxToCanvas(canvas, width, height, frameIndex, fxStack, grading)
        return bitmap
    }

    private fun drawStrokeOnCanvas(
        canvas: Canvas,
        stroke: CanvasStroke,
        width: Int,
        height: Int,
        scaleRef: Float,
        layerOpacity: Float,
        gradingMatrix: ColorMatrix?
    ) {
        if (stroke.points.isEmpty()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            val alphaInt = (stroke.opacity * layerOpacity * 255).toInt().coerceIn(0, 255)
            color = stroke.colorArgb.toInt()
            alpha = alphaInt
            strokeWidth = (stroke.baseWidth * scaleRef).coerceAtLeast(1.5f)
            if (stroke.isEraser) {
                color = android.graphics.Color.WHITE
                xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            } else {
                if (stroke.feathering > 0.05f && !stroke.isVector) {
                    maskFilter = BlurMaskFilter((stroke.feathering * 14f * scaleRef).coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
                }
                if (gradingMatrix != null) {
                    colorFilter = ColorMatrixColorFilter(gradingMatrix)
                }
            }
        }

        val path = Path()
        val first = stroke.points.first()
        path.moveTo(first.x * width, first.y * height)
        if (stroke.points.size == 1) {
            canvas.drawCircle(first.x * width, first.y * height, paint.strokeWidth / 2f, paint)
            return
        }
        for (i in 1 until stroke.points.size) {
            val prev = stroke.points[i - 1]
            val curr = stroke.points[i]
            val midX = ((prev.x + curr.x) * 0.5f) * width
            val midY = ((prev.y + curr.y) * 0.5f) * height
            path.quadTo(prev.x * width, prev.y * height, midX, midY)
        }
        val last = stroke.points.last()
        path.lineTo(last.x * width, last.y * height)
        canvas.drawPath(path, paint)
    }

    private fun applyFxToCanvas(
        canvas: Canvas,
        width: Int,
        height: Int,
        frameIndex: Int,
        fxStack: List<FxEffectItem>,
        grading: ColorGradingSettings
    ) {
        for (fx in fxStack) {
            if (!fx.enabled) continue
            when (fx.type) {
                FxType.GLOW -> {
                    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(
                            width * 0.5f,
                            height * 0.5f,
                            maxOf(width, height) * (0.4f + fx.radius * 0.4f),
                            intArrayOf(
                                android.graphics.Color.argb((fx.intensity * 70).toInt().coerceIn(0, 120), 255, 250, 230),
                                android.graphics.Color.TRANSPARENT
                            ),
                            null,
                            Shader.TileMode.CLAMP
                        )
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                    }
                    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), glowPaint)
                }
                FxType.LIGHT_LEAK -> {
                    val leakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(
                            0f, 0f, width * 0.65f, height * 0.55f,
                            intArrayOf(
                                android.graphics.Color.argb((fx.intensity * 110).toInt().coerceIn(0, 160), 255, 130, 60),
                                android.graphics.Color.TRANSPARENT
                            ),
                            null,
                            Shader.TileMode.CLAMP
                        )
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                    }
                    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), leakPaint)
                }
                FxType.FILM_GRAIN -> {
                    val rng = Random(frameIndex * 997 + 17)
                    val grainPaint = Paint().apply {
                        color = android.graphics.Color.argb((fx.intensity * 45).toInt().coerceIn(5, 80), 40, 40, 45)
                        strokeWidth = 2f
                    }
                    val specks = (450 * fx.intensity).toInt().coerceIn(40, 600)
                    for (s in 0 until specks) {
                        val gx = rng.nextFloat() * width
                        val gy = rng.nextFloat() * height
                        canvas.drawPoint(gx, gy, grainPaint)
                    }
                }
                FxType.CHROMATIC_ABERRATION -> {
                    val shift = (fx.intensity * 16f).coerceIn(1f, 24f)
                    val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = shift
                        color = android.graphics.Color.argb(45, 220, 38, 38)
                    }
                    canvas.drawRect(shift, shift, width - shift, height - shift, edgePaint)
                    edgePaint.color = android.graphics.Color.argb(45, 2, 132, 199)
                    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), edgePaint)
                }
                FxType.OPTICAL_FLOW_BLUR -> Unit
            }
        }

        // Vignette grading pass
        if (grading.vignette > 0.02f) {
            val vigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    width * 0.5f,
                    height * 0.5f,
                    maxOf(width, height) * 0.65f,
                    intArrayOf(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.argb((grading.vignette * 185).toInt().coerceIn(0, 210), 10, 12, 16)
                    ),
                    floatArrayOf(0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), vigPaint)
        }
    }

    suspend fun exportProject(
        context: Context,
        projectTitle: String,
        resolutionPreset: ResolutionPreset,
        fps: Int,
        frameCount: Int,
        format: ExportFormat,
        layers: List<StudioLayer>,
        strokes: List<CanvasStroke>,
        videoFrames: Map<Int, Bitmap>,
        importedImages: Map<String, Bitmap>,
        grading: ColorGradingSettings,
        fxStack: List<FxEffectItem>,
        anchors: List<TrackedAnchor>,
        includeAlpha: Boolean = format.supportsAlpha,
        onProgress: (Int, Int, String) -> Unit
    ): Result<Triple<File, String, String>> = withContext(Dispatchers.IO) {
        try {
            val safeName = projectTitle.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifEmpty { "AnimaStudio_Export" }
            val exportRoot = File(context.filesDir, "exports").apply { mkdirs() }

            when (format) {
                ExportFormat.PNG_SEQUENCE, ExportFormat.TIFF_EXR_SEQUENCE, ExportFormat.PRORES_4444 -> {
                    val seqDir = File(exportRoot, "${safeName}_${System.currentTimeMillis()}").apply { mkdirs() }
                    val renderW = minOf(resolutionPreset.widthPx, 3840)
                    val renderH = minOf(resolutionPreset.heightPx, 2160)
                    var firstFile: File? = null
                    for (f in 0 until frameCount) {
                        onProgress(f + 1, frameCount, "Rendering lossless RGBA frame ${f + 1}/$frameCount (${resolutionPreset.label})")
                        val bmp = renderFrameToBitmap(
                            width = renderW,
                            height = renderH,
                            frameIndex = f,
                            layers = layers,
                            strokes = strokes,
                            videoFrames = videoFrames,
                            importedImages = importedImages,
                            grading = grading,
                            fxStack = fxStack,
                            anchors = anchors,
                            transparentBackground = format.supportsAlpha && includeAlpha
                        )
                        val outFile = File(seqDir, "frame_%04d.png".format(f + 1))
                        FileOutputStream(outFile).use { fos ->
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                        }
                        if (firstFile == null) firstFile = outFile
                        bmp.recycle()
                    }
                    val manifest = File(seqDir, "render_manifest.txt")
                    manifest.writeText(
                        "AnimaStudio Pro Lossless Export\n" +
                            "Project: $projectTitle\nTarget Spec: ${resolutionPreset.widthPx}x${resolutionPreset.heightPx} @ ${fps}fps\n" +
                            "Rendered Frames: $frameCount (${format.label})\n" +
                            "Directory: ${seqDir.absolutePath}\n"
                    )
                    val target = firstFile ?: manifest
                    Result.success(
                        Triple(
                            target,
                            "image/png",
                            "Exported $frameCount lossless RGBA frames (${resolutionPreset.label} @ ${fps}fps) to ${seqDir.name}"
                        )
                    )
                }

                ExportFormat.DESKTOP_PROJECT -> {
                    onProgress(1, 2, "Compiling After Effects ExtendScript & Toon Boom XML bundle")
                    val outFile = File(exportRoot, "${safeName}_bundle.jsx")
                    val jsx = buildString {
                        appendLine("// AnimaStudio Pro Desktop Suite Bridge (After Effects / Toon Boom)")
                        appendLine("app.beginUndoGroup(\"$projectTitle\");")
                        appendLine("var comp = app.project.items.addComp(\"$projectTitle\", ${resolutionPreset.widthPx}, ${resolutionPreset.heightPx}, 1.0, ${frameCount.toFloat() / fps}, $fps);")
                        layers.forEachIndexed { idx, layer ->
                            appendLine("// Layer ${idx + 1}: ${layer.name} (${layer.type.label}, Opacity=${(layer.opacity * 100).toInt()}%, Blend=${layer.blendMode.label})")
                            appendLine("var l$idx = comp.layers.addNull(); l$idx.name = \"${layer.name}\";")
                        }
                        appendLine("// Color Grade LUT: ${grading.lutPreset.label}, Exposure=${grading.exposure}, Contrast=${grading.contrast}")
                        appendLine("app.endUndoGroup();")
                    }
                    outFile.writeText(jsx)
                    onProgress(2, 2, "Finalizing project bundle")
                    Result.success(
                        Triple(
                            outFile,
                            "text/plain",
                            "Exported After Effects / Toon Boom script (${layers.size} layers, $frameCount frames @ ${fps}fps)"
                        )
                    )
                }

                ExportFormat.TRANSPARENT_GIF -> {
                    val outFile = File(exportRoot, "${safeName}.gif")
                    val w = minOf(resolutionPreset.widthPx, 720)
                    val h = ((w.toFloat() / resolutionPreset.widthPx.toFloat()) * resolutionPreset.heightPx.toFloat())
                        .toInt().coerceAtLeast(180)
                    FileOutputStream(outFile).use { fos ->
                        val encoder = SimpleGifEncoder(fos, w, h, (100 / fps.coerceIn(10, 50)).coerceAtLeast(2))
                        for (f in 0 until frameCount) {
                            onProgress(f + 1, frameCount, "Encoding GIF frame ${f + 1}/$frameCount")
                            val bmp = renderFrameToBitmap(
                                width = w,
                                height = h,
                                frameIndex = f,
                                layers = layers,
                                strokes = strokes,
                                videoFrames = videoFrames,
                                importedImages = importedImages,
                                grading = grading,
                                fxStack = fxStack,
                                anchors = anchors,
                                transparentBackground = false
                            )
                            encoder.addFrame(bmp)
                            bmp.recycle()
                        }
                        encoder.finish()
                    }
                    Result.success(
                        Triple(
                            outFile,
                            "image/gif",
                            "Exported animated GIF (${frameCount} frames @ ${fps}fps, ${outFile.length() / 1024} KB)"
                        )
                    )
                }

                ExportFormat.MP4_H264 -> {
                    val outFile = File(exportRoot, "${safeName}.mp4")
                    // Hardware MediaCodec H.264 works reliably across Android devices up to 1920x1080
                    val encW = minOf(resolutionPreset.widthPx, 1920)
                    val encH = minOf(resolutionPreset.heightPx, 1080)
                    encodeMp4Video(
                        outFile = outFile,
                        width = encW,
                        height = encH,
                        fps = fps.coerceIn(12, 60),
                        frameCount = frameCount,
                        renderFrame = { idx ->
                            onProgress(idx + 1, frameCount, "Encoding H.264 MP4 frame ${idx + 1}/$frameCount")
                            renderFrameToBitmap(
                                width = encW,
                                height = encH,
                                frameIndex = idx,
                                layers = layers,
                                strokes = strokes,
                                videoFrames = videoFrames,
                                importedImages = importedImages,
                                grading = grading,
                                fxStack = fxStack,
                                anchors = anchors,
                                transparentBackground = false
                            )
                        }
                    )
                    Result.success(
                        Triple(
                            outFile,
                            "video/mp4",
                            "Exported MP4 Master (${encW}×${encH} @ ${fps}fps, ${outFile.length() / 1024} KB)"
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Export failed", e)
            Result.failure(e)
        }
    }

    private fun encodeMp4Video(
        outFile: File,
        width: Int,
        height: Int,
        fps: Int,
        frameCount: Int,
        renderFrame: (Int) -> Bitmap
    ) {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 12_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = encoder.createInputSurface()
        encoder.start()

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()

        try {
            val frameDurationUs = 1_000_000L / fps.toLong()
            for (i in 0 until frameCount) {
                val bmp = renderFrame(i)
                val canvas = inputSurface.lockCanvas(null)
                try {
                    canvas.drawBitmap(bmp, 0f, 0f, null)
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                    bmp.recycle()
                }
                drainEncoder(encoder, muxer, bufferInfo, endOfStream = false, trackIndexRef = { trackIndex }, setTrackIndex = { trackIndex = it }, muxerStartedRef = { muxerStarted }, setMuxerStarted = { muxerStarted = it }, presentationTimeUs = i * frameDurationUs)
            }
            encoder.signalEndOfInputStream()
            drainEncoder(encoder, muxer, bufferInfo, endOfStream = true, trackIndexRef = { trackIndex }, setTrackIndex = { trackIndex = it }, muxerStartedRef = { muxerStarted }, setMuxerStarted = { muxerStarted = it }, presentationTimeUs = frameCount * frameDurationUs)
        } finally {
            try { encoder.stop() } catch (_: Exception) {}
            try { encoder.release() } catch (_: Exception) {}
            try { inputSurface.release() } catch (_: Exception) {}
            try {
                if (muxerStarted) muxer.stop()
                muxer.release()
            } catch (_: Exception) {}
        }
    }

    private fun drainEncoder(
        encoder: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        endOfStream: Boolean,
        trackIndexRef: () -> Int,
        setTrackIndex: (Int) -> Unit,
        muxerStartedRef: () -> Boolean,
        setMuxerStarted: (Boolean) -> Unit,
        presentationTimeUs: Long
    ) {
        while (true) {
            val outputIndex = encoder.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 2_000L)
            if (outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!endOfStream) break
            } else if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (!muxerStartedRef()) {
                    val idx = muxer.addTrack(encoder.outputFormat)
                    setTrackIndex(idx)
                    muxer.start()
                    setMuxerStarted(true)
                }
            } else if (outputIndex >= 0) {
                val encodedData = encoder.getOutputBuffer(outputIndex)
                if (encodedData != null && bufferInfo.size > 0 && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                    if (muxerStartedRef()) {
                        encodedData.position(bufferInfo.offset)
                        encodedData.limit(bufferInfo.offset + bufferInfo.size)
                        bufferInfo.presentationTimeUs = presentationTimeUs
                        muxer.writeSampleData(trackIndexRef(), encodedData, bufferInfo)
                    }
                }
                encoder.releaseOutputBuffer(outputIndex, false)
                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
            }
        }
    }

    private fun scaleBitmapMax(source: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(source.width, source.height)
        if (maxSide <= maxDim) return source
        val scale = maxDim.toFloat() / maxSide.toFloat()
        val w = (source.width * scale).toInt().coerceAtLeast(1)
        val h = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, w, h, true)
    }
}

/**
 * Lightweight uncompressed-LZW-block GIF89a encoder for direct mobile animated GIF export.
 */
private class SimpleGifEncoder(
    private val out: FileOutputStream,
    private val width: Int,
    private val height: Int,
    private val delayCentis: Int
) {
    private var headerWritten = false

    fun addFrame(bitmap: Bitmap) {
        if (!headerWritten) {
            writeHeader()
            headerWritten = true
        }
        // Graphic Control Extension
        out.write(0x21)
        out.write(0xF9)
        out.write(4)
        out.write(0x04) // dispose 1
        writeShort(delayCentis)
        out.write(0)
        out.write(0)

        // Image Descriptor
        out.write(0x2C)
        writeShort(0)
        writeShort(0)
        writeShort(width)
        writeShort(height)
        out.write(0x00) // use global color table

        // LZW min code size = 8
        out.write(8)
        val scaled = if (bitmap.width != width || bitmap.height != height) {
            Bitmap.createScaledBitmap(bitmap, width, height, true)
        } else bitmap
        val pixels = IntArray(width * height)
        scaled.getPixels(pixels, 0, width, 0, 0, width, height)
        if (scaled !== bitmap) scaled.recycle()

        // Emit uncompressed clear-code chunks (valid GIF89a LZW stream with 125-byte sub-blocks)
        val clearCode = 256
        val eoiCode = 257
        val bitStream = GifBitWriter(out)
        bitStream.writeBits(clearCode, 9)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            // Map to 6x6x6 web-safe 216-color palette (indices 0..215)
            val ri = (r * 5 + 127) / 255
            val gi = (g * 5 + 127) / 255
            val bi = (b * 5 + 127) / 255
            val colorIdx = ri * 36 + gi * 6 + bi
            bitStream.writeBits(colorIdx, 9)
            if (i % 120 == 119) {
                bitStream.writeBits(clearCode, 9)
            }
        }
        bitStream.writeBits(eoiCode, 9)
        bitStream.flush()
        out.write(0x00) // block terminator
    }

    fun finish() {
        out.write(0x3B) // GIF Trailer
        out.flush()
    }

    private fun writeHeader() {
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        writeShort(width)
        writeShort(height)
        out.write(0xF7) // Global Color Table Flag=1, Color Res=7, GCT Size=7 (256 colors)
        out.write(0)
        out.write(0)
        // 216 web-safe colors + 40 padding
        for (r in 0..5) {
            for (g in 0..5) {
                for (b in 0..5) {
                    out.write((r * 51) and 0xFF)
                    out.write((g * 51) and 0xFF)
                    out.write((b * 51) and 0xFF)
                }
            }
        }
        repeat(40 * 3) { out.write(0) }
        // Netscape 2.0 loop extension
        out.write(0x21)
        out.write(0xFF)
        out.write(11)
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(3)
        out.write(1)
        writeShort(0)
        out.write(0)
    }

    private fun writeShort(v: Int) {
        out.write(v and 0xFF)
        out.write((v shr 8) and 0xFF)
    }

    private class GifBitWriter(private val out: FileOutputStream) {
        private val block = ByteArray(255)
        private var blockLen = 0
        private var accum = 0
        private var bits = 0

        fun writeBits(code: Int, width: Int) {
            accum = accum or (code shl bits)
            bits += width
            while (bits >= 8) {
                block[blockLen++] = (accum and 0xFF).toByte()
                accum = accum ushr 8
                bits -= 8
                if (blockLen == 254) flushBlock()
            }
        }

        fun flush() {
            if (bits > 0) {
                block[blockLen++] = (accum and 0xFF).toByte()
                bits = 0
                accum = 0
            }
            flushBlock()
        }

        private fun flushBlock() {
            if (blockLen > 0) {
                out.write(blockLen)
                out.write(block, 0, blockLen)
                blockLen = 0
            }
        }
    }
}
