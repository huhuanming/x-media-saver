import Foundation

public enum TweetResolverError: LocalizedError {
    case invalidLink
    case redirectFailed(String)
    case noMedia
    case allSourcesFailed([String])

    public var errorDescription: String? {
        switch self {
        case .invalidLink:
            return "无法识别推文链接，请粘贴 x.com / twitter.com 链接或 t.co 短链"
        case .redirectFailed(let msg):
            return msg
        case .noMedia:
            return "该推文不包含可下载的视频、图片或动图"
        case .allSourcesFailed(let errors):
            return "解析失败（推文可能已删除、设为私密或网络受限）\n" + errors.joined(separator: "\n")
        }
    }
}

public final class TweetMediaResolver: @unchecked Sendable {
    private static let userAgent = "Plume/1.1 (+https://github.com/huhuanming/x-media-saver)"
    private static let dimensionsRegex = try! NSRegularExpression(pattern: #"/(\d{2,4})x(\d{2,4})/"#)

    private let session: URLSession

    public init(session: URLSession? = nil) {
        if let session {
            self.session = session
        } else {
            let config = URLSessionConfiguration.default
            config.timeoutIntervalForRequest = 15
            config.timeoutIntervalForResource = 25
            self.session = URLSession(configuration: config)
        }
    }

    public func resolve(_ rawInput: String) async throws -> ParsedTweet {
        guard let target = TweetUrlParser.parse(rawInput) else {
            throw TweetResolverError.invalidLink
        }

        let tweetId: String
        let username: String?
        switch target {
        case .tweetRef(let id, let user):
            tweetId = id
            username = user
        case .shortLink(let url):
            let resolved = try await resolveShortLink(url)
            tweetId = resolved.tweetId
            username = resolved.username
        }

        var errors: [String] = []

        do {
            return try await fetchFxTwitter(tweetId: tweetId, username: username)
        } catch {
            errors.append("FxTwitter: \(error.localizedDescription)")
        }

        do {
            return try await fetchVxTwitter(tweetId: tweetId, username: username)
        } catch {
            errors.append("VxTwitter: \(error.localizedDescription)")
        }

        do {
            return try await fetchSyndication(tweetId: tweetId)
        } catch {
            errors.append("Syndication: \(error.localizedDescription)")
        }

        throw TweetResolverError.allSourcesFailed(errors)
    }

    private func resolveShortLink(_ shortUrl: String) async throws -> (tweetId: String, username: String?) {
        let delegate = NoRedirectDelegate()
        let noRedirectSession = URLSession(configuration: .ephemeral, delegate: delegate, delegateQueue: nil)
        defer { noRedirectSession.invalidateAndCancel() }

        var currentUrl = shortUrl
        for _ in 0..<5 {
            guard let url = URL(string: currentUrl) else {
                throw TweetResolverError.redirectFailed("短链格式无效")
            }
            var request = URLRequest(url: url)
            request.setValue(Self.userAgent, forHTTPHeaderField: "User-Agent")
            let (_, response) = try await noRedirectSession.data(for: request)
            if let http = response as? HTTPURLResponse,
               let location = http.value(forHTTPHeaderField: "Location"),
               !location.isEmpty {
                if case .tweetRef(let id, let user) = TweetUrlParser.parse(location) {
                    return (id, user)
                }
                currentUrl = location
            } else if let finalUrl = response.url?.absoluteString,
                      case .tweetRef(let id, let user) = TweetUrlParser.parse(finalUrl) {
                return (id, user)
            } else {
                throw TweetResolverError.redirectFailed("短链未指向有效的 X / Twitter 推文")
            }
        }
        throw TweetResolverError.redirectFailed("短链重定向次数过多")
    }

    private func fetchFxTwitter(tweetId: String, username: String?) async throws -> ParsedTweet {
        let userSegment = username ?? "i"
        let data = try await httpGet("https://api.fxtwitter.com/\(userSegment)/status/\(tweetId)")
        return try Self.parseFxTwitterJson(data, fallbackTweetId: tweetId)
    }

    private func fetchVxTwitter(tweetId: String, username: String?) async throws -> ParsedTweet {
        let userSegment = username ?? "i"
        let data = try await httpGet("https://api.vxtwitter.com/\(userSegment)/status/\(tweetId)")
        return try Self.parseVxTwitterJson(data, fallbackTweetId: tweetId)
    }

    private func fetchSyndication(tweetId: String) async throws -> ParsedTweet {
        let token = Self.computeSyndicationToken(tweetId)
        let data = try await httpGet("https://cdn.syndication.twimg.com/tweet-result?id=\(tweetId)&lang=en&token=\(token)")
        return try Self.parseSyndicationJson(data, fallbackTweetId: tweetId)
    }

    private func httpGet(_ urlString: String) async throws -> Data {
        guard let url = URL(string: urlString) else {
            throw URLError(.badURL)
        }
        var request = URLRequest(url: url)
        request.setValue(Self.userAgent, forHTTPHeaderField: "User-Agent")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        let (data, response) = try await session.data(for: request)
        guard let http = response as? HTTPURLResponse else {
            throw URLError(.badServerResponse)
        }
        guard (200..<300).contains(http.statusCode) else {
            throw NSError(domain: "PlumeHTTP", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: "HTTP \(http.statusCode)"])
        }
        return data
    }

    // MARK: - Pure JSON Parsers (Unit-Tested)

    public static func parseFxTwitterJson(_ data: Data, fallbackTweetId: String) throws -> ParsedTweet {
        guard let root = try JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw NSError(domain: "PlumeParse", code: 1, userInfo: [NSLocalizedDescriptionKey: "无效 JSON"])
        }
        let code = (root["code"] as? NSNumber)?.intValue ?? 200
        if code != 200 {
            let msg = (root["message"] as? String) ?? "HTTP \(code)"
            throw NSError(domain: "PlumeParse", code: code, userInfo: [NSLocalizedDescriptionKey: msg])
        }
        guard let tweet = root["tweet"] as? [String: Any] else {
            throw NSError(domain: "PlumeParse", code: 2, userInfo: [NSLocalizedDescriptionKey: "未找到推文数据"])
        }

        let tweetId = (tweet["id"] as? String) ?? fallbackTweetId
        let author = tweet["author"] as? [String: Any]
        let authorName = (author?["name"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
        let handle = (author?["screen_name"] as? String) ?? ""
        let avatar = author?["avatar_url"] as? String
        let text = (tweet["text"] as? String) ?? ""
        let createdAt = (tweet["created_at"] as? String) ?? ""
        let url = (tweet["url"] as? String) ?? "https://x.com/i/status/\(tweetId)"

        var isQuoted = false
        var items = extractFxMediaObject(tweet["media"] as? [String: Any], tweetId: tweetId)
        if items.isEmpty, let quote = tweet["quote"] as? [String: Any] {
            let quotedItems = extractFxMediaObject(quote["media"] as? [String: Any], tweetId: tweetId)
            if !quotedItems.isEmpty {
                items = quotedItems
                isQuoted = true
            }
        }

        guard !items.isEmpty else {
            throw TweetResolverError.noMedia
        }

        return ParsedTweet(
            id: tweetId,
            url: url,
            authorName: (authorName?.isEmpty == false ? authorName! : "X User"),
            authorHandle: handle.isEmpty ? "" : "@\(handle)",
            authorAvatarUrl: avatar,
            text: text,
            createdAt: createdAt,
            sourceProvider: "FxTwitter",
            mediaItems: items,
            isFromQuotedTweet: isQuoted
        )
    }

    private static func extractFxMediaObject(_ mediaObj: [String: Any]?, tweetId: String) -> [MediaItem] {
        guard let mediaObj else { return [] }
        var results: [MediaItem] = []

        if let allArray = mediaObj["all"] as? [[String: Any]], !allArray.isEmpty {
            for (index, obj) in allArray.enumerated() {
                let typeStr = (obj["type"] as? String ?? "").lowercased()
                switch typeStr {
                case "photo", "image":
                    if let item = parseFxPhoto(obj, id: "\(tweetId)_p_\(index)") { results.append(item) }
                case "video", "gif":
                    if let item = parseFxVideoOrGif(obj, id: "\(tweetId)_v_\(index)", explicitGif: typeStr == "gif") { results.append(item) }
                default:
                    break
                }
            }
            if !results.isEmpty { return results }
        }

        if let videos = mediaObj["videos"] as? [[String: Any]] {
            for (index, obj) in videos.enumerated() {
                let typeStr = (obj["type"] as? String ?? "").lowercased()
                if let item = parseFxVideoOrGif(obj, id: "\(tweetId)_v_\(index)", explicitGif: typeStr == "gif") {
                    results.append(item)
                }
            }
        }

        if let photos = mediaObj["photos"] as? [[String: Any]] {
            for (index, obj) in photos.enumerated() {
                if let item = parseFxPhoto(obj, id: "\(tweetId)_p_\(index)") {
                    results.append(item)
                }
            }
        }

        return results
    }

    private static func parseFxPhoto(_ obj: [String: Any], id: String) -> MediaItem? {
        guard let rawUrl = obj["url"] as? String, !rawUrl.isEmpty else { return nil }
        return MediaItem(
            id: id,
            type: .photo,
            previewUrl: rawUrl,
            downloadUrl: upgradePhotoUrlToOrig(rawUrl),
            width: (obj["width"] as? NSNumber)?.intValue ?? 0,
            height: (obj["height"] as? NSNumber)?.intValue ?? 0,
            altText: (obj["altText"] as? String) ?? (obj["alt_text"] as? String)
        )
    }

    private static func parseFxVideoOrGif(_ obj: [String: Any], id: String, explicitGif: Bool) -> MediaItem? {
        let primaryUrl = (obj["url"] as? String) ?? ""
        let thumb = (obj["thumbnail_url"] as? String) ?? ""
        let width = (obj["width"] as? NSNumber)?.intValue ?? 0
        let height = (obj["height"] as? NSNumber)?.intValue ?? 0
        let duration = (obj["duration"] as? NSNumber)?.doubleValue ?? 0

        var variants: [VideoVariant] = []
        if let rawVariants = obj["variants"] as? [[String: Any]] {
            for vObj in rawVariants {
                let contentType = (vObj["content_type"] as? String) ?? ""
                let vUrl = (vObj["url"] as? String) ?? ""
                if contentType.lowercased().contains("mp4"), !vUrl.isEmpty {
                    let bitrate = (vObj["bitrate"] as? NSNumber)?.int64Value ?? 0
                    let dims = extractDimensionsFromUrl(vUrl) ?? (width, height)
                    variants.append(VideoVariant(
                        url: vUrl,
                        bitrate: bitrate,
                        width: dims.0,
                        height: dims.1,
                        contentType: contentType,
                        label: buildQualityLabel(width: dims.0, height: dims.1, bitrate: bitrate)
                    ))
                }
            }
        }

        if variants.isEmpty, !primaryUrl.isEmpty {
            let dims = extractDimensionsFromUrl(primaryUrl) ?? (width, height)
            variants.append(VideoVariant(
                url: primaryUrl,
                bitrate: 0,
                width: dims.0,
                height: dims.1,
                label: buildQualityLabel(width: dims.0, height: dims.1, bitrate: 0)
            ))
        }

        let sorted = deduplicateAndSortVariants(variants)
        let bestUrl = sorted.first?.url ?? primaryUrl
        guard !bestUrl.isEmpty else { return nil }

        let isGif = explicitGif || bestUrl.lowercased().contains("tweet_video/")
        return MediaItem(
            id: id,
            type: isGif ? .gif : .video,
            previewUrl: thumb,
            downloadUrl: bestUrl,
            width: (sorted.first?.width ?? 0) > 0 ? sorted.first!.width : width,
            height: (sorted.first?.height ?? 0) > 0 ? sorted.first!.height : height,
            durationSeconds: duration,
            variants: sorted
        )
    }

    public static func parseVxTwitterJson(_ data: Data, fallbackTweetId: String) throws -> ParsedTweet {
        guard let root = try JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw NSError(domain: "PlumeParse", code: 1, userInfo: [NSLocalizedDescriptionKey: "无效 JSON"])
        }
        let tweetId = (root["tweetID"] as? String) ?? fallbackTweetId
        let authorName = (root["user_name"] as? String) ?? "X User"
        let handle = (root["user_screen_name"] as? String) ?? ""
        let avatar = root["user_profile_image_url"] as? String
        let text = (root["text"] as? String) ?? ""
        let createdAt = (root["date"] as? String) ?? ""
        let url = (root["tweetURL"] as? String) ?? "https://x.com/i/status/\(tweetId)"

        var items: [MediaItem] = []
        if let extended = root["media_extended"] as? [[String: Any]] {
            for (index, obj) in extended.enumerated() {
                guard let mediaUrl = obj["url"] as? String, !mediaUrl.isEmpty else { continue }
                let thumb = (obj["thumbnail_url"] as? String) ?? mediaUrl
                let typeStr = (obj["type"] as? String ?? "").lowercased()
                let sizeObj = obj["size"] as? [String: Any]
                let width = (sizeObj?["width"] as? NSNumber)?.intValue ?? 0
                let height = (sizeObj?["height"] as? NSNumber)?.intValue ?? 0
                let durationMs = (obj["duration_millis"] as? NSNumber)?.int64Value ?? 0

                switch typeStr {
                case "image", "photo":
                    items.append(MediaItem(
                        id: "\(tweetId)_vx_p_\(index)",
                        type: .photo,
                        previewUrl: mediaUrl,
                        downloadUrl: upgradePhotoUrlToOrig(mediaUrl),
                        width: width,
                        height: height,
                        altText: obj["altText"] as? String
                    ))
                case "video", "gif":
                    let isGif = typeStr == "gif" || mediaUrl.lowercased().contains("tweet_video/")
                    let dims = extractDimensionsFromUrl(mediaUrl) ?? (width, height)
                    let variant = VideoVariant(
                        url: mediaUrl,
                        bitrate: 0,
                        width: dims.0,
                        height: dims.1,
                        label: isGif ? "GIF MP4" : buildQualityLabel(width: dims.0, height: dims.1, bitrate: 0)
                    )
                    items.append(MediaItem(
                        id: "\(tweetId)_vx_v_\(index)",
                        type: isGif ? .gif : .video,
                        previewUrl: thumb,
                        downloadUrl: mediaUrl,
                        width: dims.0,
                        height: dims.1,
                        durationSeconds: Double(durationMs) / 1000.0,
                        variants: [variant]
                    ))
                default:
                    break
                }
            }
        }

        guard !items.isEmpty else { throw TweetResolverError.noMedia }

        return ParsedTweet(
            id: tweetId,
            url: url,
            authorName: authorName.isEmpty ? "X User" : authorName,
            authorHandle: handle.isEmpty ? "" : "@\(handle)",
            authorAvatarUrl: avatar,
            text: text,
            createdAt: createdAt,
            sourceProvider: "VxTwitter",
            mediaItems: items
        )
    }

    public static func parseSyndicationJson(_ data: Data, fallbackTweetId: String) throws -> ParsedTweet {
        guard let root = try JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw NSError(domain: "PlumeParse", code: 1, userInfo: [NSLocalizedDescriptionKey: "无效 JSON"])
        }
        if let err = root["error"] as? String {
            throw NSError(domain: "PlumeParse", code: 3, userInfo: [NSLocalizedDescriptionKey: err])
        }

        let tweetId = (root["id_str"] as? String) ?? fallbackTweetId
        let user = root["user"] as? [String: Any]
        let authorName = (user?["name"] as? String) ?? "X User"
        let handle = (user?["screen_name"] as? String) ?? ""
        let avatar = user?["profile_image_url_https"] as? String
        let text = (root["text"] as? String) ?? ""
        let createdAt = (root["created_at"] as? String) ?? ""
        let url = "https://x.com/\(handle.isEmpty ? "i" : handle)/status/\(tweetId)"

        var items: [MediaItem] = []
        if let details = root["mediaDetails"] as? [[String: Any]] {
            for (index, obj) in details.enumerated() {
                let typeStr = (obj["type"] as? String ?? "").lowercased()
                let mediaUrl = (obj["media_url_https"] as? String) ?? ""
                let origInfo = obj["original_info"] as? [String: Any]
                let width = (origInfo?["width"] as? NSNumber)?.intValue ?? 0
                let height = (origInfo?["height"] as? NSNumber)?.intValue ?? 0

                if typeStr == "photo", !mediaUrl.isEmpty {
                    items.append(MediaItem(
                        id: "\(tweetId)_syn_p_\(index)",
                        type: .photo,
                        previewUrl: mediaUrl,
                        downloadUrl: upgradePhotoUrlToOrig(mediaUrl),
                        width: width,
                        height: height
                    ))
                } else if typeStr == "video" || typeStr == "animated_gif" {
                    let videoInfo = obj["video_info"] as? [String: Any]
                    let durationMs = (videoInfo?["duration_millis"] as? NSNumber)?.int64Value ?? 0
                    var variants: [VideoVariant] = []
                    if let rawVariants = videoInfo?["variants"] as? [[String: Any]] {
                        for vObj in rawVariants {
                            let ct = (vObj["content_type"] as? String) ?? ""
                            let vUrl = (vObj["url"] as? String) ?? ""
                            if ct.lowercased().contains("mp4"), !vUrl.isEmpty {
                                let bitrate = (vObj["bitrate"] as? NSNumber)?.int64Value ?? 0
                                let dims = extractDimensionsFromUrl(vUrl) ?? (width, height)
                                variants.append(VideoVariant(
                                    url: vUrl,
                                    bitrate: bitrate,
                                    width: dims.0,
                                    height: dims.1,
                                    contentType: ct,
                                    label: buildQualityLabel(width: dims.0, height: dims.1, bitrate: bitrate)
                                ))
                            }
                        }
                    }
                    let sorted = deduplicateAndSortVariants(variants)
                    if let best = sorted.first {
                        let isGif = typeStr == "animated_gif" || best.url.lowercased().contains("tweet_video/")
                        items.append(MediaItem(
                            id: "\(tweetId)_syn_v_\(index)",
                            type: isGif ? .gif : .video,
                            previewUrl: mediaUrl,
                            downloadUrl: best.url,
                            width: best.width > 0 ? best.width : width,
                            height: best.height > 0 ? best.height : height,
                            durationSeconds: Double(durationMs) / 1000.0,
                            variants: sorted
                        ))
                    }
                }
            }
        }

        guard !items.isEmpty else { throw TweetResolverError.noMedia }

        return ParsedTweet(
            id: tweetId,
            url: url,
            authorName: authorName.isEmpty ? "X User" : authorName,
            authorHandle: handle.isEmpty ? "" : "@\(handle)",
            authorAvatarUrl: avatar,
            text: text,
            createdAt: createdAt,
            sourceProvider: "Syndication",
            mediaItems: items
        )
    }

    public static func computeSyndicationToken(_ tweetId: String) -> String {
        guard let numeric = Double(tweetId) else { return "0" }
        let value = (numeric / 1e15) * Double.pi
        let intPart = Int64(floor(value))
        var fracPart = value - Double(intPart)
        var result = String(intPart, radix: 36) + "."
        for _ in 0..<12 {
            fracPart *= 36.0
            let digit = max(0, min(35, Int(floor(fracPart))))
            result += String(digit, radix: 36)
            fracPart -= Double(digit)
        }
        return result.replacingOccurrences(of: #"(0+|\.)"#, with: "", options: .regularExpression)
    }

    public static func upgradePhotoUrlToOrig(_ url: String) -> String {
        guard url.lowercased().contains("pbs.twimg.com/media/") else { return url }
        if url.lowercased().contains("name=orig") { return url }
        if url.contains("name=") {
            return url.replacingOccurrences(of: #"name=[^&]+"#, with: "name=orig", options: .regularExpression)
        }
        let sep = url.contains("?") ? "&" : "?"
        return "\(url)\(sep)name=orig"
    }

    public static func extractDimensionsFromUrl(_ url: String) -> (Int, Int)? {
        let range = NSRange(url.startIndex..<url.endIndex, in: url)
        guard let match = dimensionsRegex.firstMatch(in: url, range: range),
              let wRange = Range(match.range(at: 1), in: url),
              let hRange = Range(match.range(at: 2), in: url),
              let w = Int(url[wRange]),
              let h = Int(url[hRange]) else {
            return nil
        }
        return (w, h)
    }

    private static func buildQualityLabel(width: Int, height: Int, bitrate: Int64) -> String {
        let shortSide = min(width, height)
        let longSide = max(width, height)
        if shortSide >= 1080 || longSide >= 1920 { return "1080p HD" }
        if shortSide >= 720 || longSide >= 1280 { return "720p HD" }
        if shortSide >= 480 || longSide >= 854 { return "480p" }
        if shortSide >= 360 || longSide >= 640 { return "360p" }
        if shortSide > 0 { return "\(shortSide)p" }
        if bitrate >= 2_000_000 { return "高清 MP4" }
        if bitrate >= 800_000 { return "标清 MP4" }
        return "MP4"
    }

    private static func deduplicateAndSortVariants(_ variants: [VideoVariant]) -> [VideoVariant] {
        var seen = Set<String>()
        let unique = variants.filter { seen.insert($0.url).inserted }
        return unique.sorted { a, b in
            let maxA = max(a.width, a.height)
            let maxB = max(b.width, b.height)
            if maxA != maxB { return maxA > maxB }
            return a.bitrate > b.bitrate
        }
    }
}

private final class NoRedirectDelegate: NSObject, URLSessionTaskDelegate {
    func urlSession(
        _ session: URLSession,
        task: URLSessionTask,
        willPerformHTTPRedirection response: HTTPURLResponse,
        newRequest request: URLRequest,
        completionHandler: @escaping (URLRequest?) -> Void
    ) {
        completionHandler(nil)
    }
}
