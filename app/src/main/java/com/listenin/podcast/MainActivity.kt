package com.listenin.podcast

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.listenin.podcast.ui.components.AppBottomBar
import com.listenin.podcast.ui.screens.EpisodeListScreen
import com.listenin.podcast.ui.screens.MainScreen
import com.listenin.podcast.ui.screens.PlayerScreen
import com.listenin.podcast.ui.screens.SettingsScreen
import com.listenin.podcast.ui.theme.ListenInTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Playback works without it; the media notification is simply unavailable. */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Required on API 33+ for the media notification / foreground service.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val app = application as ListenInApp
        val repository = app.repository
        val playbackManager = app.playbackManager
        val settingsManager = app.settingsManager
        val downloadManager = app.downloadManager

        setContent {
            ListenInTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    val scope = rememberCoroutineScope()
                    val playbackState by playbackManager.playbackState.collectAsState()
                    val settings by settingsManager.settings.collectAsState()
                    val allPodcasts by repository.podcasts.collectAsState(initial = emptyList())
                    val upNextEpisodes by repository.upNextEpisodes.collectAsState(initial = emptyList())
                    var selectedTabIndex by remember { mutableIntStateOf(0) }

                    val onSelectTab: (Int) -> Unit = { tab ->
                        selectedTabIndex = tab
                        if (navController.currentDestination?.route != "main") {
                            navController.navigate("main") {
                                popUpTo("main") { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                    }

                    val sharedBottomBar: @Composable () -> Unit = {
                        AppBottomBar(
                            playbackState = playbackState,
                            upNextCount = upNextEpisodes.size,
                            selectedTab = selectedTabIndex,
                            onSelectTab = onSelectTab,
                            onOpenPlayer = { navController.navigate("player") { launchSingleTop = true } },
                            onTogglePlayPause = { playbackManager.togglePlayPause() },
                            onSkipForward = { playbackManager.skipForward() },
                            onSkipBack = { playbackManager.skipBack() }
                        )
                    }

                    // The full player replaces the mini playback card, so keep only the tabs.
                    val playerBottomBar: @Composable () -> Unit = {
                        AppBottomBar(
                            playbackState = playbackState,
                            upNextCount = upNextEpisodes.size,
                            selectedTab = selectedTabIndex,
                            onSelectTab = onSelectTab,
                            showMiniPlayer = false
                        )
                    }

                    NavHost(
                        navController = navController,
                        startDestination = "main"
                    ) {
                        composable("main") {
                            MainScreen(
                                repository = repository,
                                playbackManager = playbackManager,
                                selectedTabIndex = selectedTabIndex,
                                onSelectTab = onSelectTab,
                                bottomBar = sharedBottomBar,
                                onOpenPodcastDetails = { podcast ->
                                    navController.navigate("podcast/${podcast.id}")
                                },
                                onOpenPlayerScreen = {
                                    navController.navigate("player") { launchSingleTop = true }
                                },
                                onOpenSettings = {
                                    navController.navigate("settings")
                                }
                            )
                        }

                        composable(
                            route = "podcast/{podcastId}",
                            arguments = listOf(navArgument("podcastId") { type = NavType.LongType })
                        ) { backStackEntry ->
                            val podcastId = backStackEntry.arguments?.getLong("podcastId") ?: 0L
                            val podcast = allPodcasts.find { it.id == podcastId }
                            val episodesFlow = remember(podcastId) { repository.getEpisodesForPodcast(podcastId) }
                            val episodes by episodesFlow.collectAsState(initial = emptyList())

                            if (podcast != null) {
                                EpisodeListScreen(
                                    podcast = podcast,
                                    episodes = episodes,
                                    onBack = { navController.popBackStack() },
                                    onPlayEpisode = { episode ->
                                        playbackManager.playEpisode(episode, podcast)
                                        navController.navigate("player")
                                    },
                                    onToggleQueue = { episode ->
                                        scope.launch {
                                            if (episode.queueOrder != null) {
                                                repository.removeEpisodeFromUpNext(episode.id)
                                            } else {
                                                repository.addEpisodeToUpNext(episode.id)
                                            }
                                        }
                                    },
                                    onDownloadEpisode = { episode ->
                                        scope.launch {
                                            repository.downloadEpisode(episode)
                                        }
                                    },
                                    onDeleteDownload = { episode ->
                                        scope.launch {
                                            repository.deleteEpisodeDownload(episode)
                                        }
                                    },
                                    bottomBar = sharedBottomBar
                                )
                            }
                        }

                        composable("player") {
                            PlayerScreen(
                                state = playbackState,
                                skipForwardSec = settings.skipForwardSeconds,
                                skipBackSec = settings.skipBackSeconds,
                                onBack = { navController.popBackStack() },
                                onTogglePlayPause = { playbackManager.togglePlayPause() },
                                onSeekTo = { posMs -> playbackManager.seekTo(posMs) },
                                onSkipForward = { playbackManager.skipForward() },
                                onSkipBack = { playbackManager.skipBack() },
                                bottomBar = playerBottomBar
                            )
                        }

                        composable("settings") {
                            SettingsScreen(
                                settings = settings,
                                allPodcasts = allPodcasts,
                                currentStorageBytes = downloadManager.calculateTotalDownloadSize(),
                                onBack = { navController.popBackStack() },
                                onUpdateSkipForward = { sec -> settingsManager.updateSkipForward(sec) },
                                onUpdateSkipBack = { sec -> settingsManager.updateSkipBack(sec) },
                                onToggleAutoDownload = { podcastId, enabled ->
                                    settingsManager.toggleAutoDownload(podcastId, enabled)
                                },
                                onUpdateMaxQueued = { max -> settingsManager.updateMaxQueuedEpisodes(max) },
                                onUpdateWifiOnly = { wifiOnly -> settingsManager.updateWifiOnly(wifiOnly) },
                                onUpdateStorageLimit = { limit -> settingsManager.updateStorageLimit(limit) }
                            )
                        }
                    }
                }
            }
        }
    }
}
