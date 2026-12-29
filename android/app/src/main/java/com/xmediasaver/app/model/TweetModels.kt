package com.xmediasaver.app.model

import kotlinx.serialization.Serializable

@Serializable
enum class MediaType {
    VIDEO,
    PHOTO,
    GIF
}

data class VideoVariant(
    val url: String,
    val bitrate: Long,
    val width: Int = 0,
    val height: Int = 0,
    val contentType: String = "video/mp4",
    val label: String = "MP4"
) {
    val dimensionsText: String
        get() = if (width > 0 && height > 0) "${width}×${height}" else ""

    val bitrateText: String
        get() = when {
            bitrate >= 1_000_000L -> String.format("%.1f Mbps", bitrate / 1_000_000.0)
            bitrate > 0L -> "${bitrate / 1000} Kbps"
            else -> ""
        }
}

data class MediaItem(
    val id: String,
    val type: MediaType,
    val previewUrl: String,
    val downloadUrl: String,
    val width: Int = 0,
    val height: Int = 0,
    val durationSeconds: Double = 0.0,
    val altText: String? = null,
    val variants: List<VideoVariant> = emptyList()
) {
    val durationFormatted: String
        get() {
            if (durationSeconds <= 0.0) return ""
            val total = durationSeconds.toInt()
            val mins = total / 60
            val secs = total % 60
            return String.format("%d:%02d", mins, secs)
        }

    val dimensionsText: String
        get() = if (width > 0 && height > 0) "${width}×${height}" else ""
}

data class ParsedTweet(
    val id: String,
    val url: String,
    val authorName: String,
    val authorHandle: String,
    val authorAvatarUrl: String?,
    val text: String,
    val createdAt: String,
    val sourceProvider: String,
    val mediaItems: List<MediaItem>,
    val isFromQuotedTweet: Boolean = false
)

@Serializable
data class DownloadedRecord(
    val id: String,
    val tweetId: String,
    val authorHandle: String,
    val title: String,
    val type: MediaType,
    val contentUri: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val timestampMillis: Long,
    val relativeFolder: String
)
