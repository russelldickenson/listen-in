package com.listenin.podcast.data.local

import android.content.Context
import android.content.SharedPreferences
import com.listenin.podcast.data.model.AppSettings
import com.listenin.podcast.data.model.PodcastSortOrder
import com.listenin.podcast.data.model.UpNextSortOrder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("listen_in_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _sortOrder = MutableStateFlow(loadSortOrder())
    val sortOrder: StateFlow<PodcastSortOrder> = _sortOrder.asStateFlow()

    private val _upNextSortOrder = MutableStateFlow(loadUpNextSortOrder())
    val upNextSortOrder: StateFlow<UpNextSortOrder> = _upNextSortOrder.asStateFlow()

    private fun loadSettings(): AppSettings {
        val forward = prefs.getInt(KEY_SKIP_FORWARD, 30)
        val back = prefs.getInt(KEY_SKIP_BACK, 15)
        val autoDownloadRaw = prefs.getStringSet(KEY_AUTO_DOWNLOAD_PODCASTS, emptySet()) ?: emptySet()
        val autoDownloadIds = autoDownloadRaw.mapNotNull { it.toLongOrNull() }.toSet()
        val maxQueued = prefs.getInt(KEY_MAX_QUEUED, 5)
        val wifiOnly = prefs.getBoolean(KEY_WIFI_ONLY, true)
        val storageLimit = prefs.getLong(KEY_STORAGE_LIMIT, 2L * 1024 * 1024 * 1024)

        return AppSettings(
            skipForwardSeconds = forward,
            skipBackSeconds = back,
            autoDownloadPodcastIds = autoDownloadIds,
            maxEpisodesPerPodcastInQueue = maxQueued,
            downloadOverWifiOnly = wifiOnly,
            storageLimitBytes = storageLimit
        )
    }

    private fun loadSortOrder(): PodcastSortOrder {
        val name = prefs.getString(KEY_SORT_ORDER, PodcastSortOrder.ALPHABETICAL.name)
        return try {
            PodcastSortOrder.valueOf(name ?: PodcastSortOrder.ALPHABETICAL.name)
        } catch (_: Exception) {
            PodcastSortOrder.ALPHABETICAL
        }
    }

    fun updateSkipForward(seconds: Int) {
        prefs.edit().putInt(KEY_SKIP_FORWARD, seconds).apply()
        _settings.value = _settings.value.copy(skipForwardSeconds = seconds)
    }

    fun updateSkipBack(seconds: Int) {
        prefs.edit().putInt(KEY_SKIP_BACK, seconds).apply()
        _settings.value = _settings.value.copy(skipBackSeconds = seconds)
    }

    fun toggleAutoDownload(podcastId: Long, enabled: Boolean) {
        val current = _settings.value.autoDownloadPodcastIds.toMutableSet()
        if (enabled) {
            current.add(podcastId)
        } else {
            current.remove(podcastId)
        }
        prefs.edit().putStringSet(KEY_AUTO_DOWNLOAD_PODCASTS, current.map { it.toString() }.toSet()).apply()
        _settings.value = _settings.value.copy(autoDownloadPodcastIds = current)
    }

    fun updateMaxQueuedEpisodes(max: Int) {
        prefs.edit().putInt(KEY_MAX_QUEUED, max).apply()
        _settings.value = _settings.value.copy(maxEpisodesPerPodcastInQueue = max)
    }

    fun updateWifiOnly(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WIFI_ONLY, enabled).apply()
        _settings.value = _settings.value.copy(downloadOverWifiOnly = enabled)
    }

    fun updateStorageLimit(limitBytes: Long) {
        prefs.edit().putLong(KEY_STORAGE_LIMIT, limitBytes).apply()
        _settings.value = _settings.value.copy(storageLimitBytes = limitBytes)
    }

    private fun loadUpNextSortOrder(): UpNextSortOrder {
        val name = prefs.getString(KEY_UP_NEXT_SORT_ORDER, UpNextSortOrder.MANUAL.name)
        return try {
            UpNextSortOrder.valueOf(name ?: UpNextSortOrder.MANUAL.name)
        } catch (_: Exception) {
            UpNextSortOrder.MANUAL
        }
    }

    fun updateSortOrder(order: PodcastSortOrder) {
        prefs.edit().putString(KEY_SORT_ORDER, order.name).apply()
        _sortOrder.value = order
    }

    fun updateUpNextSortOrder(order: UpNextSortOrder) {
        prefs.edit().putString(KEY_UP_NEXT_SORT_ORDER, order.name).apply()
        _upNextSortOrder.value = order
    }

    /** Episode the player should restore after the process is killed. */
    fun getLastPlayedEpisodeId(): Long? =
        prefs.getLong(KEY_LAST_PLAYED_EPISODE_ID, -1L).takeIf { it > 0 }

    fun setLastPlayedEpisodeId(episodeId: Long?) {
        prefs.edit().apply {
            if (episodeId == null) remove(KEY_LAST_PLAYED_EPISODE_ID)
            else putLong(KEY_LAST_PLAYED_EPISODE_ID, episodeId)
            apply()
        }
    }

    /** Whether new subscriptions should be auto‑downloaded. */
    fun isAutoDownloadNewSubscriptions(): Boolean = prefs.getBoolean(KEY_AUTO_DOWNLOAD_NEW_SUBSCRIPTIONS, false)

    fun setAutoDownloadNewSubscriptions(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_DOWNLOAD_NEW_SUBSCRIPTIONS, enabled).apply()
    }

    companion object {
        private const val KEY_SKIP_FORWARD = "key_skip_forward"
        private const val KEY_SKIP_BACK = "key_skip_back"
        private const val KEY_AUTO_DOWNLOAD_PODCASTS = "key_auto_download_podcasts"
        private const val KEY_MAX_QUEUED = "key_max_queued"
        private const val KEY_WIFI_ONLY = "key_wifi_only"
        private const val KEY_STORAGE_LIMIT = "key_storage_limit"
        private const val KEY_SORT_ORDER = "key_sort_order"
    private const val KEY_UP_NEXT_SORT_ORDER = "key_up_next_sort_order"
        private const val KEY_LAST_PLAYED_EPISODE_ID = "key_last_played_episode_id"
    private const val KEY_AUTO_DOWNLOAD_NEW_SUBSCRIPTIONS = "key_auto_download_new_subscriptions"
    }
}
