package com.xmediasaver.app

import com.xmediasaver.app.model.MediaType
import com.xmediasaver.app.parser.TweetMediaResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TweetMediaResolverTest {
    @Test
    fun parsesFxTwitterVideoWithSortedVariants() {
        val sampleJson = """
        {
          "code": 200,
          "message": "OK",
          "tweet": {
            "id": "1845442658397049011",
            "url": "https://x.com/SpaceX/status/1845442658397049011",
            "text": "Booster catch!",
            "created_at": "Sun Oct 13 12:30:00 +0000 2024",
            "author": {
              "name": "SpaceX",
              "screen_name": "SpaceX",
              "avatar_url": "https://pbs.twimg.com/avatar.jpg"
            },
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
        """.trimIndent()

        val parsed = TweetMediaResolver.parseFxTwitterJson(sampleJson, "1845442658397049011")
        assertEquals("@SpaceX", parsed.authorHandle)
        assertEquals("FxTwitter", parsed.sourceProvider)
        assertEquals(1, parsed.mediaItems.size)

        val video = parsed.mediaItems.first()
        assertEquals(MediaType.VIDEO, video.type)
        assertEquals(2, video.variants.size)
        assertEquals("1080p HD", video.variants[0].label)
        assertEquals("https://video.twimg.com/ext_tw_video/1/pu/vid/1920x1080/high.mp4", video.downloadUrl)
        assertEquals("0:42", video.durationFormatted)
    }

    @Test
    fun parsesFxTwitterMixedPhotosAndGif() {
        val sampleJson = """
        {
          "code": 200,
          "message": "OK",
          "tweet": {
            "id": "999999",
            "text": "Mixed media",
            "author": { "name": "Designer", "screen_name": "designer" },
            "media": {
              "all": [
                { "type": "photo", "url": "https://pbs.twimg.com/media/Abc123.jpg", "width": 3000, "height": 2000 },
                { "type": "gif", "url": "https://video.twimg.com/tweet_video/Gif123.mp4", "thumbnail_url": "https://pbs.twimg.com/tweet_video_thumb/Gif123.jpg", "width": 720, "height": 720 }
              ]
            }
          }
        }
        """.trimIndent()

        val parsed = TweetMediaResolver.parseFxTwitterJson(sampleJson, "999999")
        assertEquals(2, parsed.mediaItems.size)
        assertEquals(MediaType.PHOTO, parsed.mediaItems[0].type)
        assertEquals("https://pbs.twimg.com/media/Abc123.jpg?name=orig", parsed.mediaItems[0].downloadUrl)
        assertEquals(MediaType.GIF, parsed.mediaItems[1].type)
    }

    @Test
    fun parsesVxTwitterFallbackJson() {
        val sampleJson = """
        {
          "tweetID": "555555",
          "tweetURL": "https://twitter.com/demo/status/555555",
          "user_name": "Demo",
          "user_screen_name": "demo",
          "text": "Hello Vx",
          "date": "Mon Dec 29 00:00:00 +0000 2026",
          "media_extended": [
            {
              "type": "gif",
              "url": "https://video.twimg.com/tweet_video/abc.mp4",
              "thumbnail_url": "https://pbs.twimg.com/tweet_video_thumb/abc.jpg",
              "size": { "width": 480, "height": 480 },
              "duration_millis": 3000
            }
          ]
        }
        """.trimIndent()

        val parsed = TweetMediaResolver.parseVxTwitterJson(sampleJson, "555555")
        assertEquals("VxTwitter", parsed.sourceProvider)
        assertEquals(1, parsed.mediaItems.size)
        assertEquals(MediaType.GIF, parsed.mediaItems.first().type)
    }

    @Test
    fun parsesSyndicationFallbackJson() {
        val sampleJson = """
        {
          "id_str": "777777",
          "text": "Syndication video",
          "created_at": "Tue Dec 29 00:00:00 +0000 2026",
          "user": { "name": "News", "screen_name": "news" },
          "mediaDetails": [
            {
              "type": "video",
              "media_url_https": "https://pbs.twimg.com/thumb.jpg",
              "original_info": { "width": 1280, "height": 720 },
              "video_info": {
                "duration_millis": 15200,
                "variants": [
                  { "bitrate": 2176000, "content_type": "video/mp4", "url": "https://video.twimg.com/ext_tw_video/1/pu/vid/1280x720/hd.mp4" },
                  { "content_type": "application/x-mpegURL", "url": "https://video.twimg.com/ext_tw_video/1/pu/pl/hd.m3u8" }
                ]
              }
            }
          ]
        }
        """.trimIndent()

        val parsed = TweetMediaResolver.parseSyndicationJson(sampleJson, "777777")
        assertEquals("Syndication", parsed.sourceProvider)
        assertEquals(1, parsed.mediaItems.size)
        assertEquals("720p HD", parsed.mediaItems.first().variants.first().label)
    }

    @Test
    fun upgradesTwitterPhotoUrlToOrig() {
        assertEquals(
            "https://pbs.twimg.com/media/F123.jpg?name=orig",
            TweetMediaResolver.upgradePhotoUrlToOrig("https://pbs.twimg.com/media/F123.jpg")
        )
        assertEquals(
            "https://pbs.twimg.com/media/F123?format=jpg&name=orig",
            TweetMediaResolver.upgradePhotoUrlToOrig("https://pbs.twimg.com/media/F123?format=jpg&name=large")
        )
    }

    @Test
    fun computesNonEmptySyndicationToken() {
        val token = TweetMediaResolver.computeSyndicationToken("1585841080431321088")
        assertTrue(token.isNotBlank())
        assertTrue(token.all { it.isLetterOrDigit() })
    }
}
