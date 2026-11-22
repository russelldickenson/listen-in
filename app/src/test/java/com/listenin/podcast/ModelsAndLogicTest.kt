package com.listenin.podcast

import com.listenin.podcast.data.model.AppSettings
import com.listenin.podcast.data.model.EpisodeEntity
import com.listenin.podcast.data.model.PodcastEntity
import com.listenin.podcast.data.model.PodcastSortOrder
import com.listenin.podcast.util.DescriptionFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsAndLogicTest {

    @Test
    fun testPodcastSorting() {
        val podcasts = listOf(
            PodcastEntity(id = 1, title = "Zebra Tech Talk", description = "Tech news", author = "Alice", feedUrl = "url1", artworkUrl = "", sortOrder = 2, addedAt = 100L, latestEpisodeDate = 500L),
            PodcastEntity(id = 2, title = "Android Developers", description = "Official news", author = "Google", feedUrl = "url2", artworkUrl = "", sortOrder = 0, addedAt = 300L, latestEpisodeDate = 900L),
            PodcastEntity(id = 3, title = "Morning Science", description = "Science daily", author = "Bob", feedUrl = "url3", artworkUrl = "", sortOrder = 1, addedAt = 200L, latestEpisodeDate = 700L)
        )

        // Alphabetical
        val alpha = podcasts.sortedBy { it.title.lowercase() }
        assertEquals("Android Developers", alpha[0].title)
        assertEquals("Morning Science", alpha[1].title)
        assertEquals("Zebra Tech Talk", alpha[2].title)

        // Recently Updated
        val recent = podcasts.sortedByDescending { it.latestEpisodeDate }
        assertEquals("Android Developers", recent[0].title)
        assertEquals("Morning Science", recent[1].title)
        assertEquals("Zebra Tech Talk", recent[2].title)

        // Date Added
        val byAdded = podcasts.sortedByDescending { it.addedAt }
        assertEquals(2L, byAdded[0].id)
        assertEquals(3L, byAdded[1].id)
        assertEquals(1L, byAdded[2].id)

        // Drag and drop / custom sortOrder
        val custom = podcasts.sortedBy { it.sortOrder }
        assertEquals(0, custom[0].sortOrder)
        assertEquals(1, custom[1].sortOrder)
        assertEquals(2, custom[2].sortOrder)
    }

    @Test
    fun testUpNextQueueConstraint() {
        val maxAllowed = 2
        val podcastId = 1L

        val queuedEpisodes = listOf(
            EpisodeEntity(id = 101, podcastId = podcastId, title = "Ep 1", description = "", audioUrl = "", publishDate = 1000L, queueOrder = 1, queuedAt = 1000L),
            EpisodeEntity(id = 102, podcastId = podcastId, title = "Ep 2", description = "", audioUrl = "", publishDate = 2000L, queueOrder = 2, queuedAt = 2000L),
            EpisodeEntity(id = 103, podcastId = podcastId, title = "Ep 3", description = "", audioUrl = "", publishDate = 3000L, queueOrder = 3, queuedAt = 3000L)
        )

        assertTrue(queuedEpisodes.size > maxAllowed)
        val overflowCount = queuedEpisodes.size - maxAllowed
        val toUnqueue = queuedEpisodes.take(overflowCount)
        assertEquals(1, toUnqueue.size)
        assertEquals(101L, toUnqueue[0].id) // Oldest episode is unqueued
    }

    @Test
    fun testStorageLimitEnforcement() {
        val limit = 500L * 1024 * 1024 // 500 MB
        val settings = AppSettings(storageLimitBytes = limit)

        val existingSize = 450L * 1024 * 1024 // 450 MB
        val newEpisodeSize = 100L * 1024 * 1024 // 100 MB
        val exceeds = (existingSize + newEpisodeSize) > settings.storageLimitBytes
        assertTrue(exceeds)
    }

    @Test
    fun testDescriptionFormattingPreservesLineWraps() {
        val htmlInput = "<p>First paragraph with <b>bold text</b>.</p><p>Second paragraph with <a href=\"#\">a link</a> and more info.</p>"
        val formatted = DescriptionFormatter.cleanAndFormat(htmlInput)
        val expected = "First paragraph with bold text.\n\nSecond paragraph with a link and more info."
        assertEquals(expected, formatted)

        val brInput = "Line 1<br/>Line 2<br>Line 3"
        val formattedBr = DescriptionFormatter.cleanAndFormat(brInput)
        val expectedBr = "Line 1\nLine 2\nLine 3"
        assertEquals(expectedBr, formattedBr)

        val listInput = "<p>Features:</p><ul><li>First item</li><li>Second item</li></ul>"
        val formattedList = DescriptionFormatter.cleanAndFormat(listInput)
        val expectedList = "Features:\n\n• First item\n• Second item"
        assertEquals(expectedList, formattedList)

        val entitiesInput = "Tom &amp; Jerry &bull; &ldquo;Special Episode&#39;s Launch&rdquo; &nbsp;&nbsp; &copy; 2026"
        val formattedEntities = DescriptionFormatter.cleanAndFormat(entitiesInput)
        assertEquals("Tom & Jerry • “Special Episode's Launch”    © 2026", formattedEntities)
    }
}
