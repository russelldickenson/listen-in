package com.listenin.podcast.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.listenin.podcast.R
import androidx.compose.ui.res.stringResource
import com.listenin.podcast.data.model.AppSettings
import com.listenin.podcast.data.model.PodcastEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    allPodcasts: List<PodcastEntity>,
    currentStorageBytes: Long,
    onBack: () -> Unit,
    onUpdateSkipForward: (Int) -> Unit,
    onUpdateSkipBack: (Int) -> Unit,
    onToggleAutoDownload: (Long, Boolean) -> Unit,
    onUpdateMaxQueued: (Int) -> Unit,
    onUpdateWifiOnly: (Boolean) -> Unit,
    onUpdateStorageLimit: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var showForwardDialog by remember { mutableStateOf(false) }
    var showBackDialog by remember { mutableStateOf(false) }
    var isAutoDownloadExpanded by remember { mutableStateOf(false) }
    var showMaxQueuedDialog by remember { mutableStateOf(false) }
    var showStorageLimitDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.title_settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            // Playback Section
            Text(
                text = "Playback",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Skip forward
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showForwardDialog = true }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(stringResource(R.string.label_skip_forward_duration), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "${settings.skipForwardSeconds} seconds",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    // Skip back
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showBackDialog = true }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(stringResource(R.string.label_skip_back_duration), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "${settings.skipBackSeconds} seconds",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Downloads Section
            Text(
                text = "Downloads & Storage",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Auto-download podcasts
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { isAutoDownloadExpanded = !isAutoDownloadExpanded }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.label_auto_download_podcasts), style = MaterialTheme.typography.bodyLarge)
                            val count = settings.autoDownloadPodcastIds.size
                            Text(
                                if (count == 0) "None selected (default)" else "$count podcast(s) selected",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (isAutoDownloadExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (isAutoDownloadExpanded) "Collapse" else "Expand"
                        )
                    }

                    AnimatedVisibility(visible = isAutoDownloadExpanded) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (allPodcasts.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.dialog_no_podcasts),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            } else {
                                allPodcasts.forEach { podcast ->
                                    val isChecked = settings.autoDownloadPodcastIds.contains(podcast.id)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onToggleAutoDownload(podcast.id, !isChecked)
                                            }
                                            .padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = { checked ->
                                                onToggleAutoDownload(podcast.id, checked)
                                            }
                                        )
                                        AsyncImage(
                                            model = podcast.artworkUrl,
                                            contentDescription = podcast.title,
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant),
                                            contentScale = ContentScale.Crop
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = podcast.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    // Maximum number of episodes per podcast to be queued
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showMaxQueuedDialog = true }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.label_max_up_next), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "${settings.maxEpisodesPerPodcastInQueue} episodes (oldest un-queued)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    // Download over Wi-Fi only
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.label_download_wifi_only), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (settings.downloadOverWifiOnly) "Enabled" else "Disabled (mobile data allowed)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.downloadOverWifiOnly,
                            onCheckedChange = onUpdateWifiOnly
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    // Storage limit
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showStorageLimitDialog = true }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.label_storage_limit), style = MaterialTheme.typography.bodyLarge)
                            val currentMb = currentStorageBytes / (1024 * 1024)
                            val limitStr = formatStorageBytes(settings.storageLimitBytes)
                            Text(
                                "$limitStr (currently using $currentMb MB)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    // Skip Forward Dialog
    if (showForwardDialog) {
        val options = listOf(10, 15, 30, 45, 60)
        SingleSelectDialog(
            title = "Skip Forward Duration",
            options = options.map { "$it seconds" },
            selectedIndex = options.indexOf(settings.skipForwardSeconds).coerceAtLeast(0),
            onSelect = { idx ->
                onUpdateSkipForward(options[idx])
                showForwardDialog = false
            },
            onDismiss = { showForwardDialog = false }
        )
    }

    // Skip Back Dialog
    if (showBackDialog) {
        val options = listOf(5, 10, 15, 30, 45)
        SingleSelectDialog(
            title = "Skip Back Duration",
            options = options.map { "$it seconds" },
            selectedIndex = options.indexOf(settings.skipBackSeconds).coerceAtLeast(0),
            onSelect = { idx ->
                onUpdateSkipBack(options[idx])
                showBackDialog = false
            },
            onDismiss = { showBackDialog = false }
        )
    }

    // Max Queued Dialog
    if (showMaxQueuedDialog) {
        val options = listOf(1, 2, 3, 5, 10, 20)
        SingleSelectDialog(
            title = "Max Queued Episodes per Podcast",
            options = options.map { "$it episodes" },
            selectedIndex = options.indexOf(settings.maxEpisodesPerPodcastInQueue).coerceAtLeast(0),
            onSelect = { idx ->
                onUpdateMaxQueued(options[idx])
                showMaxQueuedDialog = false
            },
            onDismiss = { showMaxQueuedDialog = false }
        )
    }

    // Storage Limit Dialog
    if (showStorageLimitDialog) {
        val limitMap = listOf(
            500L * 1024 * 1024 to "500 MB",
            1L * 1024 * 1024 * 1024 to "1 GB",
            2L * 1024 * 1024 * 1024 to "2 GB",
            5L * 1024 * 1024 * 1024 to "5 GB",
            10L * 1024 * 1024 * 1024 to "10 GB",
            100L * 1024 * 1024 * 1024 to "Unlimited (100 GB)"
        )
        val selectedIdx = limitMap.indexOfFirst { it.first == settings.storageLimitBytes }.coerceAtLeast(0)
        SingleSelectDialog(
            title = "Downloaded Audio Storage Limit",
            options = limitMap.map { it.second },
            selectedIndex = selectedIdx,
            onSelect = { idx ->
                onUpdateStorageLimit(limitMap[idx].first)
                showStorageLimitDialog = false
            },
            onDismiss = { showStorageLimitDialog = false }
        )
    }

}

@Composable
private fun SingleSelectDialog(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEachIndexed { index, option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = index == selectedIndex,
                                onClick = { onSelect(index) }
                            )
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = index == selectedIndex,
                            onClick = { onSelect(index) }
                        )
                        Text(
                            text = option,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun formatStorageBytes(bytes: Long): String {
    val gb = bytes.toDouble() / (1024 * 1024 * 1024)
    return if (gb >= 1.0) {
        if (gb >= 50.0) "Unlimited" else "%.0f GB".format(gb)
    } else {
        val mb = bytes.toDouble() / (1024 * 1024)
        "%.0f MB".format(mb)
    }
}
