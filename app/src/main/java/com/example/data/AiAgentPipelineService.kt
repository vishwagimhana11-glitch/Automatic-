package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiAgentPipeline"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

enum class AgentStage(val title: String, val subtitle: String) {
    STRATEGY("Strategy Agent", "Analyzing hook, angle & audience"),
    SCRIPT("Script Writer Agent", "Drafting narrated scenes & captions"),
    SEO("SEO Optimizer Agent", "Optimizing titles, description & tags"),
    THUMBNAIL("Thumbnail Designer", "Composing high-CTR visual concept"),
}

class AiAgentPipelineService {

    private val sceneSchema = Schema.obj(
        properties = mapOf(
            "label" to Schema.string(description = "Short scene title like Hook, Problem, Demo, or CTA"),
            "durationSec" to Schema.integer(description = "Estimated scene duration in seconds"),
            "narration" to Schema.string(description = "Natural spoken voiceover script for this scene"),
            "visualPrompt" to Schema.string(description = "Detailed visual/B-roll prompt for video editors or image/video generators"),
            "caption" to Schema.string(description = "Punchy short on-screen subtitle caption (max 10 words)"),
        )
    )

    private val packageSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Best high-CTR YouTube title under 90 characters"),
            "altTitles" to Schema.array(items = Schema.string(), description = "3 alternative A/B test titles"),
            "hookScore" to Schema.integer(description = "Estimated hook strength score between 60 and 99"),
            "strategySummary" to Schema.string(description = "Concise content strategy summary"),
            "targetAudience" to Schema.string(description = "Primary viewer profile"),
            "angle" to Schema.string(description = "Unique storytelling hook angle"),
            "retentionTips" to Schema.array(items = Schema.string(), description = "3-4 concrete retention tips"),
            "seoDescription" to Schema.string(description = "Engaging YouTube description without timestamps (added automatically)"),
            "seoTags" to Schema.array(items = Schema.string(), description = "8-12 searchable YouTube keyword tags"),
            "hashtags" to Schema.array(items = Schema.string(), description = "3-6 hashtags starting with #"),
            "thumbnailHeadline" to Schema.string(description = "Bold 2-4 word thumbnail text overlay"),
            "thumbnailMood" to Schema.string(description = "Color contrast and lighting mood"),
            "thumbnailPrompt" to Schema.string(description = "Detailed thumbnail visual generation prompt with no text overlay"),
            "cta" to Schema.string(description = "Strong closing call-to-action line"),
            "scenes" to Schema.array(items = sceneSchema, description = "Ordered scene-by-scene video script"),
        )
    )

    private val rewriteSceneSchema = Schema.obj(
        properties = mapOf(
            "label" to Schema.string(),
            "durationSec" to Schema.integer(),
            "narration" to Schema.string(),
            "visualPrompt" to Schema.string(),
            "caption" to Schema.string(),
        )
    )

    private fun systemPrompt() = content("system") {
        text(
            "You are TubeAgent, a multi-agent YouTube production team inspired by autonomous video automation workflows " +
                "(Strategy Agent, Script Writer Agent, SEO Optimizer Agent, and Thumbnail Designer Agent). " +
                "Produce crisp, high-retention, accurate creator scripts without hype fluff or fabricated statistics."
        )
    }

    private fun createStructuredModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        maxTokens: Int = 8192,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = systemPrompt(),
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = maxTokens
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private val primaryPackageModel by lazy {
        createStructuredModel("gemini-4-hydrogen", ThinkingLevel.LOW, packageSchema, 8192)
    }

    private val fallbackPackageModel by lazy {
        createStructuredModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, packageSchema, 8192)
    }

    private val primarySceneModel by lazy {
        createStructuredModel("gemini-4-hydrogen", ThinkingLevel.LOW, rewriteSceneSchema, 2048)
    }

    private val fallbackSceneModel by lazy {
        createStructuredModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, rewriteSceneSchema, 2048)
    }

    private val thumbnailModel16x9 by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(AspectRatio.LANDSCAPE_16x9)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )
    }

    private val thumbnailModel9x16 by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(AspectRatio.PORTRAIT_9x16)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateVideoPackage(
        userId: String,
        sourceType: SourceType,
        sourceInput: String,
        enrichedContext: String,
        format: VideoFormat,
        tone: String,
        sceneCount: Int,
        channelProfile: ChannelProfile?,
        language: String,
        onStageUpdate: (AgentStage, Int) -> Unit,
    ): Result<VideoProject> {
        return try {
            onStageUpdate(AgentStage.STRATEGY, 0)
            val channelContext = if (channelProfile != null) {
                "Channel Name: ${channelProfile.channelName}\n" +
                    "Niche: ${channelProfile.niche}\n" +
                    "Default Audience: ${channelProfile.targetAudience}\n"
            } else {
                ""
            }
            val durationHint = if (format == VideoFormat.SHORT_9_16) {
                "Target a punchy vertical YouTube Short (35-58 seconds total across $sceneCount scenes)."
            } else {
                "Target an engaging widescreen YouTube video (2-5 minutes total across $sceneCount scenes)."
            }

            val prompt = buildString {
                appendLine("Generate a complete YouTube automation production package.")
                appendLine("Source Type: ${sourceType.label}")
                appendLine("Format: ${format.label} (${format.ratio})")
                appendLine("Requested Narration Tone: $tone")
                appendLine("Output Language: $language")
                appendLine(durationHint)
                appendLine("Exact scene count: ${sceneCount.coerceIn(3, 10)}")
                if (channelContext.isNotBlank()) appendLine(channelContext)
                appendLine("--- SOURCE CONTENT ---")
                appendLine(enrichedContext.ifBlank { sourceInput }.take(3500))
                appendLine("--- END SOURCE ---")
                appendLine("Ensure scene 1 is a strong scroll-stopping hook and the final scene delivers the CTA.")
            }

            val jsonString = runWithFallback(primaryPackageModel, fallbackPackageModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        val len = buffer.length
                        when {
                            len < 300 -> onStageUpdate(AgentStage.STRATEGY, len)
                            len < 1100 -> onStageUpdate(AgentStage.SCRIPT, len)
                            len < 1800 -> onStageUpdate(AgentStage.SEO, len)
                            else -> onStageUpdate(AgentStage.THUMBNAIL, len)
                        }
                    }
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("AI model returned an empty response."))
            }

            val obj = JSONObject(jsonString)
            val scenesArr = obj.optJSONArray("scenes")
            val scenes = buildList {
                if (scenesArr != null) {
                    for (i in 0 until scenesArr.length()) {
                        val s = scenesArr.optJSONObject(i) ?: continue
                        add(
                            SceneItem(
                                label = s.optString("label", "Scene ${i + 1}").take(80),
                                durationSec = s.optLong("durationSec", if (format == VideoFormat.SHORT_9_16) 10L else 25L)
                                    .coerceIn(3L, 600L),
                                narration = s.optString("narration", "").take(2000),
                                visualPrompt = s.optString("visualPrompt", "").take(800),
                                caption = s.optString("caption", "").take(200),
                            )
                        )
                    }
                }
            }

            val project = VideoProject(
                userId = userId,
                title = obj.optString("title", sourceInput.take(80)).take(160),
                sourceType = sourceType.name,
                sourceInput = sourceInput.take(2000),
                format = format.name,
                tone = tone.take(60),
                status = ProjectStatus.REVIEW.name,
                hookScore = obj.optLong("hookScore", 82L).coerceIn(0L, 100L),
                estimatedDurationSec = scenes.sumOf { it.durationSec }.coerceIn(0L, 3600L),
                strategySummary = obj.optString("strategySummary", "").take(2000),
                targetAudience = obj.optString("targetAudience", "").take(300),
                angle = obj.optString("angle", "").take(500),
                retentionTips = obj.optStringList("retentionTips", 10),
                altTitles = obj.optStringList("altTitles", 6),
                seoDescription = obj.optString("seoDescription", "").take(5000),
                seoTags = obj.optStringList("seoTags", 25),
                hashtags = obj.optStringList("hashtags", 15),
                thumbnailHeadline = obj.optString("thumbnailHeadline", "").take(120),
                thumbnailPrompt = obj.optString("thumbnailPrompt", "").take(1500),
                thumbnailMood = obj.optString("thumbnailMood", "").take(120),
                cta = obj.optString("cta", "").take(500),
                scenes = scenes,
            )
            Result.success(project)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Pipeline generation timed out", e)
            Result.failure(IllegalStateException("Generation timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Pipeline generation failed", e)
            Result.failure(e)
        }
    }

    suspend fun regenerateScene(
        projectTitle: String,
        tone: String,
        scene: SceneItem,
        instruction: String,
    ): Result<SceneItem> {
        return try {
            val prompt = buildString {
                appendLine("Rewrite this single YouTube video scene for higher retention.")
                appendLine("Video Title: $projectTitle")
                appendLine("Tone: $tone")
                appendLine("Current Scene Label: ${scene.label}")
                appendLine("Current Duration (sec): ${scene.durationSec}")
                appendLine("Current Narration: ${scene.narration}")
                appendLine("Current Visual Prompt: ${scene.visualPrompt}")
                appendLine("Creator Instruction: ${instruction.ifBlank { "Make the hook punchier and clearer." }}")
            }
            val jsonString = runWithFallback(primarySceneModel, fallbackSceneModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("Empty rewrite returned."))
            }
            val obj = JSONObject(jsonString)
            Result.success(
                SceneItem(
                    label = obj.optString("label", scene.label).take(80),
                    durationSec = obj.optLong("durationSec", scene.durationSec).coerceIn(3L, 600L),
                    narration = obj.optString("narration", scene.narration).take(2000),
                    visualPrompt = obj.optString("visualPrompt", scene.visualPrompt).take(800),
                    caption = obj.optString("caption", scene.caption).take(200),
                )
            )
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Scene rewrite timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Scene rewrite failed", e)
            Result.failure(e)
        }
    }

    suspend fun generateThumbnailPreview(
        promptText: String,
        format: VideoFormat,
    ): Result<Bitmap> {
        return try {
            val model = if (format == VideoFormat.SHORT_9_16) thumbnailModel9x16 else thumbnailModel16x9
            val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
                val response = model.generateContent(
                    "Create a bold, high-contrast YouTube thumbnail background artwork with zero embedded text: $promptText"
                )
                response.candidates.firstOrNull()
                    ?.content?.parts
                    ?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()
                    ?.image
            }
            if (bitmap != null) {
                Result.success(bitmap)
            } else {
                Result.failure(IllegalStateException("No thumbnail image was returned by the model."))
            }
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Thumbnail generation timed out after 60 seconds."))
        } catch (e: QuotaExceededException) {
            Result.failure(IllegalStateException("Image generation quota exceeded. Requires Firebase Blaze plan or try later."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Thumbnail generation failed", e)
            Result.failure(e)
        }
    }

    private fun JSONObject.optStringList(key: String, maxItems: Int): List<String> {
        val arr = optJSONArray(key) ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length().coerceAtMost(maxItems)) {
                val item = arr.optString(i).trim()
                if (item.isNotBlank()) add(item)
            }
        }
    }
}
