package com.xmediasaver.app.parser

import com.xmediasaver.app.model.MediaItem
import com.xmediasaver.app.model.MediaType
import com.xmediasaver.app.model.ParsedTweet
import com.xmediasaver.app.model.VideoVariant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.floor

class TweetMediaResolver(
    private val client: OkHttpClient = defaultClient()
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun resolve(rawInput: String): ParsedTweet = withContext(Dispatchers.IO) {
        val initial = TweetUrlParser.parse(rawInput)
            ?: throw IllegalArgumentException("无法识别推文链接，请粘贴完整的 x.com / twitter.com 链接或 t.co 短链")

        val ref = when (initial) {
            is TweetLinkTarget.TweetRef -> initial
            is TweetLinkTarget.ShortLink -> resolveShortLink(initial.url)
        }

        val errors = mutableListOf<String>()

        // 1. Primary: FxTwitter API
        runCatching { fetchFxTwitter(ref) }
            .onSuccess { return@withContext it }
            .onFailure { errors += "FxTwitter: ${it.message}" }

        // 2. Fallback 1: VxTwitter API
        runCatching { fetchVxTwitter(ref) }
            .onSuccess { return@withContext it }
            .onFailure { errors += "VxTwitter: ${it.message}" }

        // 3. Fallback 2: Twitter public Syndication API
        runCatching { fetchSyndication(ref) }
            .onSuccess { return@withContext it }
            .onFailure { errors += "Syndication: ${it.message}" }

        throw IOException("解析失败（推文可能已删除、设为私密或网络受限）。\n${errors.joinToString("\n")}")
    }

    private fun resolveShortLink(shortUrl: String): TweetLinkTarget.TweetRef {
        val noRedirectClient = client.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        var currentUrl = shortUrl
        repeat(5) {
            val request = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", USER_AGENT)
                .build()
            noRedirectClient.newCall(request).execute().use { response ->
                val location = response.header("Location")
                if (!location.isNullOrBlank()) {
                    val parsed = TweetUrlParser.parse(location)
                    if (parsed is TweetLinkTarget.TweetRef) {
                        return parsed
                    }
                    currentUrl = location
                } else {
                    val parsed = TweetUrlParser.parse(response.request.url.toString())
                    if (parsed is TweetLinkTarget.TweetRef) {
                        return parsed
                    }
                    throw IOException("短链未指向有效的 Twitter/X 推文")
                }
            }
        }
        throw IOException("短链重定向次数过多，无法提取推文 ID")
    }

    private fun fetchFxTwitter(ref: TweetLinkTarget.TweetRef): ParsedTweet {
        val userSegment = ref.username ?: "i"
        val endpoint = "https://api.fxtwitter.com/$userSegment/status/${ref.tweetId}"
        val body = httpGet(endpoint)
        return parseFxTwitterJson(body, ref.tweetId, json)
    }

    private fun fetchVxTwitter(ref: TweetLinkTarget.TweetRef): ParsedTweet {
        val userSegment = ref.username ?: "i"
        val endpoint = "https://api.vxtwitter.com/$userSegment/status/${ref.tweetId}"
        val body = httpGet(endpoint)
        return parseVxTwitterJson(body, ref.tweetId, json)
    }

    private fun fetchSyndication(ref: TweetLinkTarget.TweetRef): ParsedTweet {
        val token = computeSyndicationToken(ref.tweetId)
        val endpoint = "https://cdn.syndication.twimg.com/tweet-result?id=${ref.tweetId}&lang=en&token=$token"
        val body = httpGet(endpoint)
        return parseSyndicationJson(body, ref.tweetId, json)
    }

    private fun httpGet(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}")
            }
            if (body.isBlank() || !body.trimStart().startsWith("{")) {
                throw IOException("返回内容非有效 JSON")
            }
            return body
        }
    }

    companion object {
        private const val USER_AGENT = "XMediaSaver/1.0 (+https://github.com/huhuanming/x-media-saver)"
        private val DIMENSIONS_REGEX = Regex("""/(\d{2,4})x(\d{2,4})/""")

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()

        internal fun parseFxTwitterJson(
            rawJson: String,
            fallbackTweetId: String,
            json: Json = Json { ignoreUnknownKeys = true }
        ): ParsedTweet {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val code = root["code"]?.asIntOrNull() ?: 200
            if (code != 200) {
                throw IOException(root["message"]?.asStringOrNull() ?: "HTTP $code")
            }
            val tweet = root["tweet"]?.asObjectOrNull()
                ?: throw IOException("未找到推文数据")

            val tweetId = tweet["id"]?.asStringOrNull() ?: fallbackTweetId
            val author = tweet["author"]?.asObjectOrNull()
            val authorName = author?.get("name")?.asStringOrNull().orEmpty().ifBlank { "X User" }
            val handle = author?.get("screen_name")?.asStringOrNull().orEmpty()
            val avatar = author?.get("avatar_url")?.asStringOrNull()
            val text = tweet["text"]?.asStringOrNull().orEmpty()
            val createdAt = tweet["created_at"]?.asStringOrNull().orEmpty()
            val url = tweet["url"]?.asStringOrNull() ?: "https://x.com/i/status/$tweetId"

            var isQuoted = false
            var items = extractFxMediaObject(tweet["media"]?.asObjectOrNull(), tweetId)
            if (items.isEmpty()) {
                val quote = tweet["quote"]?.asObjectOrNull()
                val quotedItems = extractFxMediaObject(quote?.get("media")?.asObjectOrNull(), tweetId)
                if (quotedItems.isNotEmpty()) {
                    items = quotedItems
                    isQuoted = true
                }
            }

            if (items.isEmpty()) {
                throw IOException("该推文不包含可下载的视频、图片或动图")
            }

            return ParsedTweet(
                id = tweetId,
                url = url,
                authorName = authorName,
                authorHandle = if (handle.isNotBlank()) "@$handle" else "",
                authorAvatarUrl = avatar,
                text = text,
                createdAt = createdAt,
                sourceProvider = "FxTwitter",
                mediaItems = items,
                isFromQuotedTweet = isQuoted
            )
        }

        private fun extractFxMediaObject(mediaObj: JsonObject?, tweetId: String): List<MediaItem> {
            if (mediaObj == null) return emptyList()
            val results = mutableListOf<MediaItem>()

            val allArray = mediaObj["all"]?.asArrayOrNull()
            if (allArray != null && allArray.isNotEmpty()) {
                allArray.forEachIndexed { index, element ->
                    val obj = element.asObjectOrNull() ?: return@forEachIndexed
                    val typeStr = obj["type"]?.asStringOrNull().orEmpty().lowercase()
                    when (typeStr) {
                        "photo", "image" -> parseFxPhoto(obj, "${tweetId}_p_$index")?.let(results::add)
                        "video", "gif" -> parseFxVideoOrGif(obj, "${tweetId}_v_$index", typeStr == "gif")?.let(results::add)
                    }
                }
                if (results.isNotEmpty()) return results
            }

            mediaObj["videos"]?.asArrayOrNull()?.forEachIndexed { index, element ->
                val obj = element.asObjectOrNull() ?: return@forEachIndexed
                val typeStr = obj["type"]?.asStringOrNull().orEmpty().lowercase()
                parseFxVideoOrGif(obj, "${tweetId}_v_$index", typeStr == "gif")?.let(results::add)
            }

            mediaObj["photos"]?.asArrayOrNull()?.forEachIndexed { index, element ->
                val obj = element.asObjectOrNull() ?: return@forEachIndexed
                parseFxPhoto(obj, "${tweetId}_p_$index")?.let(results::add)
            }

            return results
        }

        private fun parseFxPhoto(obj: JsonObject, id: String): MediaItem? {
            val rawUrl = obj["url"]?.asStringOrNull() ?: return null
            val origUrl = upgradePhotoUrlToOrig(rawUrl)
            return MediaItem(
                id = id,
                type = MediaType.PHOTO,
                previewUrl = rawUrl,
                downloadUrl = origUrl,
                width = obj["width"]?.asIntOrNull() ?: 0,
                height = obj["height"]?.asIntOrNull() ?: 0,
                altText = obj["altText"]?.asStringOrNull() ?: obj["alt_text"]?.asStringOrNull()
            )
        }

        private fun parseFxVideoOrGif(obj: JsonObject, id: String, explicitGif: Boolean): MediaItem? {
            val primaryUrl = obj["url"]?.asStringOrNull().orEmpty()
            val thumb = obj["thumbnail_url"]?.asStringOrNull().orEmpty()
            val width = obj["width"]?.asIntOrNull() ?: 0
            val height = obj["height"]?.asIntOrNull() ?: 0
            val duration = obj["duration"]?.asDoubleOrNull() ?: 0.0

            val variants = mutableListOf<VideoVariant>()
            obj["variants"]?.asArrayOrNull()?.forEach { vEl ->
                val vObj = vEl.asObjectOrNull() ?: return@forEach
                val contentType = vObj["content_type"]?.asStringOrNull().orEmpty()
                val vUrl = vObj["url"]?.asStringOrNull().orEmpty()
                if (contentType.contains("mp4", ignoreCase = true) && vUrl.isNotBlank()) {
                    val bitrate = vObj["bitrate"]?.asLongOrNull() ?: 0L
                    val (vw, vh) = extractDimensionsFromUrl(vUrl) ?: (width to height)
                    variants += VideoVariant(
                        url = vUrl,
                        bitrate = bitrate,
                        width = vw,
                        height = vh,
                        contentType = contentType,
                        label = buildQualityLabel(vw, vh, bitrate)
                    )
                }
            }

            if (variants.isEmpty() && primaryUrl.isNotBlank()) {
                val (vw, vh) = extractDimensionsFromUrl(primaryUrl) ?: (width to height)
                variants += VideoVariant(
                    url = primaryUrl,
                    bitrate = 0L,
                    width = vw,
                    height = vh,
                    label = buildQualityLabel(vw, vh, 0L)
                )
            }

            val sortedVariants = deduplicateAndSortVariants(variants)
            val bestUrl = sortedVariants.firstOrNull()?.url ?: primaryUrl
            if (bestUrl.isBlank()) return null

            val isGif = explicitGif || bestUrl.contains("tweet_video/", ignoreCase = true)
            return MediaItem(
                id = id,
                type = if (isGif) MediaType.GIF else MediaType.VIDEO,
                previewUrl = thumb,
                downloadUrl = bestUrl,
                width = sortedVariants.firstOrNull()?.width?.takeIf { it > 0 } ?: width,
                height = sortedVariants.firstOrNull()?.height?.takeIf { it > 0 } ?: height,
                durationSeconds = duration,
                variants = sortedVariants
            )
        }

        internal fun parseVxTwitterJson(
            rawJson: String,
            fallbackTweetId: String,
            json: Json = Json { ignoreUnknownKeys = true }
        ): ParsedTweet {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val tweetId = root["tweetID"]?.asStringOrNull() ?: fallbackTweetId
            val authorName = root["user_name"]?.asStringOrNull().orEmpty().ifBlank { "X User" }
            val handle = root["user_screen_name"]?.asStringOrNull().orEmpty()
            val avatar = root["user_profile_image_url"]?.asStringOrNull()
            val text = root["text"]?.asStringOrNull().orEmpty()
            val createdAt = root["date"]?.asStringOrNull().orEmpty()
            val url = root["tweetURL"]?.asStringOrNull() ?: "https://x.com/i/status/$tweetId"

            val items = mutableListOf<MediaItem>()
            val extended = root["media_extended"]?.asArrayOrNull()
            extended?.forEachIndexed { index, el ->
                val obj = el.asObjectOrNull() ?: return@forEachIndexed
                val mediaUrl = obj["url"]?.asStringOrNull() ?: return@forEachIndexed
                val thumb = obj["thumbnail_url"]?.asStringOrNull() ?: mediaUrl
                val typeStr = obj["type"]?.asStringOrNull().orEmpty().lowercase()
                val sizeObj = obj["size"]?.asObjectOrNull()
                val width = sizeObj?.get("width")?.asIntOrNull() ?: 0
                val height = sizeObj?.get("height")?.asIntOrNull() ?: 0
                val durationMs = obj["duration_millis"]?.asLongOrNull() ?: 0L

                when (typeStr) {
                    "image", "photo" -> {
                        items += MediaItem(
                            id = "${tweetId}_vx_p_$index",
                            type = MediaType.PHOTO,
                            previewUrl = mediaUrl,
                            downloadUrl = upgradePhotoUrlToOrig(mediaUrl),
                            width = width,
                            height = height,
                            altText = obj["altText"]?.asStringOrNull()
                        )
                    }
                    "video", "gif" -> {
                        val isGif = typeStr == "gif" || mediaUrl.contains("tweet_video/", ignoreCase = true)
                        val (vw, vh) = extractDimensionsFromUrl(mediaUrl) ?: (width to height)
                        val variant = VideoVariant(
                            url = mediaUrl,
                            bitrate = 0L,
                            width = vw,
                            height = vh,
                            label = if (isGif) "GIF MP4" else buildQualityLabel(vw, vh, 0L)
                        )
                        items += MediaItem(
                            id = "${tweetId}_vx_v_$index",
                            type = if (isGif) MediaType.GIF else MediaType.VIDEO,
                            previewUrl = thumb,
                            downloadUrl = mediaUrl,
                            width = vw,
                            height = vh,
                            durationSeconds = durationMs / 1000.0,
                            variants = listOf(variant)
                        )
                    }
                }
            }

            if (items.isEmpty()) {
                throw IOException("VxTwitter 未返回可下载媒体")
            }

            return ParsedTweet(
                id = tweetId,
                url = url,
                authorName = authorName,
                authorHandle = if (handle.isNotBlank()) "@$handle" else "",
                authorAvatarUrl = avatar,
                text = text,
                createdAt = createdAt,
                sourceProvider = "VxTwitter",
                mediaItems = items
            )
        }

        internal fun parseSyndicationJson(
            rawJson: String,
            fallbackTweetId: String,
            json: Json = Json { ignoreUnknownKeys = true }
        ): ParsedTweet {
            val root = json.parseToJsonElement(rawJson).jsonObject
            if (root["error"] != null) {
                throw IOException(root["error"]?.asStringOrNull() ?: "Syndication error")
            }

            val tweetId = root["id_str"]?.asStringOrNull() ?: fallbackTweetId
            val user = root["user"]?.asObjectOrNull()
            val authorName = user?.get("name")?.asStringOrNull().orEmpty().ifBlank { "X User" }
            val handle = user?.get("screen_name")?.asStringOrNull().orEmpty()
            val avatar = user?.get("profile_image_url_https")?.asStringOrNull()
            val text = root["text"]?.asStringOrNull().orEmpty()
            val createdAt = root["created_at"]?.asStringOrNull().orEmpty()
            val url = "https://x.com/${handle.ifBlank { "i" }}/status/$tweetId"

            val items = mutableListOf<MediaItem>()
            val details = root["mediaDetails"]?.asArrayOrNull()
            details?.forEachIndexed { index, el ->
                val obj = el.asObjectOrNull() ?: return@forEachIndexed
                val typeStr = obj["type"]?.asStringOrNull().orEmpty().lowercase()
                val mediaUrl = obj["media_url_https"]?.asStringOrNull().orEmpty()
                val origInfo = obj["original_info"]?.asObjectOrNull()
                val width = origInfo?.get("width")?.asIntOrNull() ?: 0
                val height = origInfo?.get("height")?.asIntOrNull() ?: 0

                when (typeStr) {
                    "photo" -> if (mediaUrl.isNotBlank()) {
                        items += MediaItem(
                            id = "${tweetId}_syn_p_$index",
                            type = MediaType.PHOTO,
                            previewUrl = mediaUrl,
                            downloadUrl = upgradePhotoUrlToOrig(mediaUrl),
                            width = width,
                            height = height
                        )
                    }
                    "video", "animated_gif" -> {
                        val videoInfo = obj["video_info"]?.asObjectOrNull()
                        val durationMs = videoInfo?.get("duration_millis")?.asLongOrNull() ?: 0L
                        val variants = mutableListOf<VideoVariant>()
                        videoInfo?.get("variants")?.asArrayOrNull()?.forEach { vEl ->
                            val vObj = vEl.asObjectOrNull() ?: return@forEach
                            val ct = vObj["content_type"]?.asStringOrNull().orEmpty()
                            val vUrl = vObj["url"]?.asStringOrNull().orEmpty()
                            if (ct.contains("mp4", ignoreCase = true) && vUrl.isNotBlank()) {
                                val bitrate = vObj["bitrate"]?.asLongOrNull() ?: 0L
                                val (vw, vh) = extractDimensionsFromUrl(vUrl) ?: (width to height)
                                variants += VideoVariant(
                                    url = vUrl,
                                    bitrate = bitrate,
                                    width = vw,
                                    height = vh,
                                    contentType = ct,
                                    label = buildQualityLabel(vw, vh, bitrate)
                                )
                            }
                        }
                        val sorted = deduplicateAndSortVariants(variants)
                        val best = sorted.firstOrNull()
                        if (best != null) {
                            val isGif = typeStr == "animated_gif" || best.url.contains("tweet_video/", ignoreCase = true)
                            items += MediaItem(
                                id = "${tweetId}_syn_v_$index",
                                type = if (isGif) MediaType.GIF else MediaType.VIDEO,
                                previewUrl = mediaUrl,
                                downloadUrl = best.url,
                                width = best.width.takeIf { it > 0 } ?: width,
                                height = best.height.takeIf { it > 0 } ?: height,
                                durationSeconds = durationMs / 1000.0,
                                variants = sorted
                            )
                        }
                    }
                }
            }

            if (items.isEmpty()) {
                throw IOException("Syndication API 未返回可下载媒体")
            }

            return ParsedTweet(
                id = tweetId,
                url = url,
                authorName = authorName,
                authorHandle = if (handle.isNotBlank()) "@$handle" else "",
                authorAvatarUrl = avatar,
                text = text,
                createdAt = createdAt,
                sourceProvider = "Syndication",
                mediaItems = items
            )
        }

        internal fun computeSyndicationToken(tweetId: String): String {
            val numeric = tweetId.toDoubleOrNull() ?: return "0"
            val value = (numeric / 1e15) * PI
            val intPart = floor(value).toLong()
            var fracPart = value - intPart
            val sb = StringBuilder()
            sb.append(intPart.toString(36))
            sb.append('.')
            repeat(12) {
                fracPart *= 36.0
                val digit = floor(fracPart).toInt().coerceIn(0, 35)
                sb.append(digit.toString(36))
                fracPart -= digit
            }
            return sb.toString().replace(Regex("""(0+|\.)"""), "")
        }

        internal fun upgradePhotoUrlToOrig(url: String): String {
            if (!url.contains("pbs.twimg.com/media/", ignoreCase = true)) return url
            if (url.contains("name=orig", ignoreCase = true)) return url
            if (url.contains("name=")) {
                return url.replace(Regex("""name=[^&]+"""), "name=orig")
            }
            val sep = if (url.contains("?")) "&" else "?"
            return "${url}${sep}name=orig"
        }

        internal fun extractDimensionsFromUrl(url: String): Pair<Int, Int>? {
            val match = DIMENSIONS_REGEX.find(url) ?: return null
            val w = match.groupValues[1].toIntOrNull() ?: return null
            val h = match.groupValues[2].toIntOrNull() ?: return null
            return w to h
        }

        private fun buildQualityLabel(width: Int, height: Int, bitrate: Long): String {
            val shortSide = minOf(width, height)
            val longSide = maxOf(width, height)
            return when {
                shortSide >= 1080 || longSide >= 1920 -> "1080p HD"
                shortSide >= 720 || longSide >= 1280 -> "720p HD"
                shortSide >= 480 || longSide >= 854 -> "480p"
                shortSide >= 360 || longSide >= 640 -> "360p"
                shortSide > 0 -> "${shortSide}p"
                bitrate >= 2_000_000L -> "高清 MP4"
                bitrate >= 800_000L -> "标清 MP4"
                else -> "MP4"
            }
        }

        private fun deduplicateAndSortVariants(variants: List<VideoVariant>): List<VideoVariant> {
            return variants
                .distinctBy { it.url }
                .sortedWith(
                    compareByDescending<VideoVariant> { maxOf(it.width, it.height) }
                        .thenByDescending { it.bitrate }
                )
        }

        private fun JsonElement.asObjectOrNull(): JsonObject? = this as? JsonObject
        private fun JsonElement.asArrayOrNull(): JsonArray? = this as? JsonArray
        private fun JsonElement.asStringOrNull(): String? = (this as? JsonPrimitive)?.contentOrNull
        private fun JsonElement.asIntOrNull(): Int? = (this as? JsonPrimitive)?.intOrNull
        private fun JsonElement.asLongOrNull(): Long? = (this as? JsonPrimitive)?.longOrNull
        private fun JsonElement.asDoubleOrNull(): Double? = (this as? JsonPrimitive)?.doubleOrNull
    }
}
