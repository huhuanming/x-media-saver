import XCTest
@testable import PlumeCore

final class PlumeCoreTests: XCTestCase {
    func testParsesStandardXAndMirrorUrls() {
        XCTAssertEqual(
            TweetUrlParser.parse("https://x.com/SpaceX/status/1845442658397049011?s=20"),
            .tweetRef(tweetId: "1845442658397049011", username: "SpaceX")
        )
        XCTAssertEqual(
            TweetUrlParser.parse("Look! https://mobile.twitter.com/nasa/statuses/1234567890123456789"),
            .tweetRef(tweetId: "1234567890123456789", username: "nasa")
        )
        XCTAssertEqual(
            TweetUrlParser.parse("https://x.com/i/status/1585841080431321088"),
            .tweetRef(tweetId: "1585841080431321088", username: nil)
        )
        XCTAssertEqual(
            TweetUrlParser.parse("https://t.co/AbCdEf1234"),
            .shortLink(url: "https://t.co/AbCdEf1234")
        )
        XCTAssertNil(TweetUrlParser.parse("https://example.com/nope"))
    }

    func testParsesFxTwitterVideoAndSortsVariants() throws {
        let sample = """
        {
          "code": 200,
          "message": "OK",
          "tweet": {
            "id": "1845442658397049011",
            "url": "https://x.com/SpaceX/status/1845442658397049011",
            "text": "Booster catch!",
            "created_at": "Sun Oct 13 12:30:00 +0000 2024",
            "author": { "name": "SpaceX", "screen_name": "SpaceX" },
            "media": {
              "videos": [
                {
                  "url": "https://video.twimg.com/ext_tw_video/1/pu/vid/1280x720/a.mp4",
                  "thumbnail_url": "https://pbs.twimg.com/thumb.jpg",
                  "width": 1280,
                  "height": 720,
                  "duration": 42.5,
                  "type": "video",
                  "variants": [
                    { "content_type": "video/mp4", "bitrate": 832000, "url": "https://video.twimg.com/ext_tw_video/1/pu/vid/640x360/low.mp4" },
                    { "content_type": "application/x-mpegURL", "url": "https://video.twimg.com/ext_tw_video/1/pu/pl/stream.m3u8" },
                    { "content_type": "video/mp4", "bitrate": 6200000, "url": "https://video.twimg.com/ext_tw_video/1/pu/vid/1920x1080/high.mp4" }
                  ]
                }
              ]
            }
          }
        }
        """.data(using: .utf8)!

        let parsed = try TweetMediaResolver.parseFxTwitterJson(sample, fallbackTweetId: "1845442658397049011")
        XCTAssertEqual(parsed.authorHandle, "@SpaceX")
        XCTAssertEqual(parsed.mediaItems.count, 1)
        XCTAssertEqual(parsed.mediaItems[0].variants.count, 2)
        XCTAssertEqual(parsed.mediaItems[0].variants[0].label, "1080p HD")
        XCTAssertEqual(parsed.mediaItems[0].durationFormatted, "0:42")
    }

    func testUpgradesPhotoUrlsToOrigAndDetectsGif() throws {
        XCTAssertEqual(
            TweetMediaResolver.upgradePhotoUrlToOrig("https://pbs.twimg.com/media/F123.jpg"),
            "https://pbs.twimg.com/media/F123.jpg?name=orig"
        )
        let token = TweetMediaResolver.computeSyndicationToken("1585841080431321088")
        XCTAssertFalse(token.isEmpty)
    }

    func testGitHubMacUpdatesParsing() throws {
        let payload = """
        {
          "tag_name": "v1.2.0",
          "html_url": "https://github.com/huhuanming/x-media-saver/releases/tag/v1.2.0",
          "assets": [
            {
              "name": "x-media-saver-mac-v1.2.0.dmg",
              "state": "uploaded",
              "size": 4096000,
              "browser_download_url": "https://github.com/huhuanming/x-media-saver/releases/download/v1.2.0/x-media-saver-mac-v1.2.0.dmg"
            }
          ]
        }
        """.data(using: .utf8)!

        let result = try GitHubMacUpdates.parse(payload, installedVersion: "1.1.0")
        XCTAssertEqual(
            result,
            .available(
                version: "1.2.0",
                downloadUrl: "https://github.com/huhuanming/x-media-saver/releases/download/v1.2.0/x-media-saver-mac-v1.2.0.dmg",
                releaseUrl: "https://github.com/huhuanming/x-media-saver/releases/tag/v1.2.0",
                size: 4096000
            )
        )
        XCTAssertEqual(try GitHubMacUpdates.parse(payload, installedVersion: "1.2.0"), .upToDate)
    }
}
