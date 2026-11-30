package com.listenin.podcast.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.listenin.podcast.R
import com.listenin.podcast.playback.PlaybackState

/** Shared bottom panel: the mini player above the Podcasts / Up Next tabs. */
@Composable
fun AppBottomBar(
    playbackState: PlaybackState,
    upNextCount: Int,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onOpenPlayer: () -> Unit = {},
    onTogglePlayPause: () -> Unit = {},
    onSkipForward: () -> Unit = {},
    onSkipBack: () -> Unit = {},
    showMiniPlayer: Boolean = true,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (showMiniPlayer) {
            NowPlayingCard(
                state = playbackState,
                onOpenPlayer = onOpenPlayer,
                onOpenUpNext = { onSelectTab(1) },
                onTogglePlayPause = onTogglePlayPause,
                onSkipForward = onSkipForward,
                onSkipBack = onSkipBack
            )
        }

        NavigationBar {
            NavigationBarItem(
                selected = selectedTab == 0,
                onClick = { onSelectTab(0) },
                label = { Text(stringResource(R.string.tab_podcasts)) },
                icon = { Icon(Icons.Default.Podcasts, contentDescription = "Podcasts") }
            )
            NavigationBarItem(
                selected = selectedTab == 1,
                onClick = { onSelectTab(1) },
                label = { Text(stringResource(R.string.tab_up_next, upNextCount)) },
                icon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Up Next") }
            )
        }
    }
}
