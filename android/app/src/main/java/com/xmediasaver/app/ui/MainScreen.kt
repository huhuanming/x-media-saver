package com.xmediasaver.app.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.GifBox
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.xmediasaver.app.R
import com.xmediasaver.app.download.MediaShareHelper
import com.xmediasaver.app.model.DownloadedRecord
import com.xmediasaver.app.model.MediaItem
import com.xmediasaver.app.model.MediaType
import com.xmediasaver.app.model.ParsedTweet
import com.xmediasaver.app.ui.theme.XAmber
import com.xmediasaver.app.ui.theme.XAmberLight
import com.xmediasaver.app.ui.theme.XBlue
import com.xmediasaver.app.ui.theme.XGreen
import com.xmediasaver.app.ui.theme.XGreenLight
import com.xmediasaver.app.update.ApkUpdater
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MainScreen(
    viewModel: MainViewModel,
    apkUpdater: ApkUpdater,
    isDarkTheme: Boolean
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val updateState by apkUpdater.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    ApkUpdateDialog(updater = apkUpdater)

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopHeaderBar(
                isDarkTheme = isDarkTheme,
                hasUpdate = updateState.hasUpdate,
                onCheckUpdate = {
                    apkUpdater.openPrompt()
                    if (!updateState.hasUpdate) apkUpdater.check(automatic = false)
                },
                onToggleTheme = { viewModel.toggleDarkTheme(isDarkTheme) },
                onShareTipClick = {
                    viewModel.showMessage("在 X / Twitter App 中点「分享 → Plume」即可直接解析")
                }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp
            ) {
                NavigationBarItem(
                    selected = state.selectedTab == MainTab.HOME,
                    onClick = { viewModel.selectTab(MainTab.HOME) },
                    icon = { Icon(Icons.Outlined.Link, contentDescription = "解析下载") },
                    label = { Text("解析下载", fontSize = 12.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = XBlue,
                        selectedTextColor = XBlue,
                        indicatorColor = XBlue.copy(alpha = 0.14f)
                    )
                )
                NavigationBarItem(
                    selected = state.selectedTab == MainTab.DOWNLOADS,
                    onClick = { viewModel.selectTab(MainTab.DOWNLOADS) },
                    icon = { Icon(Icons.Outlined.Download, contentDescription = "已下载") },
                    label = { Text("已下载 (${state.history.size})", fontSize = 12.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = XBlue,
                        selectedTextColor = XBlue,
                        indicatorColor = XBlue.copy(alpha = 0.14f)
                    )
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (state.selectedTab) {
                MainTab.HOME -> HomeTabContent(
                    state = state,
                    isDarkTheme = isDarkTheme,
                    onUrlChange = viewModel::updateUrlInput,
                    onClearUrl = viewModel::clearInput,
                    onPasteFromClipboard = {
                        val text = readClipboardText(context)
                        if (text.isNullOrBlank()) {
                            viewModel.showMessage("剪贴板为空")
                        } else {
                            viewModel.parseTweet(text)
                        }
                    },
                    onParseClick = { viewModel.parseTweet() },
                    onSelectVariant = viewModel::selectVariant,
                    onDownloadItem = { item, shareAfter -> viewModel.downloadItem(item, shareAfter) },
                    onDownloadAll = { shareAfter -> viewModel.downloadAllAndOptionallyShare(shareAfter) },
                    onOpenDownloads = { viewModel.selectTab(MainTab.DOWNLOADS) },
                    downloadKeyProvider = viewModel::downloadKey
                )
                MainTab.DOWNLOADS -> DownloadsTabContent(
                    state = state,
                    isDarkTheme = isDarkTheme,
                    onFilterSelected = viewModel::setHistoryFilter,
                    onShareRecord = { MediaShareHelper.shareMedia(context, it) },
                    onOpenRecord = { MediaShareHelper.openMedia(context, it) },
                    onDeleteRecord = { viewModel.removeHistoryItem(it.id) }
                )
            }
        }
    }
}

@Composable
private fun TopHeaderBar(
    isDarkTheme: Boolean,
    hasUpdate: Boolean,
    onCheckUpdate: () -> Unit,
    onToggleTheme: () -> Unit,
    onShareTipClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.plume_logo),
                    contentDescription = "Plume",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Plume",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "视频 · 原图 · GIF",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = XBlue.copy(alpha = 0.14f),
                    modifier = Modifier.clickable(onClick = onShareTipClick)
                ) {
                    Text(
                        text = "支持分享",
                        color = XBlue,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
                IconButton(
                    onClick = onCheckUpdate,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box {
                        Icon(
                            imageVector = Icons.Outlined.SystemUpdate,
                            contentDescription = "检查更新",
                            tint = if (hasUpdate) XBlue else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (hasUpdate) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .align(Alignment.TopEnd)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error)
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                        contentDescription = "切换主题",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeTabContent(
    state: MainUiState,
    isDarkTheme: Boolean,
    onUrlChange: (String) -> Unit,
    onClearUrl: () -> Unit,
    onPasteFromClipboard: () -> Unit,
    onParseClick: () -> Unit,
    onSelectVariant: (String, Int) -> Unit,
    onDownloadItem: (MediaItem, Boolean) -> Unit,
    onDownloadAll: (Boolean) -> Unit,
    onOpenDownloads: () -> Unit,
    downloadKeyProvider: (String, Int) -> String
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            LinkInputCard(
                urlInput = state.urlInput,
                isParsing = state.isParsing,
                onUrlChange = onUrlChange,
                onClearUrl = onClearUrl,
                onPasteFromClipboard = onPasteFromClipboard,
                onParseClick = onParseClick
            )
        }

        if (state.isParsing) {
            item { ParsingLoadingCard() }
        } else if (state.parseError != null) {
            item {
                ErrorBannerCard(
                    message = state.parseError,
                    onRetry = onParseClick
                )
            }
        } else if (state.parsedTweet != null) {
            item {
                ParsedTweetResultCard(
                    tweet = state.parsedTweet,
                    state = state,
                    isDarkTheme = isDarkTheme,
                    onSelectVariant = onSelectVariant,
                    onDownloadItem = onDownloadItem,
                    onDownloadAll = onDownloadAll,
                    onOpenDownloads = onOpenDownloads,
                    downloadKeyProvider = downloadKeyProvider
                )
            }
        } else {
            item { EmptyGuideCards() }
        }
    }
}

@Composable
private fun LinkInputCard(
    urlInput: String,
    isParsing: Boolean,
    onUrlChange: (String) -> Unit,
    onClearUrl: () -> Unit,
    onPasteFromClipboard: () -> Unit,
    onParseClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "推文链接",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(
                    onClick = onPasteFromClipboard,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentPaste,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("粘贴并解析", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            OutlinedTextField(
                value = urlInput,
                onValueChange = onUrlChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = {
                    Text(
                        "粘贴 x.com / twitter.com / t.co 推文链接...",
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                trailingIcon = {
                    if (urlInput.isNotEmpty()) {
                        IconButton(onClick = onClearUrl) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "清除",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = XBlue,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                )
            )

            Button(
                onClick = onParseClick,
                enabled = !isParsing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = XBlue)
            ) {
                if (isParsing) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("正在解析媒体...", fontWeight = FontWeight.SemiBold)
                } else {
                    Text("解析推文媒体", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ParsingLoadingCard() {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(color = XBlue)
            Text(
                text = "正在提取高清视频 / 原图 / 动图直链...",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ErrorBannerCard(
    message: String,
    onRetry: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.1f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "解析未成功",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            OutlinedButton(
                onClick = onRetry,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("重试解析")
            }
        }
    }
}

@Composable
private fun EmptyGuideCards() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(XBlue.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = null,
                        tint = XBlue,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text(
                    text = "粘贴链接即可下载与分享",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "支持多画质视频（1080p / 720p / 480p）、无损原图（多图一键保存）以及 Twitter 动图（GIF），保存后可直接分享到微信、Telegram 等应用。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "快捷用法：系统分享一键解析",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "在 X / Twitter 客户端内点击推文右下角「分享」→ 选择 Plume，无需手动复制粘贴，自动解析出所有高清媒体。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ParsedTweetResultCard(
    tweet: ParsedTweet,
    state: MainUiState,
    isDarkTheme: Boolean,
    onSelectVariant: (String, Int) -> Unit,
    onDownloadItem: (MediaItem, Boolean) -> Unit,
    onDownloadAll: (Boolean) -> Unit,
    onOpenDownloads: () -> Unit,
    downloadKeyProvider: (String, Int) -> String
) {
    val context = LocalContext.current
    val greenColor = if (isDarkTheme) XGreen else XGreenLight
    val amberColor = if (isDarkTheme) XAmber else XAmberLight

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Author Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!tweet.authorAvatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = tweet.authorAvatarUrl,
                        contentDescription = tweet.authorName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(XBlue),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tweet.authorName.firstOrNull()?.uppercase() ?: "X",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = tweet.authorName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (tweet.authorHandle.isNotBlank()) {
                            Text(
                                text = tweet.authorHandle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            append("解析源: ${tweet.sourceProvider}")
                            if (tweet.isFromQuotedTweet) append(" · 引用推文媒体")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Share Direct Link button
                val primaryLink = tweet.mediaItems.firstOrNull()?.let { firstItem ->
                    val idx = state.selectedVariantIndices[firstItem.id] ?: 0
                    firstItem.variants.getOrNull(idx)?.url ?: firstItem.downloadUrl
                } ?: tweet.url

                IconButton(
                    onClick = { MediaShareHelper.shareTextLink(context, primaryLink, "分享媒体直链") },
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = "分享直链",
                        tint = XBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }

                val badgeText = when {
                    tweet.mediaItems.size > 1 -> "${tweet.mediaItems.size} 项媒体"
                    tweet.mediaItems.firstOrNull()?.type == MediaType.VIDEO -> "VIDEO"
                    tweet.mediaItems.firstOrNull()?.type == MediaType.GIF -> "GIF"
                    else -> "PHOTO"
                }
                val badgeColor = when {
                    tweet.mediaItems.size > 1 -> amberColor
                    tweet.mediaItems.firstOrNull()?.type == MediaType.GIF -> amberColor
                    else -> XBlue
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = badgeText,
                        color = badgeColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (tweet.text.isNotBlank()) {
                Text(
                    text = tweet.text,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (tweet.mediaItems.size == 1) {
                SingleMediaSection(
                    item = tweet.mediaItems.first(),
                    state = state,
                    greenColor = greenColor,
                    onSelectVariant = onSelectVariant,
                    onDownloadItem = onDownloadItem,
                    onOpenDownloads = onOpenDownloads,
                    downloadKeyProvider = downloadKeyProvider
                )
            } else {
                MultiMediaSection(
                    items = tweet.mediaItems,
                    state = state,
                    greenColor = greenColor,
                    onDownloadItem = onDownloadItem,
                    onDownloadAll = onDownloadAll,
                    downloadKeyProvider = downloadKeyProvider
                )
            }
        }
    }
}

@Composable
private fun SingleMediaSection(
    item: MediaItem,
    state: MainUiState,
    greenColor: Color,
    onSelectVariant: (String, Int) -> Unit,
    onDownloadItem: (MediaItem, Boolean) -> Unit,
    onOpenDownloads: () -> Unit,
    downloadKeyProvider: (String, Int) -> String
) {
    val context = LocalContext.current
    val selectedIdx = state.selectedVariantIndices[item.id] ?: 0
    val selectedVariant = item.variants.getOrNull(selectedIdx)
    val key = downloadKeyProvider(item.id, selectedIdx)
    val progress = state.downloadProgress[key] ?: 0f
    val savedRecord = state.savedMediaRecords[key]

    // Preview box
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(listOf(Color(0xFF0F2027), Color(0xFF203A43), Color(0xFF2C5364)))
            ),
        contentAlignment = Alignment.Center
    ) {
        if (item.previewUrl.isNotBlank()) {
            AsyncImage(
                model = item.previewUrl,
                contentDescription = "媒体预览",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (item.type == MediaType.VIDEO || item.type == MediaType.GIF) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        val dims = selectedVariant?.dimensionsText?.ifBlank { item.dimensionsText } ?: item.dimensionsText
        if (dims.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Text(
                    text = if (item.type == MediaType.PHOTO) "原图 $dims" else dims,
                    color = Color.White,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }
        if (item.durationFormatted.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
            ) {
                Text(
                    text = item.durationFormatted,
                    color = Color.White,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }
    }

    // Quality selector for videos
    if (item.variants.size > 1) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "选择视频画质 (MP4)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item.variants.forEachIndexed { idx, variant ->
                    val selected = idx == selectedIdx
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) XBlue.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) XBlue else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier.clickable { onSelectVariant(item.id, idx) }
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(
                                text = variant.label,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) XBlue else MaterialTheme.colorScheme.onSurface
                            )
                            val sub = variant.bitrateText.ifBlank { variant.dimensionsText }
                            if (sub.isNotBlank()) {
                                Text(
                                    text = sub,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Download & Share CTA row
    when {
        progress > 0f && progress < 1f -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "正在下载...",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = XBlue
                )
            }
        }
        savedRecord != null -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenDownloads,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, greenColor.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = greenColor.copy(alpha = 0.12f),
                        contentColor = greenColor
                    )
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("已存相册", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
                Button(
                    onClick = { MediaShareHelper.shareMedia(context, savedRecord) },
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = XBlue)
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("立即分享", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        }
        else -> {
            val actionLabel = when (item.type) {
                MediaType.VIDEO -> "下载视频 (${selectedVariant?.label ?: "MP4"})"
                MediaType.GIF -> "下载动图 (GIF MP4)"
                MediaType.PHOTO -> "下载无损原图"
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onDownloadItem(item, false) },
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = XBlue)
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(actionLabel, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = { onDownloadItem(item, true) },
                    modifier = Modifier.height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    contentPadding = PaddingValues(horizontal = 14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = "下载并分享",
                        tint = XBlue,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("分享", color = XBlue, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun MultiMediaSection(
    items: List<MediaItem>,
    state: MainUiState,
    greenColor: Color,
    onDownloadItem: (MediaItem, Boolean) -> Unit,
    onDownloadAll: (Boolean) -> Unit,
    downloadKeyProvider: (String, Int) -> String
) {
    val context = LocalContext.current
    val rows = items.chunked(2)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { item ->
                    val selectedIdx = state.selectedVariantIndices[item.id] ?: 0
                    val key = downloadKeyProvider(item.id, selectedIdx)
                    val progress = state.downloadProgress[key] ?: 0f
                    val savedRecord = state.savedMediaRecords[key]

                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(116.dp)
                                    .background(Color(0xFF1F2937))
                            ) {
                                if (item.previewUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = item.previewUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color.Black.copy(alpha = 0.65f),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp)
                                ) {
                                    Text(
                                        text = when (item.type) {
                                            MediaType.PHOTO -> "原图"
                                            MediaType.GIF -> "GIF"
                                            MediaType.VIDEO -> "视频"
                                        },
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when (item.type) {
                                        MediaType.PHOTO -> "无损图"
                                        MediaType.GIF -> "动图 MP4"
                                        MediaType.VIDEO -> "高清 MP4"
                                    },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (savedRecord != null) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = XBlue.copy(alpha = 0.14f),
                                            modifier = Modifier.clickable {
                                                MediaShareHelper.shareMedia(context, savedRecord)
                                            }
                                        ) {
                                            Text(
                                                text = "分享",
                                                color = XBlue,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (savedRecord != null) greenColor.copy(alpha = 0.16f) else XBlue.copy(alpha = 0.14f),
                                        modifier = Modifier.clickable {
                                            if (savedRecord == null) onDownloadItem(item, false)
                                        }
                                    ) {
                                        Text(
                                            text = when {
                                                savedRecord != null -> "已存"
                                                progress > 0f && progress < 1f -> "${(progress * 100).toInt()}%"
                                                else -> "下载"
                                            },
                                            color = if (savedRecord != null) greenColor else XBlue,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        // Batch download & share buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { onDownloadAll(false) },
                enabled = !state.isBatchDownloading,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = XBlue)
            ) {
                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = state.batchProgressText ?: "一键保存全部 ${items.size} 项",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
            }
            OutlinedButton(
                onClick = { onDownloadAll(true) },
                enabled = !state.isBatchDownloading,
                modifier = Modifier.height(44.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                contentPadding = PaddingValues(horizontal = 14.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = "全部保存并分享",
                    tint = XBlue,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("分享", color = XBlue, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadsTabContent(
    state: MainUiState,
    isDarkTheme: Boolean,
    onFilterSelected: (HistoryFilter) -> Unit,
    onShareRecord: (DownloadedRecord) -> Unit,
    onOpenRecord: (DownloadedRecord) -> Unit,
    onDeleteRecord: (DownloadedRecord) -> Unit
) {
    val filtered = remember(state.history, state.historyFilter) {
        state.history.filter { record ->
            when (state.historyFilter) {
                HistoryFilter.ALL -> true
                HistoryFilter.VIDEO -> record.type == MediaType.VIDEO
                HistoryFilter.PHOTO -> record.type == MediaType.PHOTO
                HistoryFilter.GIF -> record.type == MediaType.GIF
            }
        }
    }
    val greenColor = if (isDarkTheme) XGreen else XGreenLight
    val amberColor = if (isDarkTheme) XAmber else XAmberLight

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HistoryFilter.entries.forEach { filter ->
                FilterChip(
                    selected = state.historyFilter == filter,
                    onClick = { onFilterSelected(filter) },
                    label = { Text(filter.label, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = XBlue.copy(alpha = 0.16f),
                        selectedLabelColor = XBlue
                    )
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "暂无已下载记录，去首页粘贴推文链接试试吧",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { record ->
                    val (icon, tint) = when (record.type) {
                        MediaType.VIDEO -> Icons.Outlined.Movie to XBlue
                        MediaType.GIF -> Icons.Outlined.GifBox to amberColor
                        MediaType.PHOTO -> Icons.Outlined.Image to greenColor
                    }
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(tint.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(icon, contentDescription = null, tint = tint)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = record.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${record.authorHandle} · ${formatSize(record.fileSizeBytes)} · ${formatTime(record.timestampMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = record.relativeFolder,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteRecord(record) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "删除记录",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onShareRecord(record) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = XBlue.copy(alpha = 0.14f),
                                        contentColor = XBlue
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("分享", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                                OutlinedButton(
                                    onClick = { onOpenRecord(record) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("打开", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun readClipboardText(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = cm.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}

private fun formatSize(bytes: Long): String {
    if (bytes <= 0L) return "未知大小"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
        else -> "$bytes B"
    }
}

private fun formatTime(timestampMillis: Long): String {
    val sdf = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
    return sdf.format(Date(timestampMillis))
}
