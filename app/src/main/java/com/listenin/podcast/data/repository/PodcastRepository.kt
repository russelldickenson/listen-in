package com.listenin.podcast.data.repository

import com.listenin.podcast.data.download.DownloadManager
import com.listenin.podcast.data.local.EpisodeDao
import com.listenin.podcast.data.local.PodcastDao
import com.listenin.podcast.data.local.SettingsManager
import com.listenin.podcast.data.model.EpisodeEntity
import com.listenin.podcast.data.model.PodcastEntity
import com.listenin.podcast.data.model.PodcastSortOrder
import com.listenin.podcast.data.network.ParsedPodcast
import com.listenin.podcast.data.network.PodcastFetcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

class PodcastRepository(
    private val podcastDao: PodcastDao,
    private val episodeDao: EpisodeDao,
    private val settingsManager: SettingsManager,
    private val downloadManager: DownloadManager,
    private val podcastFetcher: PodcastFetcher
) {
    val sortOrder: Flow<PodcastSortOrder> = settingsManager.sortOrder

    val podcasts: Flow<List<PodcastEntity>> = combine(
        podcastDao.getAllPodcastsFlow(),
        settingsManager.sortOrder
    ) { list, order ->
        when (order) {
            PodcastSortOrder.ALPHABETICAL -> list.sortedBy { it.title.lowercase() }
            PodcastSortOrder.RECENTLY_UPDATED -> list.sortedByDescending { it.latestEpisodeDate }
            PodcastSortOrder.DATE_ADDED -> list.sortedByDescending { it.addedAt }
            PodcastSortOrder.DRAG_AND_DROP -> list.sortedBy { it.sortOrder }
        }
    }

    val upNextEpisodes: Flow<List<EpisodeEntity>> = episodeDao.getUpNextEpisodesFlow()

    fun getEpisodesForPodcast(podcastId: Long): Flow<List<EpisodeEntity>> {
        return episodeDao.getEpisodesForPodcastFlow(podcastId)
    }

    suspend fun getPodcastById(podcastId: Long): PodcastEntity? = withContext(Dispatchers.IO) {
        podcastDao.getPodcastById(podcastId)
    }

    suspend fun getEpisodeById(episodeId: Long): EpisodeEntity? = withContext(Dispatchers.IO) {
        episodeDao.getEpisodeById(episodeId)
    }

    suspend fun previewPodcastFeed(feedUrl: String): Result<ParsedPodcast> = withContext(Dispatchers.IO) {
        val existing = podcastDao.getPodcastByFeedUrl(feedUrl.trim())
        if (existing != null) {
            return@withContext Result.failure(IllegalStateException("You are already subscribed to this podcast."))
        }
        podcastFetcher.fetchFeed(feedUrl)
    }

    suspend fun subscribePodcast(feedUrl: String, parsed: ParsedPodcast): Result<Long> = withContext(Dispatchers.IO) {
        try {
            val allPodcasts = podcastDao.getAllPodcasts()
            val nextSortOrder = if (allPodcasts.isEmpty()) 0 else (allPodcasts.maxOf { it.sortOrder } + 1)
            val latestDate = parsed.episodes.maxOfOrNull { it.publishDate } ?: System.currentTimeMillis()

            val podcastEntity = PodcastEntity(
                title = parsed.title,
                description = parsed.description,
                author = parsed.author,
                feedUrl = feedUrl.trim(),
                artworkUrl = parsed.artworkUrl,
                sortOrder = nextSortOrder,
                addedAt = System.currentTimeMillis(),
                latestEpisodeDate = latestDate
            )
            val podcastId = podcastDao.insertPodcast(podcastEntity)

            val episodeEntities = parsed.episodes.map { ep ->
                EpisodeEntity(
                    podcastId = podcastId,
                    title = ep.title,
                    description = ep.description,
                    audioUrl = ep.audioUrl,
                    publishDate = ep.publishDate,
                    durationMillis = ep.durationMillis,
                    downloadSizeBytes = ep.sizeBytes
                )
            }
            episodeDao.insertEpisodes(episodeEntities)

            // Auto-download if configured
            val settings = settingsManager.settings.value
            val shouldAutoDownload = settings.autoDownloadPodcastIds.contains(podcastId) ||
                    settingsManager.isAutoDownloadNewSubscriptions()
            if (shouldAutoDownload) {
                // Auto-download the latest episode
                val firstEpisode = episodeDao.getEpisodesForPodcast(podcastId).firstOrNull()
                if (firstEpisode != null) {
                    downloadManager.downloadEpisode(firstEpisode)
                }
            }

            Result.success(podcastId)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deletePodcast(podcast: PodcastEntity) = withContext(Dispatchers.IO) {
        // Delete all downloaded files for this podcast
        downloadManager.deleteAllDownloadsForPodcast(podcast.id)
        // Delete podcast from Room DB (cascades to episodes)
        podcastDao.deletePodcast(podcast)
    }

    suspend fun updatePodcastSortOrder(newOrder: PodcastSortOrder) {
        settingsManager.updateSortOrder(newOrder)
    }

    suspend fun reorderPodcasts(orderedList: List<PodcastEntity>) = withContext(Dispatchers.IO) {
        val updated = orderedList.mapIndexed { index, p ->
            p.copy(sortOrder = index)
        }
        podcastDao.updatePodcasts(updated)
        settingsManager.updateSortOrder(PodcastSortOrder.DRAG_AND_DROP)
    }

    suspend fun addEpisodeToUpNext(episodeId: Long) = withContext(Dispatchers.IO) {
        val ep = episodeDao.getEpisodeById(episodeId) ?: return@withContext
        if (ep.queueOrder != null) return@withContext // already in queue

        val maxOrder = episodeDao.getMaxQueueOrder() ?: 0
        val updated = ep.copy(
            queueOrder = maxOrder + 1,
            queuedAt = System.currentTimeMillis()
        )
        episodeDao.updateEpisode(updated)

        // Enforce max episodes per podcast limit in queue
        enforceMaxQueuedEpisodesForPodcast(ep.podcastId)
    }

    suspend fun removeEpisodeFromUpNext(episodeId: Long) = withContext(Dispatchers.IO) {
        val ep = episodeDao.getEpisodeById(episodeId) ?: return@withContext
        episodeDao.updateEpisode(ep.copy(queueOrder = null, queuedAt = null))
    }

    suspend fun reorderUpNext(orderedEpisodes: List<EpisodeEntity>) = withContext(Dispatchers.IO) {
        val updated = orderedEpisodes.mapIndexed { index, ep ->
            ep.copy(queueOrder = index)
        }
        episodeDao.updateEpisodes(updated)
    }

    private suspend fun enforceMaxQueuedEpisodesForPodcast(podcastId: Long) {
        val maxAllowed = settingsManager.settings.value.maxEpisodesPerPodcastInQueue
        val queuedForPodcast = episodeDao.getQueuedEpisodesForPodcastOldestFirst(podcastId)
        if (queuedForPodcast.size > maxAllowed) {
            val overflowCount = queuedForPodcast.size - maxAllowed
            val toUnqueue = queuedForPodcast.take(overflowCount)
            for (oldEp in toUnqueue) {
                episodeDao.updateEpisode(oldEp.copy(queueOrder = null, queuedAt = null))
            }
        }
    }

    suspend fun downloadEpisode(episode: EpisodeEntity): Result<java.io.File> {
        return downloadManager.downloadEpisode(episode)
    }

    suspend fun deleteEpisodeDownload(episode: EpisodeEntity) {
        downloadManager.deleteEpisodeDownload(episode)
    }
}
