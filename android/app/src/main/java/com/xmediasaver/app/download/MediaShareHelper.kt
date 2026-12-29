package com.xmediasaver.app.download

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.xmediasaver.app.model.DownloadedRecord

object MediaShareHelper {
    fun shareMedia(context: Context, record: DownloadedRecord) {
        val uri = Uri.parse(record.contentUri)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = record.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, record.title)
            clipData = ClipData.newRawUri(record.title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        launchChooser(context, intent, "分享媒体")
    }

    fun shareMultipleMedia(context: Context, records: List<DownloadedRecord>) {
        if (records.isEmpty()) return
        if (records.size == 1) {
            shareMedia(context, records.first())
            return
        }
        val uris = ArrayList(records.map { Uri.parse(it.contentUri) })
        val allImages = records.all { it.mimeType.startsWith("image/") }
        val allVideos = records.all { it.mimeType.startsWith("video/") }
        val commonMime = when {
            allImages -> "image/*"
            allVideos -> "video/*"
            else -> "*/*"
        }
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = commonMime
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val first = uris.first()
            val clip = ClipData.newRawUri("XMediaSaver", first)
            for (i in 1 until uris.size) {
                clip.addItem(ClipData.Item(uris[i]))
            }
            clipData = clip
        }
        launchChooser(context, intent, "分享 ${records.size} 项媒体")
    }

    fun shareTextLink(context: Context, url: String, title: String = "分享直链") {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
            putExtra(Intent.EXTRA_SUBJECT, title)
        }
        launchChooser(context, intent, title)
    }

    fun openMedia(context: Context, record: DownloadedRecord) {
        val uri = Uri.parse(record.contentUri)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, record.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "无法打开文件，请前往系统相册查看", Toast.LENGTH_SHORT).show()
        }
    }

    private fun launchChooser(context: Context, intent: Intent, title: String) {
        runCatching {
            val chooser = Intent.createChooser(intent, title).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.onFailure {
            Toast.makeText(context, "未找到可用的分享应用", Toast.LENGTH_SHORT).show()
        }
    }
}
