import Foundation

public enum MediaType: String, Codable, Sendable, CaseIterable {
    case video = "VIDEO"
    case photo = "PHOTO"
    case gif = "GIF"
}

public struct VideoVariant: Identifiable, Hashable, Sendable {
    public var id: String { url }
    public let url: String
    public let bitrate: Int64
    public let width: Int
    public let height: Int
    public let contentType: String
    public let label: String

    public init(
        url: String,
        bitrate: Int64,
        width: Int = 0,
        height: Int = 0,
        contentType: String = "video/mp4",
        label: String = "MP4"
    ) {
        self.url = url
        self.bitrate = bitrate
        self.width = width
        self.height = height
        self.contentType = contentType
        self.label = label
    }

    public var dimensionsText: String {
        width > 0 && height > 0 ? "\(width)×\(height)" : ""
    }

    public var bitrateText: String {
        if bitrate >= 1_000_000 {
            return String(format: "%.1f Mbps", Double(bitrate) / 1_000_000.0)
        } else if bitrate > 0 {
            return "\(bitrate / 1000) Kbps"
        }
        return ""
    }
}

public struct MediaItem: Identifiable, Hashable, Sendable {
    public let id: String
    public let type: MediaType
    public let previewUrl: String
    public let downloadUrl: String
    public let width: Int
    public let height: Int
    public let durationSeconds: Double
    public let altText: String?
    public let variants: [VideoVariant]

    public init(
        id: String,
        type: MediaType,
        previewUrl: String,
        downloadUrl: String,
        width: Int = 0,
        height: Int = 0,
        durationSeconds: Double = 0,
        altText: String? = nil,
        variants: [VideoVariant] = []
    ) {
        self.id = id
        self.type = type
        self.previewUrl = previewUrl
        self.downloadUrl = downloadUrl
        self.width = width
        self.height = height
        self.durationSeconds = durationSeconds
        self.altText = altText
        self.variants = variants
    }

    public var durationFormatted: String {
        guard durationSeconds > 0 else { return "" }
        let total = Int(durationSeconds)
        return String(format: "%d:%02d", total / 60, total % 60)
    }

    public var dimensionsText: String {
        width > 0 && height > 0 ? "\(width)×\(height)" : ""
    }
}

public struct ParsedTweet: Identifiable, Sendable {
    public let id: String
    public let url: String
    public let authorName: String
    public let authorHandle: String
    public let authorAvatarUrl: String?
    public let text: String
    public let createdAt: String
    public let sourceProvider: String
    public let mediaItems: [MediaItem]
    public let isFromQuotedTweet: Bool

    public init(
        id: String,
        url: String,
        authorName: String,
        authorHandle: String,
        authorAvatarUrl: String?,
        text: String,
        createdAt: String,
        sourceProvider: String,
        mediaItems: [MediaItem],
        isFromQuotedTweet: Bool = false
    ) {
        self.id = id
        self.url = url
        self.authorName = authorName
        self.authorHandle = authorHandle
        self.authorAvatarUrl = authorAvatarUrl
        self.text = text
        self.createdAt = createdAt
        self.sourceProvider = sourceProvider
        self.mediaItems = mediaItems
        self.isFromQuotedTweet = isFromQuotedTweet
    }
}

public struct DownloadedRecord: Identifiable, Codable, Hashable, Sendable {
    public let id: String
    public let tweetId: String
    public let authorHandle: String
    public let title: String
    public let type: MediaType
    public let filePath: String
    public let fileSizeBytes: Int64
    public let timestampMillis: Int64

    public init(
        id: String = UUID().uuidString,
        tweetId: String,
        authorHandle: String,
        title: String,
        type: MediaType,
        filePath: String,
        fileSizeBytes: Int64,
        timestampMillis: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
    ) {
        self.id = id
        self.tweetId = tweetId
        self.authorHandle = authorHandle
        self.title = title
        self.type = type
        self.filePath = filePath
        self.fileSizeBytes = fileSizeBytes
        self.timestampMillis = timestampMillis
    }

    public var fileURL: URL {
        URL(fileURLWithPath: filePath)
    }

    public var fileExists: Bool {
        FileManager.default.fileExists(atPath: filePath)
    }
}
