package com.xmediasaver.app.parser

sealed class TweetLinkTarget {
    data class TweetRef(
        val tweetId: String,
        val username: String? = null
    ) : TweetLinkTarget()

    data class ShortLink(val url: String) : TweetLinkTarget()
}

object TweetUrlParser {
    private val STATUS_URL_REGEX = Regex(
        pattern = """https?://(?:(?:www|mobile|m)\.)?(?:twitter\.com|x\.com|fxtwitter\.com|vxtwitter\.com|fixupx\.com|fixvx\.com|twittpr\.com)/(?:([A-Za-z0-9_]{1,30})|i(?:/web)?)/status(?:es)?/(\d+)""",
        option = RegexOption.IGNORE_CASE
    )

    private val SHORT_TCO_REGEX = Regex(
        pattern = """https?://t\.co/[A-Za-z0-9]+""",
        option = RegexOption.IGNORE_CASE
    )

    private val RAW_ID_REGEX = Regex("""^\d{5,25}$""")

    fun parse(rawText: String): TweetLinkTarget? {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return null

        STATUS_URL_REGEX.find(trimmed)?.let { match ->
            val username = match.groupValues[1].takeIf {
                it.isNotBlank() && !it.equals("i", ignoreCase = true)
            }
            val tweetId = match.groupValues[2]
            return TweetLinkTarget.TweetRef(tweetId = tweetId, username = username)
        }

        SHORT_TCO_REGEX.find(trimmed)?.let { match ->
            return TweetLinkTarget.ShortLink(match.value)
        }

        if (RAW_ID_REGEX.matches(trimmed)) {
            return TweetLinkTarget.TweetRef(tweetId = trimmed, username = null)
        }

        return null
    }
}
