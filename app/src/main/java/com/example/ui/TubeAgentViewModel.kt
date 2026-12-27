package com.example.ui

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AgentStage
import com.example.data.AiAgentPipelineService
import com.example.data.ChannelProfile
import com.example.data.DataUiState
import com.example.data.GitHubRepoFetcher
import com.example.data.GitHubRepoSummary
import com.example.data.ProjectStatus
import com.example.data.SceneItem
import com.example.data.SourceType
import com.example.data.TubeAgentRepository
import com.example.data.VideoFormat
import com.example.data.VideoProject
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface GenerationUiState {
    data object Idle : GenerationUiState
    data class Running(val stage: AgentStage, val streamedChars: Int) : GenerationUiState
    data class Success(val projectId: String) : GenerationUiState
    data class Error(val message: String) : GenerationUiState
}

sealed interface GitHubFetchState {
    data object Idle : GitHubFetchState
    data object Loading : GitHubFetchState
    data class Success(val summary: GitHubRepoSummary) : GitHubFetchState
    data class Error(val message: String) : GitHubFetchState
}

sealed interface ThumbnailGenState {
    data object Idle : ThumbnailGenState
    data object Loading : ThumbnailGenState
    data class Success(val bitmap: Bitmap) : ThumbnailGenState
    data class Error(val message: String) : ThumbnailGenState
}

class TubeAgentViewModel(
    private val repository: TubeAgentRepository,
    private val currentUserId: String,
    private val aiService: AiAgentPipelineService = AiAgentPipelineService(),
    private val gitHubFetcher: GitHubRepoFetcher = GitHubRepoFetcher(),
) : ViewModel() {

    val profileState: StateFlow<DataUiState<ChannelProfile?>> = repository.observeProfile(currentUserId)
        .map<ChannelProfile?, DataUiState<ChannelProfile?>> { DataUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Error observing profile", root)
            emit(DataUiState.Error(root.message ?: "Failed to load channel profile."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = DataUiState.Loading,
        )

    val projectsState: StateFlow<DataUiState<List<VideoProject>>> = repository.observeProjects(currentUserId)
        .map<List<VideoProject>, DataUiState<List<VideoProject>>> { DataUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Error observing projects", root)
            emit(DataUiState.Error(root.message ?: "Failed to load projects."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = DataUiState.Loading,
        )

    private val _generationState = MutableStateFlow<GenerationUiState>(GenerationUiState.Idle)
    val generationState: StateFlow<GenerationUiState> = _generationState.asStateFlow()

    private val _gitHubState = MutableStateFlow<GitHubFetchState>(GitHubFetchState.Idle)
    val gitHubState: StateFlow<GitHubFetchState> = _gitHubState.asStateFlow()

    private val _sceneRewriteBusy = MutableStateFlow<Int?>(null)
    val sceneRewriteBusy: StateFlow<Int?> = _sceneRewriteBusy.asStateFlow()

    private val _thumbnailStates = MutableStateFlow<Map<String, ThumbnailGenState>>(emptyMap())
    val thumbnailStates: StateFlow<Map<String, ThumbnailGenState>> = _thumbnailStates.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun showToast(message: String) {
        _toastMessage.value = message
    }

    fun resetGenerationState() {
        _generationState.value = GenerationUiState.Idle
    }

    fun clearGitHubState() {
        _gitHubState.value = GitHubFetchState.Idle
    }

    fun fetchGitHubRepo(url: String) {
        if (url.isBlank()) {
            _gitHubState.value = GitHubFetchState.Error("Paste a GitHub repository URL first.")
            return
        }
        viewModelScope.launch {
            _gitHubState.value = GitHubFetchState.Loading
            val result = gitHubFetcher.fetchRepo(url)
            result.fold(
                onSuccess = { summary -> _gitHubState.value = GitHubFetchState.Success(summary) },
                onFailure = { err ->
                    _gitHubState.value = GitHubFetchState.Error(
                        err.localizedMessage ?: "Unable to fetch repository info."
                    )
                },
            )
        }
    }

    fun runPipelineGeneration(
        sourceType: SourceType,
        sourceInput: String,
        format: VideoFormat,
        tone: String,
        sceneCount: Int,
        language: String,
    ) {
        val cleaned = sourceInput.trim()
        if (cleaned.length < 3) {
            _generationState.value = GenerationUiState.Error("Please enter a topic, article snippet, or GitHub URL.")
            return
        }
        val profile = (profileState.value as? DataUiState.Success)?.data
        val cachedRepo = (gitHubState.value as? GitHubFetchState.Success)?.summary

        viewModelScope.launch {
            _generationState.value = GenerationUiState.Running(AgentStage.STRATEGY, 0)
            val enrichedContext = when (sourceType) {
                SourceType.GITHUB -> {
                    if (cachedRepo != null && cleaned.contains(cachedRepo.fullName, ignoreCase = true)) {
                        cachedRepo.toPromptContext()
                    } else {
                        val fetched = gitHubFetcher.fetchRepo(cleaned).getOrNull()
                        if (fetched != null) {
                            _gitHubState.value = GitHubFetchState.Success(fetched)
                            fetched.toPromptContext()
                        } else {
                            cleaned
                        }
                    }
                }
                else -> cleaned
            }

            val aiResult = aiService.generateVideoPackage(
                userId = currentUserId,
                sourceType = sourceType,
                sourceInput = cleaned,
                enrichedContext = enrichedContext,
                format = format,
                tone = tone,
                sceneCount = sceneCount,
                channelProfile = profile,
                language = language,
                onStageUpdate = { stage, chars ->
                    _generationState.value = GenerationUiState.Running(stage, chars)
                },
            )

            aiResult.fold(
                onSuccess = { draft ->
                    val saveResult = repository.createProject(currentUserId, draft)
                    saveResult.fold(
                        onSuccess = { projectId ->
                            _generationState.value = GenerationUiState.Success(projectId)
                            _toastMessage.value = "Production pack ready for review!"
                        },
                        onFailure = { err ->
                            _generationState.value = GenerationUiState.Error(
                                "Generated script, but failed to save: ${err.localizedMessage ?: "Unknown error"}"
                            )
                        },
                    )
                },
                onFailure = { err ->
                    _generationState.value = GenerationUiState.Error(
                        err.localizedMessage ?: "AI generation failed. Please try again."
                    )
                },
            )
        }
    }

    fun updateProjectStatus(projectId: String, status: ProjectStatus) {
        viewModelScope.launch {
            repository.updateProjectFields(
                userId = currentUserId,
                projectId = projectId,
                fields = mapOf("status" to status.name),
            ).fold(
                onSuccess = { _toastMessage.value = "Moved to ${status.label}" },
                onFailure = { _toastMessage.value = it.localizedMessage ?: "Could not update status." },
            )
        }
    }

    fun scheduleProject(projectId: String, epochMs: Long) {
        viewModelScope.launch {
            repository.updateProjectFields(
                userId = currentUserId,
                projectId = projectId,
                fields = mapOf(
                    "status" to ProjectStatus.SCHEDULED.name,
                    "scheduledAtEpochMs" to epochMs.coerceAtLeast(0L),
                ),
            ).fold(
                onSuccess = { _toastMessage.value = "Publish date scheduled!" },
                onFailure = { _toastMessage.value = it.localizedMessage ?: "Could not schedule project." },
            )
        }
    }

    fun selectTitle(projectId: String, newTitle: String, currentTitle: String, altTitles: List<String>) {
        val updatedAlts = buildList {
            if (currentTitle.isNotBlank() && currentTitle != newTitle) add(currentTitle)
            altTitles.filter { it != newTitle && it != currentTitle }.forEach { add(it) }
        }.take(6)
        viewModelScope.launch {
            repository.updateProjectFields(
                userId = currentUserId,
                projectId = projectId,
                fields = mapOf(
                    "title" to newTitle.take(160),
                    "altTitles" to updatedAlts,
                ),
            ).fold(
                onSuccess = { _toastMessage.value = "Primary title updated" },
                onFailure = { _toastMessage.value = it.localizedMessage ?: "Failed to update title." },
            )
        }
    }

    fun saveSceneEdit(project: VideoProject, index: Int, updated: SceneItem) {
        val mutable = project.scenes.toMutableList()
        if (index !in mutable.indices) return
        mutable[index] = updated
        val totalDuration = mutable.sumOf { it.durationSec }.coerceIn(0L, 3600L)
        viewModelScope.launch {
            repository.updateProjectFields(
                userId = currentUserId,
                projectId = project.id,
                fields = mapOf(
                    "scenes" to mutable.take(20).map { it.toMap() },
                    "estimatedDurationSec" to totalDuration,
                ),
            ).fold(
                onSuccess = { _toastMessage.value = "Scene ${index + 1} updated" },
                onFailure = { _toastMessage.value = it.localizedMessage ?: "Could not save scene." },
            )
        }
    }

    fun rewriteSceneWithAi(project: VideoProject, index: Int, instruction: String) {
        val target = project.scenes.getOrNull(index) ?: return
        viewModelScope.launch {
            _sceneRewriteBusy.value = index
            val result = aiService.regenerateScene(project.title, project.tone, target, instruction)
            _sceneRewriteBusy.value = null
            result.fold(
                onSuccess = { rewritten -> saveSceneEdit(project, index, rewritten) },
                onFailure = { _toastMessage.value = it.localizedMessage ?: "AI rewrite failed." },
            )
        }
    }

    fun saveNotes(projectId: String, notes: String) {
        viewModelScope.launch {
            repository.updateProjectFields(
                userId = currentUserId,
                projectId = projectId,
                fields = mapOf("notes" to notes.trim().take(1000)),
            ).fold(
                onSuccess = { _toastMessage.value = "Review notes saved" },
                onFailure = { _toastMessage.value = it.localizedMessage ?: "Failed to save notes." },
            )
        }
    }

    fun deleteProject(projectId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteProject(currentUserId, projectId).fold(
                onSuccess = {
                    _toastMessage.value = "Project deleted"
                    onDeleted()
                },
                onFailure = { _toastMessage.value = it.localizedMessage ?: "Failed to delete project." },
            )
        }
    }

    fun generateThumbnail(project: VideoProject) {
        val key = project.id
        if (project.thumbnailPrompt.isBlank()) {
            _thumbnailStates.value = _thumbnailStates.value + (
                key to ThumbnailGenState.Error("No thumbnail prompt available for this project.")
                )
            return
        }
        viewModelScope.launch {
            _thumbnailStates.value = _thumbnailStates.value + (key to ThumbnailGenState.Loading)
            val result = aiService.generateThumbnailPreview(project.thumbnailPrompt, project.parsedFormat)
            result.fold(
                onSuccess = { bmp ->
                    _thumbnailStates.value = _thumbnailStates.value + (key to ThumbnailGenState.Success(bmp))
                },
                onFailure = { err ->
                    _thumbnailStates.value = _thumbnailStates.value + (
                        key to ThumbnailGenState.Error(
                            err.localizedMessage ?: "Thumbnail generation failed."
                        )
                        )
                },
            )
        }
    }

    fun saveProfile(
        channelName: String,
        niche: String,
        defaultTone: String,
        targetAudience: String,
        speechRate: Double,
        speechPitch: Double,
    ) {
        val exists = (profileState.value as? DataUiState.Success)?.data != null
        viewModelScope.launch {
            repository.saveProfile(
                userId = currentUserId,
                channelName = channelName,
                niche = niche,
                defaultTone = defaultTone,
                targetAudience = targetAudience,
                speechRate = speechRate,
                speechPitch = speechPitch,
                existsAlready = exists,
            ).fold(
                onSuccess = { _toastMessage.value = "Channel settings saved" },
                onFailure = { _toastMessage.value = it.localizedMessage ?: "Failed to save channel settings." },
            )
        }
    }

    companion object {
        private const val TAG = "TubeAgentVM"
        private const val STOP_TIMEOUT_MS = 5000L
    }
}
