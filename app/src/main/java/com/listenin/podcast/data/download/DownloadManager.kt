package com.listenin.podcast.data.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.listenin.podcast.data.local.EpisodeDao
import com.listenin.podcast.data.local.SettingsManager
import com.listenin.podcast.data.model.DownloadStatus
import com.listenin.podcast.data.model.EpisodeEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

class DownloadManager(
    private val context: Context,
    private val episodeDao: EpisodeDao,
    private val settingsManager: SettingsManager
) {
    private val client = OkHttpClient()
    private val activeDownloads = ConcurrentHashMap<Long, Boolean>()

    // Always write against the current row so a queue change during a download is preserved.
    private suspend fun updateDownload(episodeId: Long, update: (EpisodeEntity) -> EpisodeEntity) {
        val current = episodeDao.getEpisodeById(episodeId) ?: return
        episodeDao.updateEpisode(update(current))
    }

    private val downloadDir: File by lazy {
        val dir = context.getExternalFilesDir("episodes") ?: File(context.filesDir, "episodes")
        if (!dir.exists()) dir.mkdirs()
        dir
    }

    fun isWifiConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val activeNet = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNet) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
               caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    suspend fun downloadEpisode(episode: EpisodeEntity): Result<File> = withContext(Dispatchers.IO) {
        val settings = settingsManager.settings.value

        // Check Wi-Fi constraint
        if (settings.downloadOverWifiOnly && !isWifiConnected()) {
            return@withContext Result.failure(IllegalStateException("Download paused: Wi-Fi required"))
        }

        if (activeDownloads[episode.id] == true) {
            return@withContext Result.failure(IllegalStateException("Episode is already downloading"))
        }

        activeDownloads[episode.id] = true
        updateDownload(episode.id) { it.copy(downloadStatus = DownloadStatus.DOWNLOADING) }

        val extension = when {
            episode.audioUrl.contains(".m4a", ignoreCase = true) -> ".m4a"
            episode.audioUrl.contains(".aac", ignoreCase = true) -> ".aac"
            else -> ".mp3"
        }
        val targetFile = File(downloadDir, "episode_${episode.id}$extension")

        try {
            val request = Request.Builder().url(episode.audioUrl).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP error ${response.code}")
                }
                val body = response.body ?: throw IOException("Empty download body")
                val contentLength = body.contentLength()

                // Check and enforce storage limit
                enforceStorageLimit(contentLength)

                body.byteStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        input.copyTo(output)
                    }
                }
            }

            val savedSize = targetFile.length()
            updateDownload(episode.id) {
                it.copy(
                    downloadStatus = DownloadStatus.COMPLETED,
                    localFilePath = targetFile.absolutePath,
                    downloadSizeBytes = savedSize
                )
            }
            activeDownloads.remove(episode.id)
            Result.success(targetFile)
        } catch (e: Exception) {
            targetFile.delete()
            activeDownloads.remove(episode.id)
            updateDownload(episode.id) {
                it.copy(
                    downloadStatus = DownloadStatus.FAILED,
                    localFilePath = null,
                    downloadSizeBytes = 0L
                )
            }
            Result.failure(e)
        }
    }

    suspend fun deleteEpisodeDownload(episode: EpisodeEntity) = withContext(Dispatchers.IO) {
        val current = episodeDao.getEpisodeById(episode.id) ?: return@withContext
        current.localFilePath?.let { path ->
            val file = File(path)
            if (file.exists()) file.delete()
        }
        updateDownload(episode.id) {
            it.copy(
                downloadStatus = DownloadStatus.NONE,
                localFilePath = null,
                downloadSizeBytes = 0L
            )
        }
    }

    suspend fun deleteAllDownloadsForPodcast(podcastId: Long) = withContext(Dispatchers.IO) {
        val downloaded = episodeDao.getDownloadedEpisodesForPodcast(podcastId)
        for (ep in downloaded) {
            ep.localFilePath?.let { path ->
                val file = File(path)
                if (file.exists()) file.delete()
            }
            updateDownload(ep.id) {
                it.copy(
                    downloadStatus = DownloadStatus.NONE,
                    localFilePath = null,
                    downloadSizeBytes = 0L
                )
            }
        }
    }

    private suspend fun enforceStorageLimit(incomingBytes: Long) {
        val limit = settingsManager.settings.value.storageLimitBytes
        var currentTotal = calculateTotalDownloadSize()

        if (currentTotal + incomingBytes <= limit) return

        // Need to delete oldest episodes until within limit
        val oldestEpisodes = episodeDao.getDownloadedEpisodesOldestFirst()
        for (oldEp in oldestEpisodes) {
            if (currentTotal + incomingBytes <= limit) break
            oldEp.localFilePath?.let { path ->
                val file = File(path)
                if (file.exists()) {
                    val size = file.length()
                    if (file.delete()) {
                        currentTotal -= size
                    }
                }
            }
            updateDownload(oldEp.id) {
                it.copy(
                    downloadStatus = DownloadStatus.NONE,
                    localFilePath = null,
                    downloadSizeBytes = 0L
                )
            }
        }
    }

    fun calculateTotalDownloadSize(): Long {
        var total = 0L
        val files = downloadDir.listFiles() ?: return 0L
        for (file in files) {
            if (file.isFile) {
                total += file.length()
            }
        }
        return total
    }
}
