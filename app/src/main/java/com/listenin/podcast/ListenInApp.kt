package com.listenin.podcast

import android.app.Application
import com.listenin.podcast.data.download.DownloadManager
import com.listenin.podcast.data.local.ListenInDatabase
import com.listenin.podcast.data.local.SettingsManager
import com.listenin.podcast.data.network.PodcastFetcher
import com.listenin.podcast.data.repository.PodcastRepository
import com.listenin.podcast.playback.PlaybackManager

class ListenInApp : Application() {
    lateinit var database: ListenInDatabase
        private set

    lateinit var settingsManager: SettingsManager
        private set

    lateinit var downloadManager: DownloadManager
        private set

    lateinit var podcastFetcher: PodcastFetcher
        private set

    lateinit var repository: PodcastRepository
        private set

    lateinit var playbackManager: PlaybackManager
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        database = ListenInDatabase.getInstance(this)
        settingsManager = SettingsManager(this)
        downloadManager = DownloadManager(this, database.episodeDao(), settingsManager)
        podcastFetcher = PodcastFetcher()
        repository = PodcastRepository(
            database.podcastDao(),
            database.episodeDao(),
            settingsManager,
            downloadManager,
            podcastFetcher
        )
        // The UI owns a MediaController; connecting it starts PlaybackService,
        // which owns the player and promotes itself to a foreground service when
        // playback begins. Do not start the service directly from here.
        playbackManager = PlaybackManager(this, repository)
    }

    companion object {
        lateinit var instance: ListenInApp
            private set
    }
}
