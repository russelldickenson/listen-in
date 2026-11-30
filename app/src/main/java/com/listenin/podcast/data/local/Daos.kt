package com.listenin.podcast.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.listenin.podcast.data.model.EpisodeEntity
import com.listenin.podcast.data.model.PodcastEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PodcastDao {
    @Query("SELECT * FROM podcasts ORDER BY sortOrder ASC, title ASC")
    fun getAllPodcastsFlow(): Flow<List<PodcastEntity>>

    @Query("SELECT * FROM podcasts ORDER BY sortOrder ASC, title ASC")
    suspend fun getAllPodcasts(): List<PodcastEntity>

    @Query("SELECT * FROM podcasts WHERE id = :id LIMIT 1")
    suspend fun getPodcastById(id: Long): PodcastEntity?

    @Query("SELECT * FROM podcasts WHERE feedUrl = :feedUrl LIMIT 1")
    suspend fun getPodcastByFeedUrl(feedUrl: String): PodcastEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPodcast(podcast: PodcastEntity): Long

    @Update
    suspend fun updatePodcast(podcast: PodcastEntity)

    @Update
    suspend fun updatePodcasts(podcasts: List<PodcastEntity>)

    @Delete
    suspend fun deletePodcast(podcast: PodcastEntity)

    @Query("DELETE FROM podcasts WHERE id = :id")
    suspend fun deletePodcastById(id: Long)
}

@Dao
interface EpisodeDao {
    @Query("SELECT * FROM episodes WHERE podcastId = :podcastId ORDER BY publishDate DESC")
    fun getEpisodesForPodcastFlow(podcastId: Long): Flow<List<EpisodeEntity>>

    @Query("SELECT * FROM episodes WHERE podcastId = :podcastId ORDER BY publishDate DESC")
    suspend fun getEpisodesForPodcast(podcastId: Long): List<EpisodeEntity>

    @Query("SELECT * FROM episodes WHERE queueOrder IS NOT NULL ORDER BY queueOrder ASC, publishDate ASC")
    fun getUpNextEpisodesFlow(): Flow<List<EpisodeEntity>>

    @Query("SELECT * FROM episodes WHERE queueOrder IS NOT NULL ORDER BY queueOrder ASC, publishDate ASC")
    suspend fun getUpNextEpisodes(): List<EpisodeEntity>

    @Query("SELECT * FROM episodes WHERE id = :id LIMIT 1")
    suspend fun getEpisodeById(id: Long): EpisodeEntity?

    @Query("SELECT * FROM episodes WHERE audioUrl = :audioUrl LIMIT 1")
    suspend fun getEpisodeByAudioUrl(audioUrl: String): EpisodeEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEpisodes(episodes: List<EpisodeEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEpisode(episode: EpisodeEntity): Long

    @Update
    suspend fun updateEpisode(episode: EpisodeEntity)

    @Update
    suspend fun updateEpisodes(episodes: List<EpisodeEntity>)

    @Delete
    suspend fun deleteEpisode(episode: EpisodeEntity)

    @Query("DELETE FROM episodes WHERE podcastId = :podcastId")
    suspend fun deleteEpisodesForPodcast(podcastId: Long)

    @Query("SELECT * FROM episodes WHERE downloadStatus = 'COMPLETED' ORDER BY publishDate ASC")
    suspend fun getDownloadedEpisodesOldestFirst(): List<EpisodeEntity>

    @Query("SELECT * FROM episodes WHERE podcastId = :podcastId AND downloadStatus = 'COMPLETED'")
    suspend fun getDownloadedEpisodesForPodcast(podcastId: Long): List<EpisodeEntity>

    @Query("SELECT * FROM episodes WHERE podcastId = :podcastId AND queueOrder IS NOT NULL ORDER BY queuedAt ASC, publishDate ASC")
    suspend fun getQueuedEpisodesForPodcastOldestFirst(podcastId: Long): List<EpisodeEntity>

    @Query("SELECT MAX(queueOrder) FROM episodes WHERE queueOrder IS NOT NULL")
    suspend fun getMaxQueueOrder(): Int?

    /** Atomic add: assign the next order, then trim the oldest entries for this podcast. */
    @Transaction
    @Query("")
    suspend fun addToUpNext(episodeId: Long, maxPerPodcast: Int) {
        val ep = getEpisodeById(episodeId) ?: return
        if (ep.queueOrder != null) return // already queued

        val nextOrder = (getMaxQueueOrder() ?: -1) + 1
        updateEpisode(ep.copy(queueOrder = nextOrder, queuedAt = System.currentTimeMillis()))

        // Never evict the episode that was just added, even with a skewed queuedAt.
        val others = getQueuedEpisodesForPodcastOldestFirst(ep.podcastId)
            .filter { it.id != episodeId }
        val overflow = others.size + 1 - maxPerPodcast.coerceAtLeast(1)
        if (overflow > 0) {
            others.take(overflow).forEach { old ->
                updateEpisode(old.copy(queueOrder = null, queuedAt = null))
            }
        }
    }

    @Transaction
    @Query("")
    suspend fun removeFromUpNext(episodeId: Long) {
        val ep = getEpisodeById(episodeId) ?: return
        if (ep.queueOrder == null) return
        updateEpisode(ep.copy(queueOrder = null, queuedAt = null))
    }

    /** Re-read each row so a stale UI snapshot cannot overwrite other fields. */
    @Transaction
    @Query("")
    suspend fun reorderQueue(episodeIds: List<Long>) {
        episodeIds.forEachIndexed { index, id ->
            val ep = getEpisodeById(id) ?: return@forEachIndexed
            updateEpisode(ep.copy(queueOrder = index))
        }
    }
}
