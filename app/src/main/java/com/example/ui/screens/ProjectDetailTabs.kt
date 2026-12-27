package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.VoiceoverState
import com.example.data.ProjectStatus
import com.example.data.SceneItem
import com.example.data.VideoFormat
import com.example.data.VideoProject
import com.example.data.formatDuration
import com.example.ui.ThumbnailGenState
import com.example.ui.components.HookScoreRing
import com.example.ui.components.VoicePlayChip
import com.example.ui.theme.AmberWarm
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.StudioCyan

fun copyTextToClipboard(context: Context, label: String, text: String, onCopied: () -> Unit) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    onCopied()
}

fun shareProjectMarkdown(context: Context, project: VideoProject) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, project.title)
        putExtra(Intent.EXTRA_TEXT, project.toExportMarkdown())
    }
    context.startActivity(Intent.createChooser(shareIntent, "Export TubeAgent Production Pack"))
}

@Composable
fun ScriptScenesTab(
    project: VideoProject,
    voiceState: VoiceoverState,
    rewriteBusyIndex: Int?,
    isLocked: Boolean,
    onPlayScene: (Int, String) -> Unit,
    onPlayAll: () -> Unit,
    onStopVoice: () -> Unit,
    onEditScene: (Int, SceneItem) -> Unit,
    onAiRewriteScene: (Int, String) -> Unit,
) {
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var rewritingIndex by remember { mutableStateOf<Int?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(14.dp),
                ) {
                    Column {
                        Text("Voiceover Preview", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${project.scenes.size} scenes · ${formatDuration(project.computedTotalDurationSec())}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    VoicePlayChip(
                        isPlaying = voiceState.isSpeaking,
                        label = if (voiceState.isSpeaking) "Stop" else "Play All",
                        onClick = { if (voiceState.isSpeaking) onStopVoice() else onPlayAll() },
                        modifier = Modifier.testTag("play_all_voiceover_button"),
                    )
                }
            }
        }

        var runningOffset = 0L
        val offsets = project.scenes.map { scene ->
            val start = runningOffset
            runningOffset += scene.durationSec.coerceAtLeast(1L)
            start to runningOffset
        }

        itemsIndexed(project.scenes) { idx, scene ->
            val (startSec, endSec) = offsets.getOrElse(idx) { 0L to scene.durationSec }
            val isThisSpeaking = voiceState.isSpeaking && voiceState.activeSceneIndex == idx
            val isRewriting = rewriteBusyIndex == idx

            Surface(
                color = if (isThisSpeaking) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(
                    1.dp,
                    if (isThisSpeaking) CrimsonPrimary else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text(
                                    text = "${formatDuration(startSec)}–${formatDuration(endSec)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StudioCyan,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${idx + 1}. ${scene.label.ifBlank { "Scene" }}",
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        Row {
                            IconButton(
                                onClick = {
                                    if (isThisSpeaking) onStopVoice() else onPlayScene(idx, scene.narration)
                                },
                            ) {
                                Icon(
                                    if (isThisSpeaking) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play scene narration",
                                    tint = if (isThisSpeaking) CrimsonPrimary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            if (!isLocked) {
                                IconButton(onClick = { editingIndex = idx }) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "Edit scene",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = scene.narration,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    if (scene.caption.isNotBlank()) {
                        Surface(
                            color = ObsidianCanvas,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "CAPTION: \"${scene.caption}\"",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberWarm,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }

                    if (scene.visualPrompt.isNotBlank()) {
                        Text(
                            text = "Visual: ${scene.visualPrompt}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (!isLocked) {
                        OutlinedButton(
                            onClick = { rewritingIndex = idx },
                            enabled = rewriteBusyIndex == null,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            if (isRewriting) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(if (isRewriting) "Rewriting..." else "AI Rewrite Scene")
                        }
                    }
                }
            }
        }

        if (project.cta.isNotBlank()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, StudioCyan.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Closing CTA", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                        Spacer(Modifier.height(4.dp))
                        Text(project.cta, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }

    val editIdx = editingIndex
    if (editIdx != null && editIdx in project.scenes.indices) {
        EditSceneDialog(
            scene = project.scenes[editIdx],
            onDismiss = { editingIndex = null },
            onSave = { updated ->
                onEditScene(editIdx, updated)
                editingIndex = null
            },
        )
    }

    val rwIdx = rewritingIndex
    if (rwIdx != null && rwIdx in project.scenes.indices) {
        AiRewriteDialog(
            sceneLabel = project.scenes[rwIdx].label,
            onDismiss = { rewritingIndex = null },
            onSubmit = { instruction ->
                onAiRewriteScene(rwIdx, instruction)
                rewritingIndex = null
            },
        )
    }
}

@Composable
fun StrategyTab(project: VideoProject) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(16.dp),
                ) {
                    HookScoreRing(score = project.hookScore.toInt(), size = 64.dp, strokeWidth = 6.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Hook Strength Score", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Source: ${project.parsedSourceType.label} · ${project.tone}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        item {
            InfoBlockCard("Strategy Summary", project.strategySummary.ifBlank { "No summary generated." })
        }
        item {
            InfoBlockCard("Unique Storytelling Angle", project.angle.ifBlank { "—" })
        }
        item {
            InfoBlockCard("Target Audience", project.targetAudience.ifBlank { "—" })
        }
        if (project.retentionTips.isNotEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Retention Optimization Tips", style = MaterialTheme.typography.titleSmall, color = EmeraldReady)
                        project.retentionTips.forEach { tip ->
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldReady, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(tip, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
        item { InfoBlockCard("Original Source Input", project.sourceInput) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SeoPackageTab(
    project: VideoProject,
    isLocked: Boolean,
    onSelectTitle: (String) -> Unit,
    onCopied: (String) -> Unit,
) {
    val context = LocalContext.current
    val fullDescription = remember(project) {
        buildString {
            appendLine(project.seoDescription)
            val chapters = project.buildTimestampsBlock()
            if (chapters.isNotBlank()) {
                appendLine()
                appendLine("Chapters:")
                appendLine(chapters)
            }
            if (project.hashtags.isNotEmpty()) {
                appendLine()
                append(project.hashtags.joinToString(" "))
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Primary Title", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                        IconButton(
                            onClick = {
                                copyTextToClipboard(context, "Title", project.title) { onCopied("Title copied") }
                            },
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy title", modifier = Modifier.size(18.dp))
                        }
                    }
                    Text(project.title, style = MaterialTheme.typography.titleMedium)

                    if (project.altTitles.isNotEmpty() && !isLocked) {
                        Spacer(Modifier.height(4.dp))
                        Text("A/B Test Alternatives (tap to use)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        project.altTitles.forEach { alt ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectTitle(alt) },
                            ) {
                                Text(
                                    text = alt,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("SEO Description + Chapters", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                        IconButton(
                            onClick = {
                                copyTextToClipboard(context, "Description", fullDescription) { onCopied("Description copied") }
                            },
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy description", modifier = Modifier.size(18.dp))
                        }
                    }
                    Text(fullDescription, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (project.seoTags.isNotEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Keywords & Tags (${project.seoTags.size})", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                            IconButton(
                                onClick = {
                                    copyTextToClipboard(context, "Tags", project.seoTags.joinToString(", ")) {
                                        onCopied("Tags copied")
                                    }
                                },
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy tags", modifier = Modifier.size(18.dp))
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            project.seoTags.forEach { tag ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(
                                        text = tag,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ThumbnailTab(
    project: VideoProject,
    thumbnailState: ThumbnailGenState,
    onGenerateThumbnail: () -> Unit,
    onCopied: (String) -> Unit,
) {
    val context = LocalContext.current
    val aspect = if (project.parsedFormat == VideoFormat.SHORT_9_16) 9f / 16f else 16f / 9f

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(if (project.parsedFormat == VideoFormat.SHORT_9_16) 3f / 4f else aspect)
                        .clip(MaterialTheme.shapes.large)
                        .background(
                            Brush.linearGradient(listOf(ObsidianCanvas, Color(0xFF2B121D)))
                        ),
                ) {
                    when (thumbnailState) {
                        is ThumbnailGenState.Success -> {
                            Image(
                                bitmap = thumbnailState.bitmap.asImageBitmap(),
                                contentDescription = "Generated AI thumbnail preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (project.thumbnailHeadline.isNotBlank()) {
                                Surface(
                                    color = ObsidianCanvas.copy(alpha = 0.72f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(14.dp),
                                ) {
                                    Text(
                                        text = project.thumbnailHeadline.uppercase(),
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                        is ThumbnailGenState.Loading -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(20.dp)) {
                                CircularProgressIndicator(color = CrimsonPrimary)
                                Spacer(Modifier.height(10.dp))
                                Text("Generating AI thumbnail...", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Image synthesis can take 30–60 seconds.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        is ThumbnailGenState.Error -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(20.dp)) {
                                Text(
                                    text = thumbnailState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        ThumbnailGenState.Idle -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(20.dp)) {
                                Icon(Icons.Rounded.Image, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(36.dp))
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = project.thumbnailHeadline.ifBlank { "Thumbnail Concept" },
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                )
                                Text(
                                    text = project.thumbnailMood.ifBlank { "Tap below to generate background artwork" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Button(
                onClick = onGenerateThumbnail,
                enabled = thumbnailState !is ThumbnailGenState.Loading,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("generate_thumbnail_button"),
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Generate AI Thumbnail (Blaze Plan)")
            }
        }

        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Visual Generation Prompt", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                        IconButton(
                            onClick = {
                                copyTextToClipboard(context, "Thumbnail Prompt", project.thumbnailPrompt) {
                                    onCopied("Prompt copied")
                                }
                            },
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy prompt", modifier = Modifier.size(18.dp))
                        }
                    }
                    Text(project.thumbnailPrompt.ifBlank { "No prompt available." }, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun InfoBlockCard(title: String, body: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = StudioCyan)
            Text(body, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun EditSceneDialog(
    scene: SceneItem,
    onDismiss: () -> Unit,
    onSave: (SceneItem) -> Unit,
) {
    var label by remember { mutableStateOf(scene.label) }
    var duration by remember { mutableStateOf(scene.durationSec.toString()) }
    var narration by remember { mutableStateOf(scene.narration) }
    var caption by remember { mutableStateOf(scene.caption) }
    var visual by remember { mutableStateOf(scene.visualPrompt) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Scene") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Scene Label") }, singleLine = true)
                OutlinedTextField(value = duration, onValueChange = { duration = it.filter(Char::isDigit) }, label = { Text("Duration (sec)") }, singleLine = true)
                OutlinedTextField(value = narration, onValueChange = { narration = it }, label = { Text("Narration Script") }, minLines = 3, maxLines = 5)
                OutlinedTextField(value = caption, onValueChange = { caption = it }, label = { Text("On-Screen Caption") }, singleLine = true)
                OutlinedTextField(value = visual, onValueChange = { visual = it }, label = { Text("Visual Prompt") }, minLines = 2, maxLines = 3)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        SceneItem(
                            label = label.ifBlank { scene.label },
                            durationSec = (duration.toLongOrNull() ?: scene.durationSec).coerceIn(3L, 600L),
                            narration = narration,
                            visualPrompt = visual,
                            caption = caption,
                        )
                    )
                }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun AiRewriteDialog(
    sceneLabel: String,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    var instruction by remember { mutableStateOf("Make it punchier and tighten the hook.") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("AI Rewrite: $sceneLabel") },
        text = {
            OutlinedTextField(
                value = instruction,
                onValueChange = { instruction = it },
                label = { Text("How should the agent improve this scene?") },
                minLines = 2,
                maxLines = 4,
            )
        },
        confirmButton = {
            Button(onClick = { onSubmit(instruction) }) { Text("Rewrite") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
