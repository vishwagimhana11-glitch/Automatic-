package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.core.VoiceoverPlayer
import com.example.core.authStateFlow
import com.example.core.configureAppCheck
import com.example.core.signOutUser
import com.example.data.DataUiState
import com.example.data.SourceType
import com.example.data.TubeAgentRepository
import com.example.ui.ThumbnailGenState
import com.example.ui.TubeAgentViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChannelSettingsScreen
import com.example.ui.screens.CreatePipelineScreen
import com.example.ui.screens.ProjectDetailScreen
import com.example.ui.screens.QueueScreen
import com.example.ui.screens.StudioDashboardScreen
import com.example.ui.theme.TubeAgentTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private const val ROUTE_STUDIO = "studio"
private const val ROUTE_CREATE = "create"
private const val ROUTE_QUEUE = "queue"
private const val ROUTE_CHANNEL = "channel"
private const val ROUTE_PROJECT_DETAIL = "project/{projectId}"

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val TOP_TABS = listOf(
    NavTab(ROUTE_STUDIO, "Studio", Icons.Rounded.Home, Icons.Outlined.Home, "nav_studio"),
    NavTab(ROUTE_CREATE, "Create", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_create"),
    NavTab(ROUTE_QUEUE, "Queue", Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary, "nav_queue"),
    NavTab(ROUTE_CHANNEL, "Channel", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_channel"),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI, ViewModels, or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            TubeAgentTheme {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                    TubeAgentRoot()
                }
            }
        }
    }
}

@Composable
private fun TubeAgentRoot() {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedStudioShell(
                currentUserId = user.uid,
                userEmail = user.email,
            )
        }
    }
}

@Composable
private fun AuthenticatedStudioShell(
    currentUserId: String,
    userEmail: String?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: TubeAgentViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                TubeAgentViewModel(
                    repository = TubeAgentRepository(db),
                    currentUserId = currentUserId,
                )
            }
        },
    )

    val voiceoverPlayer = remember(context) { VoiceoverPlayer(context) }
    DisposableEffect(voiceoverPlayer) {
        onDispose { voiceoverPlayer.shutdown() }
    }

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val generationState by viewModel.generationState.collectAsStateWithLifecycle()
    val gitHubState by viewModel.gitHubState.collectAsStateWithLifecycle()
    val rewriteBusyIndex by viewModel.sceneRewriteBusy.collectAsStateWithLifecycle()
    val thumbnailStates by viewModel.thumbnailStates.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val voiceState by voiceoverPlayer.state.collectAsStateWithLifecycle()

    val profile = (profileState as? DataUiState.Success)?.data
    LaunchedEffect(profile?.speechRate, profile?.speechPitch) {
        if (profile != null) {
            voiceoverPlayer.updateVoiceParams(
                rate = profile.speechRate.toFloat(),
                pitch = profile.speechPitch.toFloat(),
            )
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeToast()
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showTopLevelNav = currentRoute in TOP_TABS.map { it.route }

    var pendingCreateSource by remember { mutableStateOf(SourceType.TOPIC) }

    fun navigateToTab(route: String) {
        voiceoverPlayer.stop()
        navController.navigate(route) {
            popUpTo(ROUTE_STUDIO) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        TOP_TABS.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (showTopLevelNav && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        TOP_TABS.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(navController = navController, startDestination = ROUTE_STUDIO) {
                        composable(ROUTE_STUDIO) {
                            StudioDashboardScreen(
                                profileState = profileState,
                                projectsState = projectsState,
                                onQuickCreate = { source ->
                                    pendingCreateSource = source
                                    navigateToTab(ROUTE_CREATE)
                                },
                                onOpenProject = { id ->
                                    navController.navigate("project/$id")
                                },
                                onOpenQueue = { navigateToTab(ROUTE_QUEUE) },
                            )
                        }
                        composable(ROUTE_CREATE) {
                            CreatePipelineScreen(
                                initialSourceType = pendingCreateSource,
                                channelProfile = profile,
                                generationState = generationState,
                                gitHubState = gitHubState,
                                onFetchGitHub = viewModel::fetchGitHubRepo,
                                onClearGitHub = viewModel::clearGitHubState,
                                onGenerate = viewModel::runPipelineGeneration,
                                onResetGeneration = viewModel::resetGenerationState,
                                onProjectCreated = { projectId ->
                                    navController.navigate("project/$projectId")
                                },
                            )
                        }
                        composable(ROUTE_QUEUE) {
                            QueueScreen(
                                projectsState = projectsState,
                                onOpenProject = { id -> navController.navigate("project/$id") },
                                onCreateNew = {
                                    pendingCreateSource = SourceType.TOPIC
                                    navigateToTab(ROUTE_CREATE)
                                },
                            )
                        }
                        composable(ROUTE_CHANNEL) {
                            ChannelSettingsScreen(
                                userEmail = userEmail,
                                profile = profile,
                                voiceState = voiceState,
                                onSaveProfile = viewModel::saveProfile,
                                onUpdateVoiceParams = voiceoverPlayer::updateVoiceParams,
                                onTestVoice = voiceoverPlayer::speakPreview,
                                onStopVoice = voiceoverPlayer::stop,
                                onSignOut = {
                                    voiceoverPlayer.stop()
                                    signOutUser(credentialManager, scope)
                                },
                                onToast = viewModel::showToast,
                            )
                        }
                        composable(
                            route = ROUTE_PROJECT_DETAIL,
                            arguments = listOf(navArgument("projectId") { type = NavType.StringType }),
                        ) { entry ->
                            val projectId = entry.arguments?.getString("projectId").orEmpty()
                            val projects = (projectsState as? DataUiState.Success)?.data.orEmpty()
                            val project = projects.firstOrNull { it.id == projectId }

                            ProjectDetailScreen(
                                project = project,
                                voiceState = voiceState,
                                rewriteBusyIndex = rewriteBusyIndex,
                                thumbnailState = thumbnailStates[projectId] ?: ThumbnailGenState.Idle,
                                onBack = {
                                    voiceoverPlayer.stop()
                                    navController.popBackStack()
                                },
                                onUpdateStatus = { status ->
                                    if (project != null) viewModel.updateProjectStatus(project.id, status)
                                },
                                onSchedule = { epochMs ->
                                    if (project != null) viewModel.scheduleProject(project.id, epochMs)
                                },
                                onSelectTitle = { newTitle ->
                                    if (project != null) {
                                        viewModel.selectTitle(
                                            projectId = project.id,
                                            newTitle = newTitle,
                                            currentTitle = project.title,
                                            altTitles = project.altTitles,
                                        )
                                    }
                                },
                                onEditScene = { idx, scene ->
                                    if (project != null) viewModel.saveSceneEdit(project, idx, scene)
                                },
                                onAiRewriteScene = { idx, instruction ->
                                    if (project != null) viewModel.rewriteSceneWithAi(project, idx, instruction)
                                },
                                onGenerateThumbnail = {
                                    if (project != null) viewModel.generateThumbnail(project)
                                },
                                onPlayScene = voiceoverPlayer::speakScene,
                                onPlayAll = voiceoverPlayer::speakAll,
                                onStopVoice = voiceoverPlayer::stop,
                                onDelete = {
                                    if (project != null) {
                                        voiceoverPlayer.stop()
                                        viewModel.deleteProject(project.id) {
                                            navController.popBackStack()
                                        }
                                    }
                                },
                                onToast = viewModel::showToast,
                            )
                        }
                    }
                }
            }
        }
    }
}
