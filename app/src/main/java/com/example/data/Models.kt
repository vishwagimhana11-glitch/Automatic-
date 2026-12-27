package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class SourceType(val label: String) {
    TOPIC("Topic"),
    ARTICLE("Article"),
    GITHUB("GitHub Repo");

    companion object {
        fun fromRaw(raw: String?): SourceType =
            entries.firstOrNull { it.name == raw } ?: TOPIC
    }
}

enum class VideoFormat(val label: String, val ratio: String, val defaultScenes: Int) {
    VIDEO_16_9("YouTube Video", "16:9", 6),
    SHORT_9_16("YouTube Short", "9:16", 4);

    companion object {
        fun fromRaw(raw: String?): VideoFormat =
            entries.firstOrNull { it.name == raw } ?: VIDEO_16_9
    }
}

enum class ProjectStatus(val label: String) {
    DRAFT("Draft"),
    REVIEW("Review"),
    APPROVED("Approved"),
    SCHEDULED("Scheduled"),
    PUBLISHED("Published");

    companion object {
        fun fromRaw(raw: String?): ProjectStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

@Keep
@IgnoreExtraProperties
data class SceneItem(
    val label: String = "",
    val durationSec: Long = 10L,
    val narration: String = "",
    val visualPrompt: String = "",
    val caption: String = "",
) {
    fun toMap(): Map<String, Any> = mapOf(
        "label" to label.trim().take(80),
        "durationSec" to durationSec.coerceIn(1L, 600L),
        "narration" to narration.trim().take(2000),
        "visualPrompt" to visualPrompt.trim().take(800),
        "caption" to caption.trim().take(200),
    )

    companion object {
        fun fromMap(map: Map<String, Any?>): SceneItem = SceneItem(
            label = (map["label"] as? String).orEmpty(),
            durationSec = (map["durationSec"] as? Number)?.toLong() ?: 10L,
            narration = (map["narration"] as? String).orEmpty(),
            visualPrompt = (map["visualPrompt"] as? String).orEmpty(),
            caption = (map["caption"] as? String).orEmpty(),
        )
    }
}

@Keep
@IgnoreExtraProperties
data class ChannelProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val channelName: String = "My Creator Channel",
    val niche: String = "Tech & AI",
    val defaultTone: String = "Energetic & Clear",
    val targetAudience: String = "Curious developers and creators",
    val speechRate: Double = 1.0,
    val speechPitch: Double = 1.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class VideoProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val sourceType: String = SourceType.TOPIC.name,
    val sourceInput: String = "",
    val format: String = VideoFormat.VIDEO_16_9.name,
    val tone: String = "Energetic & Clear",
    val status: String = ProjectStatus.REVIEW.name,
    val hookScore: Long = 0L,
    val estimatedDurationSec: Long = 0L,
    val strategySummary: String = "",
    val targetAudience: String = "",
    val angle: String = "",
    val retentionTips: List<String> = emptyList(),
    val altTitles: List<String> = emptyList(),
    val seoDescription: String = "",
    val seoTags: List<String> = emptyList(),
    val hashtags: List<String> = emptyList(),
    val thumbnailHeadline: String = "",
    val thumbnailPrompt: String = "",
    val thumbnailMood: String = "",
    val cta: String = "",
    val scenes: List<SceneItem> = emptyList(),
    val scheduledAtEpochMs: Long? = null,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedSourceType: SourceType get() = SourceType.fromRaw(sourceType)
    val parsedFormat: VideoFormat get() = VideoFormat.fromRaw(format)
    val parsedStatus: ProjectStatus get() = ProjectStatus.fromRaw(status)

    fun computedTotalDurationSec(): Long =
        scenes.sumOf { it.durationSec }.takeIf { it > 0L } ?: estimatedDurationSec

    fun buildTimestampsBlock(): String {
        var elapsed = 0L
        return scenes.joinToString("\n") { scene ->
            val stamp = formatDuration(elapsed)
            elapsed += scene.durationSec.coerceAtLeast(1L)
            "$stamp ${scene.label.ifBlank { "Scene" }}"
        }
    }

    fun toExportMarkdown(): String = buildString {
        appendLine("# $title")
        appendLine()
        appendLine("- **Format:** ${parsedFormat.label} (${parsedFormat.ratio})")
        appendLine("- **Source:** ${parsedSourceType.label} — $sourceInput")
        appendLine("- **Status:** ${parsedStatus.label}")
        appendLine("- **Tone:** $tone")
        appendLine("- **Hook Score:** $hookScore/100")
        appendLine("- **Runtime:** ${formatDuration(computedTotalDurationSec())}")
        appendLine()
        appendLine("## Strategy Brief")
        appendLine(strategySummary)
        appendLine("- **Audience:** $targetAudience")
        appendLine("- **Angle:** $angle")
        if (retentionTips.isNotEmpty()) {
            appendLine("- **Retention Tips:**")
            retentionTips.forEach { appendLine("  - $it") }
        }
        appendLine()
        appendLine("## Scene-by-Scene Script")
        var elapsed = 0L
        scenes.forEachIndexed { idx, scene ->
            val start = formatDuration(elapsed)
            elapsed += scene.durationSec.coerceAtLeast(1L)
            val end = formatDuration(elapsed)
            appendLine("### ${idx + 1}. ${scene.label} ($start - $end)")
            appendLine("**Narration:** ${scene.narration}")
            appendLine("**Visual Prompt:** ${scene.visualPrompt}")
            appendLine("**On-Screen Caption:** ${scene.caption}")
            appendLine()
        }
        appendLine("**CTA:** $cta")
        appendLine()
        appendLine("## SEO Package")
        if (altTitles.isNotEmpty()) {
            appendLine("**Alternative Titles:**")
            altTitles.forEach { appendLine("- $it") }
            appendLine()
        }
        appendLine("**Description:**")
        appendLine(seoDescription)
        appendLine()
        appendLine("**Chapters:**")
        appendLine(buildTimestampsBlock())
        appendLine()
        appendLine("**Tags:** ${seoTags.joinToString(", ")}")
        appendLine("**Hashtags:** ${hashtags.joinToString(" ")}")
        appendLine()
        appendLine("## Thumbnail Brief")
        appendLine("- **Headline:** $thumbnailHeadline")
        appendLine("- **Mood:** $thumbnailMood")
        appendLine("- **Prompt:** $thumbnailPrompt")
        if (!notes.isNullOrBlank()) {
            appendLine()
            appendLine("## Review Notes")
            appendLine(notes)
        }
    }
}

fun formatDuration(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val mins = safe / 60L
    val secs = safe % 60L
    return "%02d:%02d".format(mins, secs)
}

data class GitHubRepoSummary(
    val fullName: String,
    val description: String,
    val stars: Int,
    val language: String,
    val topics: List<String>,
    val readmeExcerpt: String,
    val url: String,
) {
    fun toPromptContext(): String = buildString {
        appendLine("Repository: $fullName")
        appendLine("URL: $url")
        if (description.isNotBlank()) appendLine("Description: $description")
        appendLine("Language: ${language.ifBlank { "Multi-language" }} | Stars: $stars")
        if (topics.isNotEmpty()) appendLine("Topics: ${topics.joinToString(", ")}")
        if (readmeExcerpt.isNotBlank()) {
            appendLine("README Excerpt:")
            appendLine(readmeExcerpt)
        }
    }
}

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}
