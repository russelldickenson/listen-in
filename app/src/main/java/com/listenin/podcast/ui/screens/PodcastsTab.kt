package com.listenin.podcast.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material3.IconButton
import androidx.compose.ui.res.stringResource
import com.listenin.podcast.R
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
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.listenin.podcast.data.model.PodcastEntity
import com.listenin.podcast.data.model.PodcastSortOrder
import com.listenin.podcast.ui.components.DeletePodcastDialog
import com.listenin.podcast.ui.components.PodcastRow
import com.listenin.podcast.ui.components.dragHandle
import com.listenin.podcast.ui.components.rememberReorderState

@Composable
fun PodcastsTab(
    podcasts: List<PodcastEntity>,
    sortOrder: PodcastSortOrder,
    onPodcastClick: (PodcastEntity) -> Unit,
    onDeletePodcast: (PodcastEntity) -> Unit,
    onReorderPodcasts: (List<PodcastEntity>) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    var podcastToDelete by remember { mutableStateOf<PodcastEntity?>(null) }
    val isDragAndDrop = sortOrder == PodcastSortOrder.DRAG_AND_DROP

    val reorderState = rememberReorderState { from, to ->
        val list = podcasts.toMutableList()
        val item = list.removeAt(from)
        list.add(to, item)
        onReorderPodcasts(list)
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (podcasts.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Podcasts,
                    contentDescription = null,
                    modifier = Modifier.size(72.dp),
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "No podcasts subscribed",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Tap the '+' floating button below to add your first podcast RSS feed.",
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
                itemsIndexed(podcasts, key = { _, podcast -> podcast.id }) { index, podcast ->
                    val isDragged = reorderState.draggedIndex == index
                    val dragOffsetY by animateFloatAsState(
                        targetValue = if (isDragged) reorderState.dragOffsetY else 0f,
                        animationSpec = spring(stiffness = Spring.StiffnessHigh),
                        label = "podcastDragOffset"
                    )
                    val dragHandleModifier = if (isDragAndDrop) {
                        Modifier.dragHandle(
                            itemId = podcast.id,
                            index = index,
                            reorderState = reorderState,
                            totalItems = podcasts.size
                        )
                    } else Modifier

                    PodcastRow(
                        podcast = podcast,
                        isDragAndDropMode = isDragAndDrop,
                        onClick = { onPodcastClick(podcast) },
                        onLongClick = { podcastToDelete = podcast },
                        dragHandleModifier = dragHandleModifier,
                        onDeleteClick = { podcastToDelete = podcast },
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
                    // Non‑drag reorder buttons when not in drag‑and‑drop mode
                    if (!isDragAndDrop) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (index > 0) {
                                        val newList = podcasts.toMutableList()
                                        val moved = newList.removeAt(index)
                                        newList.add(index - 1, moved)
                                        onReorderPodcasts(newList)
                                    }
                                },
                                enabled = index > 0
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ArrowUpward,
                                    contentDescription = stringResource(R.string.label_move_up)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (index < podcasts.size - 1) {
                                        val newList = podcasts.toMutableList()
                                        val moved = newList.removeAt(index)
                                        newList.add(index + 1, moved)
                                        onReorderPodcasts(newList)
                                    }
                                },
                                enabled = index < podcasts.size - 1
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ArrowDownward,
                                    contentDescription = stringResource(R.string.label_move_down)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Deletion confirmation dialog
        podcastToDelete?.let { target ->
            DeletePodcastDialog(
                podcast = target,
                onDismiss = { podcastToDelete = null },
                onConfirmDelete = {
                    onDeletePodcast(target)
                    podcastToDelete = null
                }
            )
        }
    }
}
