package com.xmediasaver.app.storage

import android.content.Context
import com.xmediasaver.app.model.DownloadedRecord
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class DownloadHistoryStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun load(): List<DownloadedRecord> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<DownloadedRecord>>(raw)
        }.getOrDefault(emptyList())
    }

    fun save(records: List<DownloadedRecord>) {
        val trimmed = records.take(MAX_RECORDS)
        prefs.edit()
            .putString(KEY_HISTORY, json.encodeToString(trimmed))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "x_media_saver_history"
        private const val KEY_HISTORY = "downloaded_records_v1"
        private const val MAX_RECORDS = 200
    }
}
