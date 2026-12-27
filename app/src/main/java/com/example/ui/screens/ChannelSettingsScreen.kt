package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.VoiceoverState
import com.example.data.ChannelProfile
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.StudioCyan
import kotlin.math.roundToInt

private const val SOURCE_REPO_URL = "https://github.com/darkzOGx/youtube-automation-agent"

@Composable
fun ChannelSettingsScreen(
    userEmail: String?,
    profile: ChannelProfile?,
    voiceState: VoiceoverState,
    onSaveProfile: (String, String, String, String, Double, Double) -> Unit,
    onUpdateVoiceParams: (Float, Float) -> Unit,
    onTestVoice: (String) -> Unit,
    onStopVoice: () -> Unit,
    onSignOut: () -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    var channelName by remember(profile?.channelName) {
        mutableStateOf(profile?.channelName ?: "My Creator Channel")
    }
    var niche by remember(profile?.niche) {
        mutableStateOf(profile?.niche ?: "AI & Tech")
    }
    var defaultTone by remember(profile?.defaultTone) {
        mutableStateOf(profile?.defaultTone ?: "Energetic & Clear")
    }
    var audience by remember(profile?.targetAudience) {
        mutableStateOf(profile?.targetAudience ?: "Developers and creators")
    }
    var speechRate by remember(profile?.speechRate) {
        mutableFloatStateOf((profile?.speechRate ?: 1.0).toFloat())
    }
    var speechPitch by remember(profile?.speechPitch) {
        mutableFloatStateOf((profile?.speechPitch ?: 1.0).toFloat())
    }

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
                        text = "Channel Settings",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = userEmail?.ifBlank { "Google Account" } ?: "Google Account",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioCyan,
                    )
                }
            }

            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Creator Persona", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = channelName,
                            onValueChange = { channelName = it },
                            label = { Text("Channel Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("settings_channel_name"),
                        )
                        OutlinedTextField(
                            value = niche,
                            onValueChange = { niche = it },
                            label = { Text("Primary Niche") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = defaultTone,
                            onValueChange = { defaultTone = it },
                            label = { Text("Default Narration Tone") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = audience,
                            onValueChange = { audience = it },
                            label = { Text("Target Audience") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Voiceover Engine (On-Device TTS)", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Speech Rate", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "${((speechRate * 100).roundToInt() / 100.0)}x",
                                style = MaterialTheme.typography.labelMedium,
                                color = CrimsonPrimary,
                            )
                        }
                        Slider(
                            value = speechRate,
                            onValueChange = {
                                speechRate = it
                                onUpdateVoiceParams(it, speechPitch)
                            },
                            valueRange = 0.6f..1.6f,
                        )
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Voice Pitch", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "${((speechPitch * 100).roundToInt() / 100.0)}x",
                                style = MaterialTheme.typography.labelMedium,
                                color = StudioCyan,
                            )
                        }
                        Slider(
                            value = speechPitch,
                            onValueChange = {
                                speechPitch = it
                                onUpdateVoiceParams(speechRate, it)
                            },
                            valueRange = 0.6f..1.5f,
                        )
                        OutlinedButton(
                            onClick = {
                                if (voiceState.isSpeaking) {
                                    onStopVoice()
                                } else {
                                    onUpdateVoiceParams(speechRate, speechPitch)
                                    onTestVoice("Welcome back to $channelName. Your TubeAgent pipeline is ready to roll.")
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(
                                if (voiceState.isSpeaking) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (voiceState.isSpeaking) "Stop Test" else "Test Voiceover")
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        onSaveProfile(
                            channelName,
                            niche,
                            defaultTone,
                            audience,
                            speechRate.toDouble(),
                            speechPitch.toDouble(),
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("save_settings_button"),
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save Channel Settings")
                }
            }

            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, StudioCyan.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Code, contentDescription = null, tint = StudioCyan, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Workflow Reference", style = MaterialTheme.typography.titleSmall)
                            }
                            IconButton(
                                onClick = {
                                    copyTextToClipboard(context, "GitHub Repo", SOURCE_REPO_URL) {
                                        onToast("Repo URL copied")
                                    }
                                },
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy repo URL", modifier = Modifier.size(18.dp))
                            }
                        }
                        Text(
                            text = "Inspired by darkzOGx/youtube-automation-agent. Export any project's Markdown production pack to feed your self-hosted video renderer and uploader.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("sign_out_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out")
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
