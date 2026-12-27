package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Topic
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AgentStage
import com.example.data.ChannelProfile
import com.example.data.SourceType
import com.example.data.VideoFormat
import com.example.ui.GenerationUiState
import com.example.ui.GitHubFetchState
import com.example.ui.theme.AmberWarm
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.StudioCyan

private val TONE_PRESETS = listOf(
    "Energetic & Clear",
    "Tutorial Step-by-Step",
    "Tech News Punchy",
    "Storytelling",
    "Analytical Deep Dive",
)

private val LANGUAGE_PRESETS = listOf("English", "Sinhala", "Sinhala + English")

@Composable
fun CreatePipelineScreen(
    initialSourceType: SourceType,
    channelProfile: ChannelProfile?,
    generationState: GenerationUiState,
    gitHubState: GitHubFetchState,
    onFetchGitHub: (String) -> Unit,
    onClearGitHub: () -> Unit,
    onGenerate: (SourceType, String, VideoFormat, String, Int, String) -> Unit,
    onResetGeneration: () -> Unit,
    onProjectCreated: (String) -> Unit,
) {
    var sourceType by remember(initialSourceType) { mutableStateOf(initialSourceType) }
    var sourceInput by remember {
        mutableStateOf(
            if (initialSourceType == SourceType.GITHUB) "https://github.com/darkzOGx/youtube-automation-agent" else ""
        )
    }
    var format by remember { mutableStateOf(VideoFormat.VIDEO_16_9) }
    var tone by remember(channelProfile?.defaultTone) {
        mutableStateOf(channelProfile?.defaultTone?.takeIf { it.isNotBlank() } ?: "Energetic & Clear")
    }
    var language by remember { mutableStateOf("English") }
    var sceneCount by remember { mutableFloatStateOf(6f) }

    LaunchedEffect(generationState) {
        if (generationState is GenerationUiState.Success) {
            val id = generationState.projectId
            onResetGeneration()
            onProjectCreated(id)
        }
    }

    LaunchedEffect(format) {
        sceneCount = if (format == VideoFormat.SHORT_9_16) 4f else 6f
    }

    val isRunning = generationState is GenerationUiState.Running

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column {
                    Text(
                        text = "New Automation Run",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Feed any topic, article, or GitHub repo to your 4-agent production team.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Source Type Segmented Tabs
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SourceType.entries.forEach { option ->
                        val selected = option == sourceType
                        val icon = when (option) {
                            SourceType.TOPIC -> Icons.Rounded.Topic
                            SourceType.ARTICLE -> Icons.Rounded.Description
                            SourceType.GITHUB -> Icons.Rounded.Code
                        }
                        Surface(
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.dp,
                                if (selected) CrimsonPrimary else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = !isRunning) {
                                    sourceType = option
                                    onClearGitHub()
                                    if (option == SourceType.GITHUB && sourceInput.isBlank()) {
                                        sourceInput = "https://github.com/darkzOGx/youtube-automation-agent"
                                    }
                                }
                                .testTag("source_tab_${option.name.lowercase()}"),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                            ) {
                                Icon(
                                    icon,
                                    contentDescription = option.label,
                                    tint = if (selected) CrimsonPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Source Input
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val label = when (sourceType) {
                        SourceType.TOPIC -> "Video Topic or Idea"
                        SourceType.ARTICLE -> "Article Text or Notes"
                        SourceType.GITHUB -> "GitHub Repository URL"
                    }
                    val placeholder = when (sourceType) {
                        SourceType.TOPIC -> "e.g., How to build an automated YouTube Shorts studio with Gemini AI"
                        SourceType.ARTICLE -> "Paste article summary, bullet notes, or key points to narrate..."
                        SourceType.GITHUB -> "https://github.com/owner/repo"
                    }
                    OutlinedTextField(
                        value = sourceInput,
                        onValueChange = { sourceInput = it },
                        enabled = !isRunning,
                        label = { Text(label) },
                        placeholder = { Text(placeholder) },
                        minLines = if (sourceType == SourceType.ARTICLE) 4 else 2,
                        maxLines = if (sourceType == SourceType.ARTICLE) 7 else 3,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pipeline_source_input"),
                    )

                    if (sourceType == SourceType.GITHUB) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedButton(
                                onClick = { onFetchGitHub(sourceInput) },
                                enabled = !isRunning && gitHubState !is GitHubFetchState.Loading,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("fetch_github_button"),
                            ) {
                                if (gitHubState is GitHubFetchState.Loading) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Preview Repo Metadata")
                            }
                        }

                        when (gitHubState) {
                            is GitHubFetchState.Success -> {
                                val repo = gitHubState.summary
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                    shape = MaterialTheme.shapes.medium,
                                    border = BorderStroke(1.dp, StudioCyan.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(
                                                text = repo.fullName,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = StudioCyan,
                                            )
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Rounded.Star, contentDescription = "Stars", tint = AmberWarm, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(3.dp))
                                                Text(
                                                    text = "${repo.stars}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = AmberWarm,
                                                )
                                            }
                                        }
                                        if (repo.description.isNotBlank()) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = repo.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = "Language: ${repo.language.ifBlank { "Mixed" }} · README loaded (${repo.readmeExcerpt.length} chars)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            is GitHubFetchState.Error -> {
                                Text(
                                    text = gitHubState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            else -> Unit
                        }
                    }
                }
            }

            // Output Format
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Format & Aspect Ratio", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        VideoFormat.entries.forEach { option ->
                            val selected = option == format
                            val icon = if (option == VideoFormat.SHORT_9_16) Icons.Rounded.Smartphone else Icons.Rounded.SmartDisplay
                            Surface(
                                color = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) StudioCyan else MaterialTheme.colorScheme.outlineVariant,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable(enabled = !isRunning) { format = option }
                                    .testTag("format_${option.name.lowercase()}"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(14.dp),
                                ) {
                                    Icon(
                                        icon,
                                        contentDescription = option.label,
                                        tint = if (selected) StudioCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(option.label, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            option.ratio,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) StudioCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Tone & Language
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Narration Tone", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(TONE_PRESETS) { preset ->
                            FilterChip(
                                selected = tone == preset,
                                onClick = { tone = preset },
                                enabled = !isRunning,
                                label = { Text(preset) },
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Script Language", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(LANGUAGE_PRESETS) { lang ->
                            FilterChip(
                                selected = language == lang,
                                onClick = { language = lang },
                                enabled = !isRunning,
                                label = { Text(lang) },
                            )
                        }
                    }
                }
            }

            // Scene Count Slider
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Scene Breakdown Count", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${sceneCount.toInt()} scenes",
                                style = MaterialTheme.typography.labelMedium,
                                color = CrimsonPrimary,
                            )
                        }
                        Slider(
                            value = sceneCount,
                            onValueChange = { sceneCount = it },
                            enabled = !isRunning,
                            valueRange = 3f..8f,
                            steps = 4,
                        )
                    }
                }
            }

            // Active Generation Progress Stepper
            if (generationState is GenerationUiState.Running) {
                item {
                    AgentProgressCard(
                        activeStage = generationState.stage,
                        streamedChars = generationState.streamedChars,
                    )
                }
            }

            if (generationState is GenerationUiState.Error) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = generationState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }

            // Launch Button
            item {
                Button(
                    onClick = {
                        onGenerate(
                            sourceType,
                            sourceInput,
                            format,
                            tone,
                            sceneCount.toInt(),
                            language,
                        )
                    },
                    enabled = !isRunning && sourceInput.trim().length >= 3,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("run_pipeline_button"),
                ) {
                    if (isRunning) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Agents Running...")
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Run 4-Agent Pipeline",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun AgentProgressCard(activeStage: AgentStage, streamedChars: Int) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, StudioCyan.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    "Pipeline Executing",
                    style = MaterialTheme.typography.titleMedium,
                    color = StudioCyan,
                )
                Text(
                    "$streamedChars chars",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LinearProgressIndicator(
                color = StudioCyan,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
            )
            AgentStage.entries.forEach { stage ->
                val done = stage.ordinal < activeStage.ordinal
                val current = stage == activeStage
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when {
                        done -> Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = "Done",
                            tint = EmeraldReady,
                            modifier = Modifier.size(18.dp),
                        )
                        current -> CircularProgressIndicator(
                            color = CrimsonPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                        else -> Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stage.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = when {
                                current -> Color.White
                                done -> EmeraldReady
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        Text(
                            text = stage.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
