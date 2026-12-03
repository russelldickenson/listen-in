package com.listenin.podcast.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class DownloadStatus {
    NONE,
    DOWNLOADING,
    COMPLETED,
    FAILED
}

enum class PodcastSortOrder {
    ALPHABETICAL,
    RECENTLY_UPDATED,
    DATE_ADDED,
    DRAG_AND_DROP
}

enum class UpNextSortOrder {
    MANUAL, PODCAST, TITLE, DATE_QUEUED
}

@Entity(
    tableName = "podcasts",
    indices = [Index(value = ["feedUrl"], unique = true)]
)
data class PodcastEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val description: String,
    val author: String,
    val feedUrl: String,
    val artworkUrl: String,
    val sortOrder: Int = 0,
    val addedAt: Long = System.currentTimeMillis(),
    val latestEpisodeDate: Long = 0L
)

@Entity(
    tableName = "episodes",
    foreignKeys = [
        ForeignKey(
            entity = PodcastEntity::class,
            parentColumns = ["id"],
            childColumns = ["podcastId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["podcastId"]),
        Index(value = ["audioUrl"])
    ]
)
data class EpisodeEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val podcastId: Long,
    val title: String,
    val description: String,
    val audioUrl: String,
    val publishDate: Long = 0L,
    val durationMillis: Long = 0L,
    val localFilePath: String? = null,
    val downloadStatus: DownloadStatus = DownloadStatus.NONE,
    val downloadSizeBytes: Long = 0L,
    val queueOrder: Int? = null, // null if not in Up Next queue
    val queuedAt: Long? = null,
    val playbackPositionMillis: Long = 0L
)

data class AppSettings(
    val skipForwardSeconds: Int = 30,
    val skipBackSeconds: Int = 15,
    val autoDownloadPodcastIds: Set<Long> = emptySet(),
    val maxEpisodesPerPodcastInQueue: Int = 5,
    val downloadOverWifiOnly: Boolean = true,
    val storageLimitBytes: Long = 2L * 1024 * 1024 * 1024 // 2 GB default
)
