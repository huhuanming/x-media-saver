package com.xmediasaver.app.download

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.xmediasaver.app.model.DownloadedRecord
import com.xmediasaver.app.model.MediaItem
import com.xmediasaver.app.model.MediaType
import com.xmediasaver.app.model.ParsedTweet
import com.xmediasaver.app.model.VideoVariant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

class MediaDownloader(
    private val client: OkHttpClient = defaultClient()
) {
    suspend fun download(
        context: Context,
        tweet: ParsedTweet,
        item: MediaItem,
        selectedVariant: VideoVariant? = null,
        onProgress: (Float) -> Unit
    ): DownloadedRecord = withContext(Dispatchers.IO) {
        val targetUrl = selectedVariant?.url ?: item.downloadUrl
        val isPhoto = item.type == MediaType.PHOTO
        val extension = inferExtension(targetUrl, item.type)
        val mimeType = inferMimeType(extension, item.type)
        val safeHandle = tweet.authorHandle.removePrefix("@").replace(Regex("""[^A-Za-z0-9_-]"""), "")
            .ifBlank { "x" }
        val qualitySuffix = if (!isPhoto && selectedVariant != null) {
            "_" + selectedVariant.label.replace(Regex("""[^A-Za-z0-9]"""), "")
        } else {
            ""
        }
        val fileName = "X_${safeHandle}_${tweet.id}_${System.currentTimeMillis() % 100000}${qualitySuffix}.$extension"
        val relativeFolder = if (isPhoto) "Pictures/XMediaSaver" else "Movies/XMediaSaver"

        val request = Request.Builder()
            .url(targetUrl)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("下载失败: HTTP ${response.code}")
            }
            val body = response.body ?: throw IOException("响应体为空")
            val totalBytes = body.contentLength()
            val savedResult = saveStreamToDevice(
                context = context,
                inputStream = body.byteStream(),
                totalBytes = totalBytes,
                fileName = fileName,
                mimeType = mimeType,
                isPhoto = isPhoto,
                relativeFolder = relativeFolder,
                onProgress = onProgress
            )

            val label = when (item.type) {
                MediaType.VIDEO -> buildString {
                    append(tweet.text.take(36).replace("\n", " ").ifBlank { "Twitter 视频" })
                    if (selectedVariant != null) append(" (${selectedVariant.label})")
                }
                MediaType.GIF -> tweet.text.take(36).replace("\n", " ").ifBlank { "Twitter 动图 (GIF)" }
                MediaType.PHOTO -> tweet.text.take(36).replace("\n", " ").ifBlank { "Twitter 原图" }
            }

            DownloadedRecord(
                id = UUID.randomUUID().toString(),
                tweetId = tweet.id,
                authorHandle = tweet.authorHandle.ifBlank { "@x" },
                title = label,
                type = item.type,
                contentUri = savedResult.uri.toString(),
                mimeType = mimeType,
                fileSizeBytes = savedResult.bytesWritten,
                timestampMillis = System.currentTimeMillis(),
                relativeFolder = savedResult.folder
            )
        }
    }

    private data class SaveResult(
        val uri: Uri,
        val bytesWritten: Long,
        val folder: String
    )

    private fun saveStreamToDevice(
        context: Context,
        inputStream: InputStream,
        totalBytes: Long,
        fileName: String,
        mimeType: String,
        isPhoto: Boolean,
        relativeFolder: String,
        onProgress: (Float) -> Unit
    ): SaveResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val collection = if (isPhoto) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativeFolder)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val uri = resolver.insert(collection, values)
                ?: throw IOException("无法创建相册文件")

            try {
                val written = resolver.openOutputStream(uri)?.use { out ->
                    copyWithProgress(inputStream, out, totalBytes, onProgress)
                } ?: throw IOException("无法写入相册输出流")

                val doneValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
                return SaveResult(uri = uri, bytesWritten = written, folder = relativeFolder)
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            val baseDir = if (isPhoto) {
                context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
            } else {
                context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
            } ?: context.cacheDir

            val targetDir = File(baseDir, "XMediaSaver").apply { mkdirs() }
            val outFile = File(targetDir, fileName)
            val written = FileOutputStream(outFile).use { out ->
                copyWithProgress(inputStream, out, totalBytes, onProgress)
            }
            MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf(mimeType), null)
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            return SaveResult(uri = contentUri, bytesWritten = written, folder = relativeFolder)
        }
    }

    private fun copyWithProgress(
        input: InputStream,
        output: OutputStream,
        totalBytes: Long,
        onProgress: (Float) -> Unit
    ): Long {
        val buffer = ByteArray(16 * 1024)
        var bytesCopied = 0L
        var lastReported = -1
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
            bytesCopied += read
            if (totalBytes > 0L) {
                val pct = ((bytesCopied * 100) / totalBytes).toInt().coerceIn(1, 99)
                if (pct != lastReported) {
                    lastReported = pct
                    onProgress(pct / 100f)
                }
            }
        }
        output.flush()
        onProgress(1f)
        return bytesCopied
    }

    private fun inferExtension(url: String, type: MediaType): String {
        if (type != MediaType.PHOTO) return "mp4"
        val lower = url.lowercase()
        return when {
            lower.contains("format=png") || lower.substringBefore("?").endsWith(".png") -> "png"
            lower.contains("format=webp") || lower.substringBefore("?").endsWith(".webp") -> "webp"
            else -> "jpg"
        }
    }

    private fun inferMimeType(extension: String, type: MediaType): String {
        return when {
            type != MediaType.PHOTO -> "video/mp4"
            extension == "png" -> "image/png"
            extension == "webp" -> "image/webp"
            else -> "image/jpeg"
        }
    }

    companion object {
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}
