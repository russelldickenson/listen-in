package com.listenin.podcast.playback

import com.listenin.podcast.data.model.EpisodeEntity
import com.listenin.podcast.data.model.PodcastEntity

data class PlaybackState(
    val currentEpisode: EpisodeEntity? = null,
    val currentPodcast: PodcastEntity? = null,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val currentPositionMillis: Long = 0L,
    val durationMillis: Long = 0L,
    val errorMessage: String? = null
) {
    val progressFraction: Float
        get() = if (durationMillis > 0) {
            (currentPositionMillis.toFloat() / durationMillis.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val remainingMillis: Long
        get() = (durationMillis - currentPositionMillis).coerceAtLeast(0L)
}
