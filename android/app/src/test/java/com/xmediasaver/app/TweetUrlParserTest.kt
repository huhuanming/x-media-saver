package com.xmediasaver.app

import com.xmediasaver.app.parser.TweetLinkTarget
import com.xmediasaver.app.parser.TweetUrlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TweetUrlParserTest {
    @Test
    fun parsesStandardXUrl() {
        val result = TweetUrlParser.parse("https://x.com/SpaceX/status/1845442658397049011?s=20")
        assertEquals(TweetLinkTarget.TweetRef("1845442658397049011", "SpaceX"), result)
    }

    @Test
    fun parsesMobileTwitterUrlWithSharedCaption() {
        val result = TweetUrlParser.parse("Look at this! https://mobile.twitter.com/nasa/statuses/1234567890123456789")
        assertEquals(TweetLinkTarget.TweetRef("1234567890123456789", "nasa"), result)
    }

    @Test
    fun parsesAnonymousIStatusUrl() {
        val result = TweetUrlParser.parse("https://x.com/i/status/1585841080431321088")
        assertEquals(TweetLinkTarget.TweetRef("1585841080431321088", null), result)
    }

    @Test
    fun parsesFxAndVxMirrorUrls() {
        val fx = TweetUrlParser.parse("https://fxtwitter.com/jack/status/20")
        val vx = TweetUrlParser.parse("https://fixupx.com/jack/status/20")
        assertEquals(TweetLinkTarget.TweetRef("20", "jack"), fx)
        assertEquals(TweetLinkTarget.TweetRef("20", "jack"), vx)
    }

    @Test
    fun parsesShortTcoLink() {
        val result = TweetUrlParser.parse("Check https://t.co/AbCdEf1234")
        assertEquals(TweetLinkTarget.ShortLink("https://t.co/AbCdEf1234"), result)
    }

    @Test
    fun parsesRawNumericTweetId() {
        val result = TweetUrlParser.parse("1585841080431321088")
        assertEquals(TweetLinkTarget.TweetRef("1585841080431321088", null), result)
    }

    @Test
    fun rejectsUnrelatedText() {
        assertNull(TweetUrlParser.parse("https://example.com/hello"))
        assertNull(TweetUrlParser.parse(""))
    }
}
