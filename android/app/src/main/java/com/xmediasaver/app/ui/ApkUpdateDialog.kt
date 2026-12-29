package com.xmediasaver.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xmediasaver.app.BuildConfig
import com.xmediasaver.app.update.ApkUpdateState
import com.xmediasaver.app.update.ApkUpdater
import kotlinx.coroutines.launch

@Composable
fun ApkUpdateDialog(updater: ApkUpdater) {
    val state by updater.state.collectAsStateWithLifecycle()
    if (!state.showPrompt) return

    val availableVersion = state.availableVersion
    AlertDialog(
        onDismissRequest = updater::dismissPrompt,
        title = {
            Text(
                if (availableVersion != null) "Plume $availableVersion 可更新"
                else "检查应用更新"
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "当前版本：v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                UpdateStatus(state)
                if (availableVersion == null) {
                    OutlinedButton(
                        onClick = { updater.check(automatic = false) },
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (state.checking) "正在检查…" else "重新检查更新")
                    }
                }
            }
        },
        confirmButton = {
            if (availableVersion != null) {
                UpdateActionButton(updater = updater, state = state)
            } else {
                TextButton(onClick = updater::dismissPrompt) { Text("确定") }
            }
        },
        dismissButton = {
            if (availableVersion != null) {
                TextButton(onClick = updater::dismissPrompt) { Text("稍后") }
            }
        }
    )
}

@Composable
private fun UpdateStatus(state: ApkUpdateState) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.hasUpdate && !state.ready && state.progress == null && state.error == null) {
            Text(
                text = "下载并校验签名与 SHA-256 后，在 Android 安装界面确认即可覆盖升级。",
                style = MaterialTheme.typography.bodySmall
            )
        }
        state.progress?.let { percent ->
            LinearProgressIndicator(
                progress = { percent / 100f },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = if (percent < 100) "正在下载 $percent%" else "正在校验更新包…",
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (state.ready && !state.verifyingForInstall) {
            Text(
                text = "已下载并校验通过，点击「安装更新」由 Android 确认。",
                style = MaterialTheme.typography.bodySmall
            )
        }
        state.status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        state.error?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun UpdateActionButton(
    updater: ApkUpdater,
    state: ApkUpdateState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun install() {
        scope.launch {
            val intent = updater.prepareInstall() ?: return@launch
            try {
                context.startActivity(intent)
                updater.dismissPrompt()
            } catch (_: Exception) {
                updater.installFailed()
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (updater.installerAllowed()) install()
    }

    Button(
        onClick = {
            if (!state.ready) {
                updater.download()
            } else if (updater.installerAllowed()) {
                install()
            } else {
                try {
                    permission.launch(
                        Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.fromParts("package", context.packageName, null)
                        )
                    )
                } catch (_: Exception) {
                    updater.installFailed()
                }
            }
        },
        enabled = !state.busy,
        modifier = modifier
    ) {
        Text(
            when {
                state.verifyingForInstall -> "正在校验…"
                state.progress != null -> "正在更新…"
                state.ready -> "安装更新"
                else -> "下载更新"
            }
        )
    }
}
