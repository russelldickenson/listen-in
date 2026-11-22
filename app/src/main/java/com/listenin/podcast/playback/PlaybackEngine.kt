package com.listenin.podcast.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import com.listenin.podcast.data.local.EpisodeDao
import com.listenin.podcast.data.local.PodcastDao
import com.listenin.podcast.data.local.SettingsManager
import com.listenin.podcast.data.model.EpisodeEntity
import com.listenin.podcast.data.model.PodcastEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Sole owner of the ExoPlayer instance. Lives inside [PlaybackService] for the
 * lifetime of the process; the UI talks to it through a MediaController.
 */
class PlaybackEngine(
    context: Context,
    private val episodeDao: EpisodeDao,
    private val podcastDao: PodcastDao,
    private val settingsManager: SettingsManager
) {
    val player: ExoPlayer = ExoPlayer.Builder(context).build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var settingsJob: Job? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) saveCurrentPosition()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) onEpisodeFinished()
            }

            override fun onPlayerError(error: PlaybackException) {
                // Media3 keeps the session error state in sync with the player;
                // the UI reads it from the MediaController.
            }
        })

        // Notification skip buttons use the same configurable increments as the app.
        settingsJob = scope.launch {
            settingsManager.settings.collect { settings ->
                player.setSeekBackIncrementMs(settings.skipBackSeconds * 1000L)
                player.setSeekForwardIncrementMs(settings.skipForwardSeconds * 1000L)
            }
        }
    }

    fun playEpisodeById(episodeId: Long) {
        scope.launch {
            val episode = withContext(Dispatchers.IO) { episodeDao.getEpisodeById(episodeId) }
                ?: return@launch
            val podcast = withContext(Dispatchers.IO) { podcastDao.getPodcastById(episode.podcastId) }
                ?: return@launch
            playEpisode(episode, podcast)
        }
    }

    fun playEpisode(episode: EpisodeEntity, podcast: PodcastEntity) {
        if (currentEpisodeId() == episode.id) {
            if (!player.isPlaying) player.play()
            return
        }

        saveCurrentPosition()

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

        player.setMediaItem(mediaItem)
        player.prepare()
        if (episode.playbackPositionMillis > 0) {
            player.seekTo(episode.playbackPositionMillis)
        }
        player.play()
    }

    fun skipForward() = player.seekForward()

    fun skipBack() = player.seekBack()

    private fun currentEpisodeId(): Long? = player.currentMediaItem?.mediaId?.toLongOrNull()

    private fun saveCurrentPosition() {
        // A finished episode's position is reset to 0 by onEpisodeFinished();
        // saving here would write the full duration back over it.
        if (player.playbackState == Player.STATE_ENDED) return
        val id = currentEpisodeId() ?: return
        val position = player.currentPosition
        scope.launch(Dispatchers.IO) { persistPosition(id, position) }
    }

    private suspend fun persistPosition(episodeId: Long, position: Long) {
        episodeDao.getEpisodeById(episodeId)?.let { episode ->
            episodeDao.updateEpisode(episode.copy(playbackPositionMillis = position))
        }
    }

    private fun onEpisodeFinished() {
        val finishedId = currentEpisodeId() ?: return
        scope.launch(Dispatchers.IO) {
            val finished = episodeDao.getEpisodeById(finishedId) ?: return@launch
            episodeDao.updateEpisode(
                finished.copy(
                    queueOrder = null,
                    queuedAt = null,
                    playbackPositionMillis = 0L
                )
            )

            val next = episodeDao.getUpNextEpisodes().firstOrNull() ?: return@launch
            val podcast = podcastDao.getPodcastById(next.podcastId) ?: return@launch
            withContext(Dispatchers.Main) { playEpisode(next, podcast) }
        }
    }

    fun release() {
        settingsJob?.cancel()
        if (player.playbackState != Player.STATE_ENDED) {
            currentEpisodeId()?.let { id ->
                // Use a blocking write here so cancelling `scope` cannot drop it.
                runBlocking(Dispatchers.IO) { persistPosition(id, player.currentPosition) }
            }
        }
        player.release()
        scope.cancel()
    }
}
