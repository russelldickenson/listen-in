package com.listenin.podcast.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.listenin.podcast.data.local.EpisodeDao
import com.listenin.podcast.data.local.SettingsManager
import com.listenin.podcast.data.model.EpisodeEntity
import com.listenin.podcast.data.model.PodcastEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

class PlaybackManager(
    private val context: Context,
    private val episodeDao: EpisodeDao,
    private val settingsManager: SettingsManager
) {
    val player: ExoPlayer = ExoPlayer.Builder(context).build()
    private val scope = CoroutineScope(Dispatchers.Main + Job())

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private var progressJob: Job? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _playbackState.value = _playbackState.value.copy(isPlaying = isPlaying)
                if (isPlaying) {
                    startProgressTracker()
                } else {
                    stopProgressTracker()
                    saveCurrentPosition()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        _playbackState.value = _playbackState.value.copy(isLoading = true)
                    }
                    Player.STATE_READY -> {
                        val duration = player.duration.coerceAtLeast(0L)
                        _playbackState.value = _playbackState.value.copy(
                            isLoading = false,
                            durationMillis = duration
                        )
                    }
                    Player.STATE_ENDED -> {
                        _playbackState.value = _playbackState.value.copy(
                            isPlaying = false,
                            currentPositionMillis = player.duration.coerceAtLeast(0L)
                        )
                        stopProgressTracker()
                        onEpisodeFinished()
                    }
                    Player.STATE_IDLE -> {
                        _playbackState.value = _playbackState.value.copy(isLoading = false)
                    }
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                _playbackState.value = _playbackState.value.copy(
                    isLoading = false,
                    isPlaying = false,
                    errorMessage = error.localizedMessage
                )
            }
        })
    }

    fun playEpisode(episode: EpisodeEntity, podcast: PodcastEntity) {
        val current = _playbackState.value
        if (current.currentEpisode?.id == episode.id) {
            if (!player.isPlaying) {
                player.play()
            }
            return
        }

        // Save position of previous episode if any
        saveCurrentPosition()

        // Determine URI (local file or stream)
        val uri = if (episode.localFilePath != null && File(episode.localFilePath).exists()) {
            Uri.fromFile(File(episode.localFilePath))
        } else {
            Uri.parse(episode.audioUrl)
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(episode.title)
            .setArtist(podcast.title)
            .setArtworkUri(Uri.parse(podcast.artworkUrl))
            .build()

        val mediaItem = MediaItem.Builder()
            .setMediaId(episode.id.toString())
            .setUri(uri)
            .setMediaMetadata(metadata)
            .build()

        _playbackState.value = PlaybackState(
            currentEpisode = episode,
            currentPodcast = podcast,
            isPlaying = true,
            isLoading = true,
            currentPositionMillis = episode.playbackPositionMillis,
            durationMillis = if (episode.durationMillis > 0) episode.durationMillis else 0L
        )

        player.setMediaItem(mediaItem)
        player.prepare()
        if (episode.playbackPositionMillis > 0) {
            player.seekTo(episode.playbackPositionMillis)
        }
        player.play()
    }

    fun togglePlayPause() {
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_IDLE && _playbackState.value.currentEpisode != null) {
                val ep = _playbackState.value.currentEpisode!!
                val pod = _playbackState.value.currentPodcast!!
                playEpisode(ep, pod)
            } else {
                player.play()
            }
        }
    }

    fun seekTo(positionMillis: Long) {
        val target = positionMillis.coerceIn(0L, player.duration.coerceAtLeast(0L))
        player.seekTo(target)
        _playbackState.value = _playbackState.value.copy(currentPositionMillis = target)
    }

    fun skipForward() {
        val skipMs = settingsManager.settings.value.skipForwardSeconds * 1000L
        val newPos = (player.currentPosition + skipMs).coerceAtMost(player.duration.coerceAtLeast(0L))
        player.seekTo(newPos)
        _playbackState.value = _playbackState.value.copy(currentPositionMillis = newPos)
    }

    fun skipBack() {
        val skipMs = settingsManager.settings.value.skipBackSeconds * 1000L
        val newPos = (player.currentPosition - skipMs).coerceAtLeast(0L)
        player.seekTo(newPos)
        _playbackState.value = _playbackState.value.copy(currentPositionMillis = newPos)
    }

    private fun startProgressTracker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val pos = player.currentPosition.coerceAtLeast(0L)
                val dur = player.duration.coerceAtLeast(0L)
                _playbackState.value = _playbackState.value.copy(
                    currentPositionMillis = pos,
                    durationMillis = if (dur > 0) dur else _playbackState.value.durationMillis
                )
                delay(500)
            }
        }
    }

    private fun stopProgressTracker() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun saveCurrentPosition() {
        val ep = _playbackState.value.currentEpisode ?: return
        val pos = player.currentPosition
        scope.launch(Dispatchers.IO) {
            episodeDao.updateEpisode(ep.copy(playbackPositionMillis = pos))
        }
    }

    private fun onEpisodeFinished() {
        val finishedEpisode = _playbackState.value.currentEpisode ?: return
        scope.launch(Dispatchers.IO) {
            // Remove finished episode from Up Next queue
            episodeDao.updateEpisode(finishedEpisode.copy(queueOrder = null, playbackPositionMillis = 0L))

            // Play next episode in queue if available
            val nextQueue = episodeDao.getUpNextEpisodes()
            val nextEp = nextQueue.firstOrNull()
            if (nextEp != null) {
                val db = com.listenin.podcast.data.local.ListenInDatabase.getInstance(context)
                val podcast = db.podcastDao().getPodcastById(nextEp.podcastId)
                if (podcast != null) {
                    scope.launch(Dispatchers.Main) {
                        playEpisode(nextEp, podcast)
                    }
                }
            }
        }
    }

    fun release() {
        stopProgressTracker()
        saveCurrentPosition()
        player.release()
    }
}
