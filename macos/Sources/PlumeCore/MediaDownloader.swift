import Foundation

public final class MediaDownloader: @unchecked Sendable {
    private let session: URLSession

    public init(session: URLSession? = nil) {
        if let session {
            self.session = session
        } else {
            let config = URLSessionConfiguration.default
            config.timeoutIntervalForRequest = 30
            config.timeoutIntervalForResource = 300
            self.session = URLSession(configuration: config)
        }
    }

    public static var defaultDownloadDirectory: URL {
        let downloads = FileManager.default.urls(for: .downloadsDirectory, in: .userDomainMask).first
            ?? FileManager.default.homeDirectoryForCurrentUser.appendingPathComponent("Downloads")
        return downloads.appendingPathComponent("Plume", isDirectory: true)
    }

    public func download(
        tweet: ParsedTweet,
        item: MediaItem,
        selectedVariant: VideoVariant?,
        destinationDirectory: URL,
        onProgress: @escaping @Sendable (Double) -> Void
    ) async throws -> DownloadedRecord {
        let targetUrlString = selectedVariant?.url ?? item.downloadUrl
        guard let targetUrl = URL(string: targetUrlString) else {
            throw URLError(.badURL)
        }

        try FileManager.default.createDirectory(at: destinationDirectory, withIntermediateDirectories: true)

        let ext = inferExtension(url: targetUrlString, type: item.type)
        let safeHandle = tweet.authorHandle
            .replacingOccurrences(of: "@", with: "")
            .replacingOccurrences(of: #"[^A-Za-z0-9_-]"#, with: "", options: .regularExpression)
        let prefix = safeHandle.isEmpty ? "x" : safeHandle
        let qualitySuffix: String
        if item.type != .photo, let variant = selectedVariant {
            let cleanLabel = variant.label.replacingOccurrences(of: #"[^A-Za-z0-9]"#, with: "", options: .regularExpression)
            qualitySuffix = cleanLabel.isEmpty ? "" : "_\(cleanLabel)"
        } else {
            qualitySuffix = ""
        }

        let baseName = "Plume_\(prefix)_\(tweet.id)\(qualitySuffix)"
        let outputUrl = uniqueFileURL(in: destinationDirectory, baseName: baseName, ext: ext)
        let tempUrl = destinationDirectory.appendingPathComponent(".\(UUID().uuidString).part")

        var request = URLRequest(url: targetUrl)
        request.setValue(
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_0) AppleWebKit/537.36 Chrome/126.0 Safari/537.36",
            forHTTPHeaderField: "User-Agent"
        )

        let (bytes, response) = try await session.bytes(for: request)
        guard let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode) else {
            let code = (response as? HTTPURLResponse)?.statusCode ?? -1
            throw NSError(domain: "PlumeDownload", code: code, userInfo: [NSLocalizedDescriptionKey: "下载失败 (HTTP \(code))"])
        }

        let expectedLength = http.expectedContentLength
        FileManager.default.createFile(atPath: tempUrl.path, contents: nil)
        let handle = try FileHandle(forWritingTo: tempUrl)

        var totalWritten: Int64 = 0
        var lastPct = -1
        var buffer = Data()
        buffer.reserveCapacity(64 * 1024)

        do {
            for try await byte in bytes {
                buffer.append(byte)
                if buffer.count >= 64 * 1024 {
                    try handle.write(contentsOf: buffer)
                    totalWritten += Int64(buffer.count)
                    buffer.removeAll(keepingCapacity: true)
                    if expectedLength > 0 {
                        let pct = min(99, max(1, Int((Double(totalWritten) / Double(expectedLength)) * 100.0)))
                        if pct != lastPct {
                            lastPct = pct
                            onProgress(Double(pct) / 100.0)
                        }
                    }
                }
            }
            if !buffer.isEmpty {
                try handle.write(contentsOf: buffer)
                totalWritten += Int64(buffer.count)
            }
            try handle.close()
            try FileManager.default.moveItem(at: tempUrl, to: outputUrl)
            onProgress(1.0)
        } catch {
            try? handle.close()
            try? FileManager.default.removeItem(at: tempUrl)
            throw error
        }

        let snippet = tweet.text.replacingOccurrences(of: "\n", with: " ").prefix(40)
        let title: String
        switch item.type {
        case .video:
            let base = snippet.isEmpty ? "Twitter 视频" : String(snippet)
            title = selectedVariant != nil ? "\(base) (\(selectedVariant!.label))" : base
        case .gif:
            title = snippet.isEmpty ? "Twitter 动图 (GIF)" : String(snippet)
        case .photo:
            title = snippet.isEmpty ? "Twitter 原图" : String(snippet)
        }

        return DownloadedRecord(
            tweetId: tweet.id,
            authorHandle: tweet.authorHandle.isEmpty ? "@x" : tweet.authorHandle,
            title: title,
            type: item.type,
            filePath: outputUrl.path,
            fileSizeBytes: totalWritten
        )
    }

    private func uniqueFileURL(in dir: URL, baseName: String, ext: String) -> URL {
        var candidate = dir.appendingPathComponent("\(baseName).\(ext)")
        var counter = 2
        while FileManager.default.fileExists(atPath: candidate.path) {
            candidate = dir.appendingPathComponent("\(baseName)_\(counter).\(ext)")
            counter += 1
        }
        return candidate
    }

    private func inferExtension(url: String, type: MediaType) -> String {
        if type != .photo { return "mp4" }
        let lower = url.lowercased()
        let pathOnly = lower.components(separatedBy: "?").first ?? lower
        if lower.contains("format=png") || pathOnly.hasSuffix(".png") { return "png" }
        if lower.contains("format=webp") || pathOnly.hasSuffix(".webp") { return "webp" }
        return "jpg"
    }
}
