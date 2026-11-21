package com.listenin.podcast.data.network

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale

data class ParsedPodcast(
    val title: String,
    val description: String,
    val author: String,
    val artworkUrl: String,
    val episodes: List<ParsedEpisode>
)

data class ParsedEpisode(
    val title: String,
    val description: String,
    val audioUrl: String,
    val publishDate: Long,
    val durationMillis: Long,
    val sizeBytes: Long
)

class RssFeedParser {
    private val dateFormats = listOf(
        SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US),
        SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss z", Locale.US),
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US),
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.US),
        SimpleDateFormat("EEE, dd MMM yyyy HH:mm Z", Locale.US),
        SimpleDateFormat("dd MMM yyyy HH:mm:ss Z", Locale.US)
    )

    fun parse(inputStream: InputStream): ParsedPodcast {
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(inputStream, null)
        }

        var channelTitle = ""
        var channelDesc = ""
        var channelAuthor = ""
        var channelArtwork = ""
        val episodes = mutableListOf<ParsedEpisode>()

        var inChannel = false
        var inItem = false
        var insideChannelImage = false

        var itemTitle = ""
        var itemDesc = ""
        var itemAudioUrl = ""
        var itemPubDate = 0L
        var itemDurationMillis = 0L
        var itemSizeBytes = 0L

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            val tagName = parser.name?.lowercase(Locale.ROOT) ?: ""

            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when {
                        tagName == "channel" -> inChannel = true
                        tagName == "item" -> {
                            inItem = true
                            itemTitle = ""
                            itemDesc = ""
                            itemAudioUrl = ""
                            itemPubDate = 0L
                            itemDurationMillis = 0L
                            itemSizeBytes = 0L
                        }
                        tagName == "image" && !inItem -> {
                            insideChannelImage = true
                        }
                        inItem -> {
                            when (tagName) {
                                "title" -> itemTitle = parser.nextTextSafe()
                                "description", "itunes:summary" -> {
                                    if (itemDesc.isBlank()) {
                                        itemDesc = stripHtml(parser.nextTextSafe())
                                    }
                                }
                                "pubdate" -> {
                                    val dateStr = parser.nextTextSafe()
                                    itemPubDate = parseDate(dateStr)
                                }
                                "itunes:duration" -> {
                                    val durationStr = parser.nextTextSafe()
                                    itemDurationMillis = parseDuration(durationStr)
                                }
                                "enclosure" -> {
                                    val url = parser.getAttributeValue(null, "url") ?: ""
                                    val length = parser.getAttributeValue(null, "length")?.toLongOrNull() ?: 0L
                                    val type = parser.getAttributeValue(null, "type") ?: ""
                                    if (url.isNotBlank() && (type.isBlank() || type.contains("audio") || url.endsWith(".mp3") || url.endsWith(".m4a") || url.endsWith(".aac"))) {
                                        itemAudioUrl = url
                                        itemSizeBytes = length
                                    }
                                }
                            }
                        }
                        inChannel && !inItem -> {
                            when (tagName) {
                                "title" -> {
                                    if (channelTitle.isBlank()) channelTitle = parser.nextTextSafe()
                                }
                                "description" -> {
                                    if (channelDesc.isBlank()) channelDesc = stripHtml(parser.nextTextSafe())
                                }
                                "itunes:author", "author" -> {
                                    if (channelAuthor.isBlank()) channelAuthor = parser.nextTextSafe()
                                }
                                "itunes:image" -> {
                                    val href = parser.getAttributeValue(null, "href")
                                    if (!href.isNullOrBlank() && channelArtwork.isBlank()) {
                                        channelArtwork = href
                                    }
                                }
                                "url" if insideChannelImage -> {
                                    if (channelArtwork.isBlank()) {
                                        channelArtwork = parser.nextTextSafe()
                                    }
                                }
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (tagName) {
                        "channel" -> inChannel = false
                        "image" -> insideChannelImage = false
                        "item" -> {
                            inItem = false
                            if (itemAudioUrl.isNotBlank()) {
                                episodes.add(
                                    ParsedEpisode(
                                        title = if (itemTitle.isNotBlank()) itemTitle else "Episode ${episodes.size + 1}",
                                        description = itemDesc,
                                        audioUrl = itemAudioUrl,
                                        publishDate = if (itemPubDate > 0) itemPubDate else System.currentTimeMillis(),
                                        durationMillis = itemDurationMillis,
                                        sizeBytes = itemSizeBytes
                                    )
                                )
                            }
                        }
                    }
                }
            }
            eventType = parser.next()
        }

        return ParsedPodcast(
            title = channelTitle.ifBlank { "Untitled Podcast" },
            description = channelDesc.ifBlank { "No description available." },
            author = channelAuthor.ifBlank { "Unknown Author" },
            artworkUrl = channelArtwork,
            episodes = episodes
        )
    }

    private fun XmlPullParser.nextTextSafe(): String {
        var result = ""
        if (next() == XmlPullParser.TEXT) {
            result = text ?: ""
            nextTag()
        }
        return result.trim()
    }

    private fun parseDate(dateStr: String): Long {
        if (dateStr.isBlank()) return System.currentTimeMillis()
        val cleaned = dateStr.trim().replace("\\s+".toRegex(), " ")
        for (format in dateFormats) {
            try {
                val parsed = format.parse(cleaned)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {}
        }
        return System.currentTimeMillis()
    }

    private fun parseDuration(durationStr: String): Long {
        if (durationStr.isBlank()) return 0L
        return try {
            val parts = durationStr.trim().split(":")
            when (parts.size) {
                1 -> (parts[0].toDoubleOrNull() ?: 0.0).toLong() * 1000L
                2 -> {
                    val m = parts[0].toLongOrNull() ?: 0L
                    val s = parts[1].toLongOrNull() ?: 0L
                    (m * 60 + s) * 1000L
                }
                3 -> {
                    val h = parts[0].toLongOrNull() ?: 0L
                    val m = parts[1].toLongOrNull() ?: 0L
                    val s = parts[2].toLongOrNull() ?: 0L
                    (h * 3600 + m * 60 + s) * 1000L
                }
                else -> 0L
            }
        } catch (_: Exception) {
            0L
        }
    }

    private fun stripHtml(html: String): String {
        return html.replace("<[^>]*>".toRegex(), "").trim()
    }
}
