package com.listenin.podcast.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.listenin.podcast.R
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.listenin.podcast.data.model.PodcastEntity
import com.listenin.podcast.data.model.EpisodeEntity
import com.listenin.podcast.data.model.PodcastSortOrder
import com.listenin.podcast.data.model.UpNextSortOrder
import com.listenin.podcast.data.network.ParsedPodcast
import com.listenin.podcast.data.repository.PodcastRepository
import com.listenin.podcast.playback.PlaybackManager
import com.listenin.podcast.ui.components.AddPodcastDialog
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    repository: PodcastRepository,
    playbackManager: PlaybackManager,
    selectedTabIndex: Int,
    onSelectTab: (Int) -> Unit = {},
    bottomBar: @Composable () -> Unit,
    onOpenPodcastDetails: (PodcastEntity) -> Unit,
    onOpenPlayerScreen: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val podcasts by repository.podcasts.collectAsState(initial = emptyList())
    val upNextEpisodes by repository.upNextEpisodes.collectAsState(initial = emptyList())
    val sortOrder by repository.sortOrder.collectAsState(initial = PodcastSortOrder.ALPHABETICAL)
    val upNextSortOrder by repository.upNextSortOrder.collectAsState(initial = UpNextSortOrder.MANUAL)
    val playbackState by playbackManager.playbackState.collectAsState()

    val pagerState = rememberPagerState(initialPage = selectedTabIndex) { 2 }

    // While a tab-driven scroll is running, pager page changes must not be
    // reported back as user swipes, or they revert the selected tab. This
    // matters when re-entering this screen (e.g. tapping Up Next from podcast
    // details): the pager restores the page it was left on, which may differ
    // from the explicitly selected tab. Initialise from that mismatch so the
    // selected tab wins over the restored page.
    var isSyncingPagerToTab by remember {
        mutableStateOf(pagerState.currentPage != selectedTabIndex)
    }
    val currentSelectedTabIndex by rememberUpdatedState(selectedTabIndex)

    LaunchedEffect(selectedTabIndex) {
        if (pagerState.currentPage != selectedTabIndex) {
            isSyncingPagerToTab = true
            try {
                pagerState.animateScrollToPage(selectedTabIndex)
            } finally {
                isSyncingPagerToTab = false
            }
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        if (!isSyncingPagerToTab && currentSelectedTabIndex != pagerState.currentPage) {
            onSelectTab(pagerState.currentPage)
        }
    }

    var showSortMenu by remember { mutableStateOf(false) }

    // Add Podcast Dialog State
    var showAddDialog by remember { mutableStateOf(false) }
    var addLoading by remember { mutableStateOf(false) }
    var addError by remember { mutableStateOf<String?>(null) }
    var previewPodcast by remember { mutableStateOf<ParsedPodcast?>(null) }

    val scope = rememberCoroutineScope()
    val podcastMap = remember(podcasts) { podcasts.associateBy { it.id } }
    val displayedUpNextEpisodes = remember(upNextEpisodes, upNextSortOrder, podcastMap) {
        when (upNextSortOrder) {
            UpNextSortOrder.MANUAL -> upNextEpisodes
            UpNextSortOrder.PODCAST -> upNextEpisodes.sortedWith(
                compareBy<EpisodeEntity>(
                    { podcastMap[it.podcastId]?.title?.lowercase() ?: "" },
                    { it.title.lowercase() }
                )
            )
            UpNextSortOrder.TITLE -> upNextEpisodes.sortedBy { it.title.lowercase() }
            UpNextSortOrder.DATE_QUEUED -> upNextEpisodes.sortedByDescending { it.queuedAt ?: 0L }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_launcher_foreground),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            if (selectedTabIndex == 1) {
                                stringResource(R.string.title_up_next)
                            } else {
                                stringResource(R.string.tab_podcasts)
                            }
                        )
                    }
                },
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
                                    text = { Text(stringResource(R.string.label_sort_alphabetical)) },
                                    onClick = {
                                        scope.launch { repository.updatePodcastSortOrder(PodcastSortOrder.ALPHABETICAL) }
                                        showSortMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.label_sort_recently_updated)) },
                                    onClick = {
                                        scope.launch { repository.updatePodcastSortOrder(PodcastSortOrder.RECENTLY_UPDATED) }
                                        showSortMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.label_sort_date_added)) },
                                    onClick = {
                                        scope.launch { repository.updatePodcastSortOrder(PodcastSortOrder.DATE_ADDED) }
                                        showSortMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.label_sort_drag_and_drop)) },
                                    onClick = {
                                        scope.launch { repository.updatePodcastSortOrder(PodcastSortOrder.DRAG_AND_DROP) }
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    } else {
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
                                    text = { Text(stringResource(R.string.label_sort_up_next_manual)) },
                                    onClick = {
                                        scope.launch { repository.updateUpNextSortOrder(UpNextSortOrder.MANUAL) }
                                        showSortMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.label_sort_up_next_podcast)) },
                                    onClick = {
                                        scope.launch { repository.updateUpNextSortOrder(UpNextSortOrder.PODCAST) }
                                        showSortMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.label_sort_up_next_title)) },
                                    onClick = {
                                        scope.launch { repository.updateUpNextSortOrder(UpNextSortOrder.TITLE) }
                                        showSortMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.label_sort_up_next_date)) },
                                    onClick = {
                                        scope.launch { repository.updateUpNextSortOrder(UpNextSortOrder.DATE_QUEUED) }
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
                    containerColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add Podcast"
                    )
                }
            }
        },
        bottomBar = bottomBar,
    ) { innerPadding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) { page ->
            when (page) {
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
                        contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)
                    )
                }
                1 -> {
                    UpNextTab(
                        episodes = displayedUpNextEpisodes,
                        isManualSort = upNextSortOrder == UpNextSortOrder.MANUAL,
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
                        contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)
                    )
                }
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
