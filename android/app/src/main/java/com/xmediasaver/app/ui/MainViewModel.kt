package com.xmediasaver.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.xmediasaver.app.download.MediaDownloader
import com.xmediasaver.app.download.MediaShareHelper
import com.xmediasaver.app.model.DownloadedRecord
import com.xmediasaver.app.model.MediaItem
import com.xmediasaver.app.model.MediaType
import com.xmediasaver.app.model.ParsedTweet
import com.xmediasaver.app.parser.TweetMediaResolver
import com.xmediasaver.app.storage.DownloadHistoryStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MainTab { HOME, DOWNLOADS }

enum class HistoryFilter(val label: String) {
    ALL("全部"),
    VIDEO("视频"),
    PHOTO("图片"),
    GIF("动图")
}

data class MainUiState(
    val selectedTab: MainTab = MainTab.HOME,
    val urlInput: String = "",
    val isParsing: Boolean = false,
    val parseError: String? = null,
    val parsedTweet: ParsedTweet? = null,
    val selectedVariantIndices: Map<String, Int> = emptyMap(),
    val downloadProgress: Map<String, Float> = emptyMap(),
    val savedMediaRecords: Map<String, DownloadedRecord> = emptyMap(),
    val isBatchDownloading: Boolean = false,
    val batchProgressText: String? = null,
    val history: List<DownloadedRecord> = emptyList(),
    val historyFilter: HistoryFilter = HistoryFilter.ALL,
    val snackbarMessage: String? = null,
    val darkThemeOverride: Boolean? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val resolver = TweetMediaResolver()
    private val downloader = MediaDownloader()
    private val historyStore = DownloadHistoryStore(application)

    private val _uiState = MutableStateFlow(
        MainUiState(history = historyStore.load())
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun toggleDarkTheme(currentIsDark: Boolean) {
        _uiState.update { it.copy(darkThemeOverride = !currentIsDark) }
    }

    fun updateUrlInput(value: String) {
        _uiState.update { it.copy(urlInput = value, parseError = null) }
    }

    fun clearInput() {
        _uiState.update {
            it.copy(
                urlInput = "",
                parseError = null,
                parsedTweet = null,
                selectedVariantIndices = emptyMap(),
                downloadProgress = emptyMap(),
                savedMediaRecords = emptyMap()
            )
        }
    }

    fun handleIncomingSharedText(sharedText: String) {
        val cleaned = sharedText.trim()
        if (cleaned.isEmpty()) return
        _uiState.update {
            it.copy(
                selectedTab = MainTab.HOME,
                urlInput = cleaned,
                parseError = null
            )
        }
        parseTweet(cleaned)
    }

    fun parseTweet(overrideInput: String? = null) {
        val input = (overrideInput ?: _uiState.value.urlInput).trim()
        if (input.isEmpty()) {
            _uiState.update { it.copy(parseError = "请先粘贴 Twitter / X 推文链接") }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    urlInput = input,
                    isParsing = true,
                    parseError = null,
                    parsedTweet = null,
                    selectedVariantIndices = emptyMap(),
                    downloadProgress = emptyMap(),
                    savedMediaRecords = emptyMap()
                )
            }
            runCatching { resolver.resolve(input) }
                .onSuccess { tweet ->
                    _uiState.update {
                        it.copy(
                            isParsing = false,
                            parsedTweet = tweet,
                            snackbarMessage = "解析成功 (${tweet.sourceProvider})，共 ${tweet.mediaItems.size} 项媒体"
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isParsing = false,
                            parseError = error.message ?: "解析失败，请检查链接或网络"
                        )
                    }
                }
        }
    }

    fun selectVariant(mediaId: String, variantIndex: Int) {
        _uiState.update { state ->
            state.copy(
                selectedVariantIndices = state.selectedVariantIndices + (mediaId to variantIndex)
            )
        }
    }

    fun downloadItem(item: MediaItem, shareAfterDownload: Boolean = false) {
        val tweet = _uiState.value.parsedTweet ?: return
        val variantIdx = _uiState.value.selectedVariantIndices[item.id] ?: 0
        val variant = item.variants.getOrNull(variantIdx)
        val key = downloadKey(item.id, variantIdx)

        // If already downloaded and user clicked Share, share immediately without re-downloading
        val existing = _uiState.value.savedMediaRecords[key]
        if (existing != null && shareAfterDownload) {
            MediaShareHelper.shareMedia(getApplication(), existing)
            return
        }
        if (_uiState.value.downloadProgress[key]?.let { it > 0f && it < 1f } == true) return

        viewModelScope.launch {
            _uiState.update { it.copy(downloadProgress = it.downloadProgress + (key to 0.02f)) }
            runCatching {
                downloader.download(
                    context = getApplication(),
                    tweet = tweet,
                    item = item,
                    selectedVariant = variant
                ) { progress ->
                    _uiState.update { state ->
                        state.copy(downloadProgress = state.downloadProgress + (key to progress))
                    }
                }
            }.onSuccess { record ->
                appendRecord(record)
                _uiState.update { state ->
                    state.copy(
                        downloadProgress = state.downloadProgress + (key to 1f),
                        savedMediaRecords = state.savedMediaRecords + (key to record),
                        snackbarMessage = if (shareAfterDownload) "已保存，正在拉起系统分享..." else "已保存到 ${record.relativeFolder}"
                    )
                }
                if (shareAfterDownload) {
                    MediaShareHelper.shareMedia(getApplication(), record)
                }
            }.onFailure { error ->
                _uiState.update { state ->
                    state.copy(
                        downloadProgress = state.downloadProgress - key,
                        snackbarMessage = "下载失败：${error.message ?: "网络异常"}"
                    )
                }
            }
        }
    }

    fun downloadAllAndOptionallyShare(shareAfter: Boolean) {
        val tweet = _uiState.value.parsedTweet ?: return
        if (_uiState.value.isBatchDownloading) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBatchDownloading = true,
                    batchProgressText = "准备下载 0/${tweet.mediaItems.size}..."
                )
            }
            val savedRecords = mutableListOf<DownloadedRecord>()
            var failedCount = 0

            tweet.mediaItems.forEachIndexed { idx, item ->
                val variantIdx = _uiState.value.selectedVariantIndices[item.id] ?: 0
                val variant = item.variants.getOrNull(variantIdx)
                val key = downloadKey(item.id, variantIdx)
                val existing = _uiState.value.savedMediaRecords[key]
                if (existing != null) {
                    savedRecords += existing
                    return@forEachIndexed
                }

                _uiState.update {
                    it.copy(
                        batchProgressText = "正在保存 ${idx + 1}/${tweet.mediaItems.size}...",
                        downloadProgress = it.downloadProgress + (key to 0.05f)
                    )
                }

                runCatching {
                    downloader.download(
                        context = getApplication(),
                        tweet = tweet,
                        item = item,
                        selectedVariant = variant
                    ) { progress ->
                        _uiState.update { state ->
                            state.copy(downloadProgress = state.downloadProgress + (key to progress))
                        }
                    }
                }.onSuccess { record ->
                    savedRecords += record
                    appendRecord(record)
                    _uiState.update { state ->
                        state.copy(
                            downloadProgress = state.downloadProgress + (key to 1f),
                            savedMediaRecords = state.savedMediaRecords + (key to record)
                        )
                    }
                }.onFailure {
                    failedCount++
                    _uiState.update { state ->
                        state.copy(downloadProgress = state.downloadProgress - key)
                    }
                }
            }

            _uiState.update {
                it.copy(
                    isBatchDownloading = false,
                    batchProgressText = null,
                    snackbarMessage = when {
                        savedRecords.isEmpty() -> "批量保存失败，请检查网络后重试"
                        failedCount > 0 -> "已保存 ${savedRecords.size} 项（${failedCount} 项失败）"
                        shareAfter -> "已保存全部 ${savedRecords.size} 项，正在拉起系统分享..."
                        else -> "已保存全部 ${savedRecords.size} 项到系统相册"
                    }
                )
            }

            if (shareAfter && savedRecords.isNotEmpty()) {
                MediaShareHelper.shareMultipleMedia(getApplication(), savedRecords)
            }
        }
    }

    fun setHistoryFilter(filter: HistoryFilter) {
        _uiState.update { it.copy(historyFilter = filter) }
    }

    fun removeHistoryItem(recordId: String) {
        val updated = _uiState.value.history.filterNot { it.id == recordId }
        historyStore.save(updated)
        _uiState.update { it.copy(history = updated, snackbarMessage = "已移除记录") }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    private fun appendRecord(record: DownloadedRecord) {
        val updated = listOf(record) + _uiState.value.history
        historyStore.save(updated)
        _uiState.update { it.copy(history = updated) }
    }

    fun downloadKey(mediaId: String, variantIdx: Int): String = "${mediaId}_v$variantIdx"
}
