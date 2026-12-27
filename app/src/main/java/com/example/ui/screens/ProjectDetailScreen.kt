package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.VoiceoverState
import com.example.data.ProjectStatus
import com.example.data.SceneItem
import com.example.data.VideoProject
import com.example.ui.ThumbnailGenState
import com.example.ui.components.FormatBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.EmeraldReady

private val DETAIL_TABS = listOf("Script", "Strategy", "SEO", "Thumb")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectDetailScreen(
    project: VideoProject?,
    voiceState: VoiceoverState,
    rewriteBusyIndex: Int?,
    thumbnailState: ThumbnailGenState,
    onBack: () -> Unit,
    onUpdateStatus: (ProjectStatus) -> Unit,
    onSchedule: (Long) -> Unit,
    onSelectTitle: (String) -> Unit,
    onEditScene: (Int, SceneItem) -> Unit,
    onAiRewriteScene: (Int, String) -> Unit,
    onGenerateThumbnail: () -> Unit,
    onPlayScene: (Int, String) -> Unit,
    onPlayAll: (List<Pair<Int, String>>) -> Unit,
    onStopVoice: () -> Unit,
    onDelete: () -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showPublishConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (project == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Project not found", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onBack) { Text("Back to Studio") }
            }
        }
        return
    }

    val isLocked = project.parsedStatus == ProjectStatus.PUBLISHED

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
            },
            title = {
                Text(
                    text = project.title.ifBlank { "Studio Project" },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            actions = {
                IconButton(
                    onClick = { shareProjectMarkdown(context, project) },
                    modifier = Modifier.testTag("share_project_button"),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = "Export production pack")
                }
                IconButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.testTag("delete_project_button"),
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete project", tint = MaterialTheme.colorScheme.error)
                }
            },
        )

        // Workflow Action Strip
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusPill(project.parsedStatus)
                    FormatBadge(project.parsedFormat)
                    if (isLocked) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = EmeraldReady, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Locked", style = MaterialTheme.typography.labelSmall, color = EmeraldReady)
                        }
                    }
                }
                if (!isLocked) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (project.parsedStatus == ProjectStatus.REVIEW || project.parsedStatus == ProjectStatus.DRAFT) {
                            OutlinedButton(
                                onClick = { onUpdateStatus(ProjectStatus.APPROVED) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).testTag("approve_button"),
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Approve", maxLines = 1)
                            }
                        }
                        OutlinedButton(
                            onClick = { showDatePicker = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).testTag("schedule_button"),
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Schedule", maxLines = 1)
                        }
                        Button(
                            onClick = { showPublishConfirm = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).testTag("publish_button"),
                        ) {
                            Icon(Icons.Rounded.Publish, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Publish", maxLines = 1)
                        }
                    }
                }
            }
        }

        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            DETAIL_TABS.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(label) },
                )
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            when (selectedTab) {
                0 -> ScriptScenesTab(
                    project = project,
                    voiceState = voiceState,
                    rewriteBusyIndex = rewriteBusyIndex,
                    isLocked = isLocked,
                    onPlayScene = onPlayScene,
                    onPlayAll = {
                        onPlayAll(project.scenes.mapIndexed { idx, scene -> idx to scene.narration })
                    },
                    onStopVoice = onStopVoice,
                    onEditScene = onEditScene,
                    onAiRewriteScene = onAiRewriteScene,
                )
                1 -> StrategyTab(project = project)
                2 -> SeoPackageTab(
                    project = project,
                    isLocked = isLocked,
                    onSelectTitle = onSelectTitle,
                    onCopied = onToast,
                )
                3 -> ThumbnailTab(
                    project = project,
                    thumbnailState = thumbnailState,
                    onGenerateThumbnail = onGenerateThumbnail,
                    onCopied = onToast,
                )
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = project.scheduledAtEpochMs ?: (System.currentTimeMillis() + 86_400_000L)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val picked = datePickerState.selectedDateMillis
                        if (picked != null) onSchedule(picked)
                        showDatePicker = false
                    }
                ) { Text("Schedule") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showPublishConfirm) {
        AlertDialog(
            onDismissRequest = { showPublishConfirm = false },
            title = { Text("Mark as Published?") },
            text = {
                Text("Marking this production as Published locks the script and SEO package so your shipped record stays accurate. Export or share first if you still need to upload.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateStatus(ProjectStatus.PUBLISHED)
                        showPublishConfirm = false
                    }
                ) { Text("Mark Published") }
            },
            dismissButton = {
                TextButton(onClick = { showPublishConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Project?") },
            text = { Text("This permanently deletes \"${project.title}\" from your cloud studio.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }
}
