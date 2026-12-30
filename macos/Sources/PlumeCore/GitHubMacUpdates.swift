import Foundation

public enum MacUpdateResult: Equatable, Sendable {
    case upToDate
    case noDmg
    case available(version: String, downloadUrl: String, releaseUrl: String, size: Int64)
}

public enum GitHubMacUpdates {
    public static let repository = "huhuanming/x-media-saver"
    private static let downloadRoot = "https://github.com/\(repository)/releases/download"
    private static let versionRegex = try! NSRegularExpression(pattern: #"^v?(\d+)\.(\d+)\.(\d+)$"#)

    public static func check(installedVersion: String) async throws -> MacUpdateResult {
        guard let url = URL(string: "https://api.github.com/repos/\(repository)/releases/latest") else {
            throw URLError(.badURL)
        }
        var request = URLRequest(url: url)
        request.setValue("application/vnd.github+json", forHTTPHeaderField: "Accept")
        request.setValue("PlumeMac/\(installedVersion)", forHTTPHeaderField: "User-Agent")
        request.timeoutInterval = 12

        let (data, response) = try await URLSession.shared.data(for: request)
        guard let http = response as? HTTPURLResponse else {
            throw URLError(.badServerResponse)
        }
        if http.statusCode == 404 { return .noDmg }
        guard (200..<300).contains(http.statusCode) else {
            throw NSError(domain: "PlumeMacUpdate", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: "GitHub HTTP \(http.statusCode)"])
        }
        return try parse(data, installedVersion: installedVersion)
    }

    public static func parse(_ data: Data, installedVersion: String) throws -> MacUpdateResult {
        let release = try JSONDecoder().decode(ReleasePayload.self, from: data)
        guard let latest = parseVersion(release.tagName),
              let current = parseVersion(installedVersion) else {
            return .noDmg
        }
        if latest <= current { return .upToDate }

        let expectedName = "x-media-saver-mac-\(release.tagName).dmg"
        let expectedUrl = "\(downloadRoot)/\(release.tagName)/\(expectedName)"
        let matching = release.assets.filter { asset in
            asset.name == expectedName &&
            asset.state == "uploaded" &&
            asset.size > 0 &&
            asset.browserDownloadUrl == expectedUrl
        }
        guard matching.count == 1, let dmg = matching.first else {
            return .noDmg
        }
        let cleanVersion = release.tagName.hasPrefix("v") ? String(release.tagName.dropFirst()) : release.tagName
        let releaseUrl = release.htmlUrl ?? "https://github.com/\(repository)/releases/tag/\(release.tagName)"
        return .available(version: cleanVersion, downloadUrl: dmg.browserDownloadUrl, releaseUrl: releaseUrl, size: dmg.size)
    }

    private static func parseVersion(_ raw: String) -> (Int, Int, Int)? {
        let range = NSRange(raw.startIndex..<raw.endIndex, in: raw)
        guard let match = versionRegex.firstMatch(in: raw, range: range),
              let r1 = Range(match.range(at: 1), in: raw),
              let r2 = Range(match.range(at: 2), in: raw),
              let r3 = Range(match.range(at: 3), in: raw),
              let major = Int(raw[r1]),
              let minor = Int(raw[r2]),
              let patch = Int(raw[r3]) else {
            return nil
        }
        return (major, minor, patch)
    }

    private struct ReleasePayload: Decodable {
        let tagName: String
        let htmlUrl: String?
        let assets: [AssetPayload]

        enum CodingKeys: String, CodingKey {
            case tagName = "tag_name"
            case htmlUrl = "html_url"
            case assets
        }
    }

    private struct AssetPayload: Decodable {
        let name: String
        let state: String
        let size: Int64
        let browserDownloadUrl: String

        enum CodingKeys: String, CodingKey {
            case name, state, size
            case browserDownloadUrl = "browser_download_url"
        }
    }
}
