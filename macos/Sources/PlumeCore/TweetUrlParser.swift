import Foundation

public enum TweetLinkTarget: Equatable, Sendable {
    case tweetRef(tweetId: String, username: String?)
    case shortLink(url: String)
}

public enum TweetUrlParser {
    private static let statusRegex = try! NSRegularExpression(
        pattern: #"https?://(?:(?:www|mobile|m)\.)?(?:twitter\.com|x\.com|fxtwitter\.com|vxtwitter\.com|fixupx\.com|fixvx\.com|twittpr\.com)/(?:([A-Za-z0-9_]{1,30})|i(?:/web)?)/status(?:es)?/(\d+)"#,
        options: [.caseInsensitive]
    )

    private static let shortTcoRegex = try! NSRegularExpression(
        pattern: #"https?://t\.co/[A-Za-z0-9]+"#,
        options: [.caseInsensitive]
    )

    private static let rawIdRegex = try! NSRegularExpression(
        pattern: #"^\d{5,25}$"#,
        options: []
    )

    public static func parse(_ rawText: String) -> TweetLinkTarget? {
        let trimmed = rawText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return nil }
        let fullRange = NSRange(trimmed.startIndex..<trimmed.endIndex, in: trimmed)

        if let match = statusRegex.firstMatch(in: trimmed, range: fullRange) {
            var username: String? = nil
            if let userRange = Range(match.range(at: 1), in: trimmed) {
                let candidate = String(trimmed[userRange])
                if !candidate.isEmpty && candidate.lowercased() != "i" {
                    username = candidate
                }
            }
            if let idRange = Range(match.range(at: 2), in: trimmed) {
                let tweetId = String(trimmed[idRange])
                return .tweetRef(tweetId: tweetId, username: username)
            }
        }

        if let match = shortTcoRegex.firstMatch(in: trimmed, range: fullRange),
           let range = Range(match.range, in: trimmed) {
            return .shortLink(url: String(trimmed[range]))
        }

        if rawIdRegex.firstMatch(in: trimmed, range: fullRange) != nil {
            return .tweetRef(tweetId: trimmed, username: nil)
        }

        return nil
    }
}
