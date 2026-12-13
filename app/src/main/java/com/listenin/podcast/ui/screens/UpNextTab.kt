package com.listenin.podcast.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.listenin.podcast.data.model.EpisodeEntity
import com.listenin.podcast.data.model.PodcastEntity
import com.listenin.podcast.ui.components.UpNextRow
import com.listenin.podcast.ui.components.dragHandle
import com.listenin.podcast.ui.components.rememberReorderState

@Composable
fun UpNextTab(
    episodes: List<EpisodeEntity>,
    isManualSort: Boolean,
    podcastMap: Map<Long, PodcastEntity>,
    currentlyPlayingEpisodeId: Long?,
    onEpisodeClick: (EpisodeEntity, PodcastEntity?) -> Unit,
    onRemoveFromQueue: (EpisodeEntity) -> Unit,
    onReorderQueue: (List<EpisodeEntity>) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val reorderState = rememberReorderState { from, to ->
        val list = episodes.toMutableList()
        val item = list.removeAt(from)
        list.add(to, item)
        onReorderQueue(list)
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (episodes.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = null,
                    modifier = Modifier.size(72.dp),
                    tint = MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Up Next queue is empty",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Browse podcasts and add episodes to queue them for listening.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(episodes, key = { _, ep -> ep.id }) { index, episode ->
                    val isDragged = reorderState.draggedIndex == index
                    val dragOffsetY by animateFloatAsState(
                        targetValue = if (isDragged) reorderState.dragOffsetY else 0f,
                        animationSpec = spring(stiffness = Spring.StiffnessHigh),
                        label = "episodeDragOffset"
                    )
                    val podcast = podcastMap[episode.podcastId]
                    val isPlaying = episode.id == currentlyPlayingEpisodeId

                    val dragHandleModifier = if (isManualSort) {
                        Modifier.dragHandle(
                            itemId = episode.id,
                            index = index,
                            reorderState = reorderState,
                            totalItems = episodes.size
                        )
                    } else Modifier

                    UpNextRow(
                        episode = episode,
                        podcast = podcast,
                        isPlaying = isPlaying,
                        onClick = { onEpisodeClick(episode, podcast) },
                        onRemoveFromQueue = { onRemoveFromQueue(episode) },
                        dragHandleModifier = dragHandleModifier,
                        modifier = Modifier
                            .animateItem(
                                fadeInSpec = null,
                                fadeOutSpec = null
                            )
                            .padding(horizontal = 12.dp)
                            .onSizeChanged { if (isDragged) reorderState.onItemHeight(it.height) }
                            .graphicsLayer {
                                translationY = dragOffsetY
                                if (isDragged) shadowElevation = 16f
                            }
                    )
                }
            }
        }
    }
}
