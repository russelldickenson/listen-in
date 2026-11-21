package com.listenin.podcast.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.listenin.podcast.data.model.EpisodeEntity
import com.listenin.podcast.data.model.PodcastEntity
import com.listenin.podcast.data.model.PodcastSortOrder
import com.listenin.podcast.data.network.ParsedPodcast
import com.listenin.podcast.data.repository.PodcastRepository
import com.listenin.podcast.playback.PlaybackManager
import com.listenin.podcast.ui.components.AddPodcastDialog
import com.listenin.podcast.ui.components.NowPlayingCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    repository: PodcastRepository,
    playbackManager: PlaybackManager,
    onOpenPodcastDetails: (PodcastEntity) -> Unit,
    onOpenPlayerScreen: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val podcasts by repository.podcasts.collectAsState(initial = emptyList())
    val upNextEpisodes by repository.upNextEpisodes.collectAsState(initial = emptyList())
    val sortOrder by repository.sortOrder.collectAsState(initial = PodcastSortOrder.ALPHABETICAL)
    val playbackState by playbackManager.playbackState.collectAsState()

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var showSortMenu by remember { mutableStateOf(false) }

    // Add Podcast Dialog State
    var showAddDialog by remember { mutableStateOf(false) }
    var addLoading by remember { mutableStateOf(false) }
    var addError by remember { mutableStateOf<String?>(null) }
    var previewPodcast by remember { mutableStateOf<ParsedPodcast?>(null) }

    val scope = rememberCoroutineScope()
    val podcastMap = remember(podcasts) { podcasts.associateBy { it.id } }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Listen In") },
                actions = {
                    // Ellipsis Sort Menu (visible on Podcasts Tab)
                    if (selectedTabIndex == 0) {
                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "Sort Options"
                                )
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Sort Alphabetically (A-Z)") },
                                    onClick = {
                                        scope.launch { repository.updatePodcastSortOrder(PodcastSortOrder.ALPHABETICAL) }
                                        showSortMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Sort by Recently Updated") },
                                    onClick = {
                                        scope.launch { repository.updatePodcastSortOrder(PodcastSortOrder.RECENTLY_UPDATED) }
                                        showSortMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Sort by Date Added") },
                                    onClick = {
                                        scope.launch { repository.updatePodcastSortOrder(PodcastSortOrder.DATE_ADDED) }
                                        showSortMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Drag and Drop") },
                                    onClick = {
                                        scope.launch { repository.updatePodcastSortOrder(PodcastSortOrder.DRAG_AND_DROP) }
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }

                    // Settings Button in top right-hand corner of all tabs with cog-style icon
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        floatingActionButton = {
            // Floating action button on Podcasts tab to add a podcast
            if (selectedTabIndex == 0) {
                FloatingActionButton(
                    onClick = {
                        addError = null
                        previewPodcast = null
                        addLoading = false
                        showAddDialog = true
                    },
                    modifier = Modifier.padding(bottom = if (playbackState.currentEpisode != null) 72.dp else 0.dp),
                    containerColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add Podcast"
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // 2 Tabs: Podcasts and Up Next
            PrimaryTabRow(
                selectedTabIndex = selectedTabIndex,
                modifier = Modifier.fillMaxWidth()
            ) {
                Tab(
                    selected = selectedTabIndex == 0,
                    onClick = { selectedTabIndex = 0 },
                    text = { Text("Podcasts") },
                    icon = { Icon(Icons.Default.Podcasts, contentDescription = null) }
                )
                Tab(
                    selected = selectedTabIndex == 1,
                    onClick = { selectedTabIndex = 1 },
                    text = {
                        val count = upNextEpisodes.size
                        Text(if (count > 0) "Up Next ($count)" else "Up Next")
                    },
                    icon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null) }
                )
            }

            Box(modifier = Modifier.weight(1f)) {
                val bottomPadding = if (playbackState.currentEpisode != null) 80.dp else 16.dp

                when (selectedTabIndex) {
                    0 -> {
                        PodcastsTab(
                            podcasts = podcasts,
                            sortOrder = sortOrder,
                            onPodcastClick = onOpenPodcastDetails,
                            onDeletePodcast = { p ->
                                scope.launch { repository.deletePodcast(p) }
                            },
                            onReorderPodcasts = { list ->
                                scope.launch { repository.reorderPodcasts(list) }
                            },
                            contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding)
                        )
                    }
                    1 -> {
                        UpNextTab(
                            episodes = upNextEpisodes,
                            podcastMap = podcastMap,
                            currentlyPlayingEpisodeId = playbackState.currentEpisode?.id,
                            onEpisodeClick = { ep, pod ->
                                if (pod != null) {
                                    playbackManager.playEpisode(ep, pod)
                                    onOpenPlayerScreen()
                                }
                            },
                            onRemoveFromQueue = { ep ->
                                scope.launch { repository.removeEpisodeFromUpNext(ep.id) }
                            },
                            onReorderQueue = { list ->
                                scope.launch { repository.reorderUpNext(list) }
                            },
                            contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding)
                        )
                    }
                }

                // Bottom Now Playing Card
                NowPlayingCard(
                    state = playbackState,
                    onOpenPlayer = onOpenPlayerScreen,
                    onOpenUpNext = { selectedTabIndex = 1 },
                    onTogglePlayPause = { playbackManager.togglePlayPause() },
                    onSkipForward = { playbackManager.skipForward() },
                    onSkipBack = { playbackManager.skipBack() },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }

    // Add Podcast Dialog
    if (showAddDialog) {
        var enteredFeedUrl by remember { mutableStateOf("") }
        AddPodcastDialog(
            isLoading = addLoading,
            errorMessage = addError,
            previewPodcast = previewPodcast,
            onDismiss = {
                showAddDialog = false
                previewPodcast = null
                addError = null
            },
            onValidateUrl = { url ->
                enteredFeedUrl = url
                addLoading = true
                addError = null
                scope.launch {
                    val result = repository.previewPodcastFeed(url)
                    addLoading = false
                    result.onSuccess { parsed ->
                        previewPodcast = parsed
                    }.onFailure { err ->
                        addError = err.message ?: "Failed to validate feed"
                    }
                }
            },
            onConfirmAdd = { parsed ->
                addLoading = true
                scope.launch {
                    val result = repository.subscribePodcast(enteredFeedUrl, parsed)
                    addLoading = false
                    result.onSuccess {
                        showAddDialog = false
                        previewPodcast = null
                    }.onFailure { err ->
                        addError = err.message ?: "Failed to subscribe"
                    }
                }
            }
        )
    }
}
