package com.listenin.podcast.playback

import android.content.Context
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.listenin.podcast.data.model.EpisodeEntity
import com.listenin.podcast.data.model.PodcastEntity
import com.listenin.podcast.data.repository.PodcastRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * UI-side facade for playback. It owns only a [MediaController]; the player
 * itself is owned by [PlaybackService]. This keeps state correct across
 * Activity recreation and lets playback continue in the background.
 */
class PlaybackManager(
    context: Context,
    private val repository: PodcastRepository
) {
    private val appContext = context.applicationContext
    private val controllerFuture = MediaController.Builder(
        appContext,
        SessionToken(appContext, PlaybackService.sessionComponent(appContext))
    ).buildAsync()

    private var controller: MediaController? = null
    private val pendingCommands = mutableListOf<Pair<String, Bundle>>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var progressJob: Job? = null

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = updateProgress()
        override fun onPlaybackStateChanged(playbackState: Int) = updateProgress()
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = refreshMetadata()
        override fun onPlayerError(error: PlaybackException) {
            _playbackState.value = _playbackState.value.copy(
                isLoading = false,
                isPlaying = false,
                errorMessage = error.localizedMessage
            )
        }
    }

    init {
        controllerFuture.addListener(
            {
                try {
                    val connected = controllerFuture.get()
                    controller = connected
                    connected.addListener(playerListener)
                    refreshMetadata()
                    pendingCommands.toList().forEach { (action, args) -> sendNow(action, args) }
                    pendingCommands.clear()
                    startProgressLoop()
                } catch (e: Exception) {
                    _playbackState.value = _playbackState.value.copy(
                        errorMessage = "Unable to connect to playback service: ${e.message}"
                    )
                }
            },
            ContextCompat.getMainExecutor(appContext)
        )
    }

    private fun refreshMetadata() {
        val episodeId = controller?.currentMediaItem?.mediaId?.toLongOrNull()
        scope.launch {
            val episode = episodeId?.let { repository.getEpisodeById(it) }
            val podcast = episode?.let { repository.getPodcastById(episode.podcastId) }
            _playbackState.value = _playbackState.value.copy(
                currentEpisode = episode,
                currentPodcast = podcast,
                errorMessage = if (episode != null) null else _playbackState.value.errorMessage
            )
            updateProgress()
        }
    }

    private fun updateProgress() {
        val currentController = controller ?: return
        val playing = currentController.isPlaying
        val loading = currentController.playbackState == Player.STATE_BUFFERING
        val position = currentController.currentPosition.coerceAtLeast(0L)
        val duration = currentController.duration.coerceAtLeast(0L)
        val state = _playbackState.value
        if (state.isPlaying != playing ||
            state.isLoading != loading ||
            state.currentPositionMillis != position ||
            state.durationMillis != duration
        ) {
            _playbackState.value = state.copy(
                isPlaying = playing,
                isLoading = loading,
                currentPositionMillis = position,
                durationMillis = duration
            )
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                updateProgress()
                delay(500)
            }
        }
    }

    private fun send(action: String, args: Bundle = Bundle.EMPTY) {
        if (controller == null) {
            // The controller connects asynchronously; replay once it is ready.
            pendingCommands.add(action to args)
            return
        }
        sendNow(action, args)
    }

    private fun sendNow(action: String, args: Bundle) {
        controller?.sendCustomCommand(SessionCommand(action, Bundle.EMPTY), args)
    }

    fun playEpisode(episode: EpisodeEntity, podcast: PodcastEntity) {
        _playbackState.value = PlaybackState(
            currentEpisode = episode,
            currentPodcast = podcast,
            isPlaying = true,
            isLoading = true,
            currentPositionMillis = episode.playbackPositionMillis,
            durationMillis = episode.durationMillis.coerceAtLeast(0L)
        )
        send(
            PlaybackService.COMMAND_PLAY_EPISODE,
            Bundle().apply { putLong(PlaybackService.EXTRA_EPISODE_ID, episode.id) }
        )
    }

    fun togglePlayPause() {
        val currentController = controller
        if (currentController == null) {
            val episode = _playbackState.value.currentEpisode
            val podcast = _playbackState.value.currentPodcast
            if (episode != null && podcast != null) playEpisode(episode, podcast)
            return
        }

        when {
            currentController.isPlaying -> currentController.pause()
            currentController.playbackState == Player.STATE_IDLE &&
                _playbackState.value.currentEpisode != null -> {
                val episode = _playbackState.value.currentEpisode!!
                val podcast = _playbackState.value.currentPodcast
                if (podcast != null) playEpisode(episode, podcast) else currentController.play()
            }
            else -> currentController.play()
        }
    }

    fun seekTo(positionMillis: Long) {
        controller?.seekTo(positionMillis)
        _playbackState.value = _playbackState.value.copy(
            currentPositionMillis = positionMillis
        )
    }

    fun skipForward() = send(PlaybackService.COMMAND_SKIP_FORWARD)

    fun skipBack() = send(PlaybackService.COMMAND_SKIP_BACK)

    fun release() {
        progressJob?.cancel()
        controller?.removeListener(playerListener)
        controller = null
        MediaController.releaseFuture(controllerFuture)
        scope.cancel()
    }
}
