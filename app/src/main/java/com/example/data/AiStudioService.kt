package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.model.CanvasStroke
import com.example.model.RotoscopeResult
import com.example.model.StrokePoint
import com.example.model.StudioBlendMode
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

private const val TAG = "AiStudioService"

class AiStudioService {

    private val rotoscopeSchema = Schema.obj(
        properties = mapOf(
            "subjectLabel" to Schema.string(description = "Primary isolated foreground subject name"),
            "matteDescription" to Schema.string(description = "Contour & edge detail guidance for rotoscoping"),
            "suggestedAction" to Schema.string(description = "Recommended layer/mask workflow for the animator"),
            "left" to Schema.double(description = "Normalized left bound 0.0-1.0"),
            "top" to Schema.double(description = "Normalized top bound 0.0-1.0"),
            "right" to Schema.double(description = "Normalized right bound 0.0-1.0"),
            "bottom" to Schema.double(description = "Normalized bottom bound 0.0-1.0")
        )
    )

    private val inBetweenSchema = Schema.obj(
        properties = mapOf(
            "motionSummary" to Schema.string(description = "Brief description of interpolated motion arc"),
            "strokes" to Schema.array(
                description = "Interpolated strokes between Frame A and Frame B",
                items = Schema.obj(
                    properties = mapOf(
                        "points" to Schema.array(
                            description = "Normalized points (0.0 to 1.0) along the in-between stroke",
                            items = Schema.obj(
                                properties = mapOf(
                                    "x" to Schema.double(description = "Normalized X 0.0-1.0"),
                                    "y" to Schema.double(description = "Normalized Y 0.0-1.0"),
                                    "pressure" to Schema.double(description = "Stroke pressure 0.2-1.0")
                                )
                            )
                        )
                    )
                )
            )
        )
    )

    private val rotoscopeAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = rotoscopeSchema
            }
        )
    }

    private val inBetweenModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = inBetweenSchema
            }
        )
    }

    private val matteIsolationModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    suspend fun analyzeRotoscopeSubject(
        frameBitmap: Bitmap,
        generateIsolatedLayer: Boolean = false
    ): Result<RotoscopeResult> {
        return try {
            val scaled = scaleBitmapForAi(frameBitmap, 1024)
            val analysisJson = withTimeout(60_000L) {
                val response = rotoscopeAnalysisModel.generateContent(
                    content {
                        image(scaled)
                        text(
                            "Analyze this animation/video frame for rotoscoping and subject isolation. " +
                                "Identify the primary foreground subject, provide normalized bounding box coordinates " +
                                "(left, top, right, bottom in 0.0..1.0), edge contour notes, and a concise rotoscoping layer tip."
                        )
                    }
                )
                val raw = response.text ?: throw IllegalStateException("AI model returned empty rotoscope analysis.")
                JSONObject(raw)
            }

            val left = analysisJson.optDouble("left", 0.2).toFloat().coerceIn(0f, 0.9f)
            val top = analysisJson.optDouble("top", 0.15).toFloat().coerceIn(0f, 0.9f)
            val right = analysisJson.optDouble("right", 0.8).toFloat().coerceIn(left + 0.05f, 1f)
            val bottom = analysisJson.optDouble("bottom", 0.85).toFloat().coerceIn(top + 0.05f, 1f)

            var isolatedBitmap: Bitmap? = null
            if (generateIsolatedLayer) {
                isolatedBitmap = withTimeout(60_000L) {
                    val imgResponse = matteIsolationModel.generateContent(
                        content {
                            image(scaled)
                            text(
                                "Isolate the primary foreground subject ('${analysisJson.optString("subjectLabel", "Subject")}') " +
                                    "onto a pure solid #FFFFFF studio background, preserving clean sharp silhouette edges for 2D animation rotoscoping."
                            )
                        }
                    )
                    imgResponse.candidates.firstOrNull()
                        ?.content?.parts?.filterIsInstance<ImagePart>()
                        ?.firstOrNull()?.image
                }
            }

            Result.success(
                RotoscopeResult(
                    subjectLabel = analysisJson.optString("subjectLabel", "Foreground Subject"),
                    matteDescription = analysisJson.optString("matteDescription", "Clean silhouette detected."),
                    suggestedAction = analysisJson.optString("suggestedAction", "Place cel ink layer above isolated matte."),
                    boundingBoxNormalized = listOf(left, top, right, bottom),
                    isolatedBitmap = isolatedBitmap
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Rotoscope analysis timed out", e)
            Result.failure(Exception("AI rotoscoping timed out after 60 seconds. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Rotoscope analysis failed", e)
            Result.failure(e)
        }
    }

    suspend fun generateAiInBetween(
        frameABitmap: Bitmap,
        frameBBitmap: Bitmap,
        frameAStrokes: List<CanvasStroke>,
        frameBStrokes: List<CanvasStroke>,
        targetLayerId: String,
        targetFrameIndex: Int,
        activeColorArgb: Long,
        baseWidth: Float
    ): Result<Pair<String, List<CanvasStroke>>> {
        return try {
            val scaledA = scaleBitmapForAi(frameABitmap, 768)
            val scaledB = scaleBitmapForAi(frameBBitmap, 768)
            val strokeSummaryA = summarizeStrokes(frameAStrokes)
            val strokeSummaryB = summarizeStrokes(frameBStrokes)

            val responseJson = withTimeout(60_000L) {
                val response = inBetweenModel.generateContent(
                    content {
                        text("Keyframe A (previous):")
                        image(scaledA)
                        text("Keyframe B (next):")
                        image(scaledB)
                        text(
                            "Generate a smooth 50% midpoint in-between animation frame interpolating Keyframe A and Keyframe B. " +
                                "Stroke geometry hints for A: $strokeSummaryA. Stroke geometry hints for B: $strokeSummaryB. " +
                                "Return up to 12 smooth vector strokes with 4 to 16 normalized points (x, y in 0.0..1.0, pressure in 0.3..1.0)."
                        )
                    }
                )
                val raw = response.text ?: throw IllegalStateException("AI model returned empty in-between response.")
                JSONObject(raw)
            }

            val summary = responseJson.optString("motionSummary", "Synthesized midpoint in-between cel.")
            val strokesArray = responseJson.optJSONArray("strokes")
            val generatedStrokes = mutableListOf<CanvasStroke>()

            if (strokesArray != null) {
                for (i in 0 until strokesArray.length()) {
                    val strokeObj = strokesArray.optJSONObject(i) ?: continue
                    val ptsArr = strokeObj.optJSONArray("points") ?: continue
                    val pts = mutableListOf<StrokePoint>()
                    for (j in 0 until ptsArr.length()) {
                        val ptObj = ptsArr.optJSONObject(j) ?: continue
                        val x = ptObj.optDouble("x", 0.5).toFloat().coerceIn(0.01f, 0.99f)
                        val y = ptObj.optDouble("y", 0.5).toFloat().coerceIn(0.01f, 0.99f)
                        val p = ptObj.optDouble("pressure", 0.8).toFloat().coerceIn(0.2f, 1.0f)
                        pts.add(StrokePoint(x, y, p))
                    }
                    if (pts.size >= 2) {
                        generatedStrokes.add(
                            CanvasStroke(
                                id = "ai_inb_${UUID.randomUUID().toString().take(8)}",
                                layerId = targetLayerId,
                                frameIndex = targetFrameIndex,
                                isVector = true,
                                isEraser = false,
                                colorArgb = activeColorArgb,
                                baseWidth = baseWidth,
                                opacity = 1f,
                                feathering = 0f,
                                blendMode = StudioBlendMode.NORMAL,
                                points = pts
                            )
                        )
                    }
                }
            }

            if (generatedStrokes.isEmpty()) {
                return Result.failure(Exception("AI did not return drawable strokes between these keyframes."))
            }

            Result.success(summary to generatedStrokes)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI in-betweening timed out", e)
            Result.failure(Exception("AI In-Betweening timed out after 60 seconds. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI in-betweening failed", e)
            Result.failure(e)
        }
    }

    private fun summarizeStrokes(strokes: List<CanvasStroke>): String {
        if (strokes.isEmpty()) return "empty"
        return strokes.take(8).joinToString("; ") { stroke ->
            val first = stroke.points.firstOrNull()
            val last = stroke.points.lastOrNull()
            if (first != null && last != null) {
                "(${"%.2f".format(first.x)},${"%.2f".format(first.y)})->(${"%.2f".format(last.x)},${"%.2f".format(last.y)})"
            } else ""
        }
    }

    private fun scaleBitmapForAi(source: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(source.width, source.height)
        if (maxSide <= maxDim) return source
        val scale = maxDim.toFloat() / maxSide.toFloat()
        val w = (source.width * scale).toInt().coerceAtLeast(1)
        val h = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, w, h, true)
    }
}
