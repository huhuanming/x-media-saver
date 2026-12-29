package com.xmediasaver.app.update

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.xmediasaver.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

data class ApkUpdateState(
    val checking: Boolean = false,
    val availableVersion: String? = null,
    val progress: Int? = null,
    val ready: Boolean = false,
    val verifyingForInstall: Boolean = false,
    val showPrompt: Boolean = false,
    val status: String? = null,
    val error: String? = null,
) {
    val busy: Boolean get() = checking || progress != null || verifyingForInstall
    val hasUpdate: Boolean get() = availableVersion != null
}

class ApkUpdater(context: Context) {
    private val packages = ApkUpdatePackage(context.applicationContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(ApkUpdateState())
    val state = mutableState.asStateFlow()

    private var availableRelease: ApkUpdateResult.Available? = null
    private var nextAutomaticCheck = 0L
    private var promptedVersion: String? = null

    fun check(automatic: Boolean = false) {
        val before = state.value
        if (before.busy || (automatic && SystemClock.elapsedRealtime() < nextAutomaticCheck)) return
        nextAutomaticCheck = SystemClock.elapsedRealtime() + TimeUnit.MINUTES.toMillis(15)
        mutableState.update { it.copy(checking = true, status = null, error = null) }
        scope.launch {
            try {
                val result = GitHubApkUpdates.check(BuildConfig.VERSION_NAME)
                nextAutomaticCheck = SystemClock.elapsedRealtime() + TimeUnit.HOURS.toMillis(6)
                when (result) {
                    is ApkUpdateResult.Available -> {
                        availableRelease = result
                        val announce = automatic && promptedVersion != result.version
                        if (announce) promptedVersion = result.version
                        val ready = packages.findVerified(result) != null
                        mutableState.update {
                            it.copy(
                                availableVersion = result.version,
                                ready = ready,
                                showPrompt = announce || it.showPrompt
                            )
                        }
                    }
                    ApkUpdateResult.UpToDate -> {
                        availableRelease = null
                        packages.clearDownloaded()
                        mutableState.value = ApkUpdateState(status = if (automatic) null else "当前已是最新版本")
                    }
                    ApkUpdateResult.NoApk -> {
                        availableRelease = null
                        mutableState.value = ApkUpdateState(status = if (automatic) null else "最新版本暂时没有可验证的 APK")
                    }
                }
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                if (!automatic) {
                    mutableState.update { it.copy(error = "无法检查更新，请确认可以访问 GitHub 后重试。") }
                }
            } finally {
                mutableState.update { it.copy(checking = false) }
            }
        }
    }

    fun openPrompt() {
        mutableState.update { it.copy(showPrompt = true) }
    }

    fun dismissPrompt() {
        mutableState.update { it.copy(showPrompt = false) }
    }

    fun download() {
        val current = state.value
        val available = availableRelease ?: return
        if (current.busy || current.ready) return
        mutableState.update { it.copy(progress = 0, error = null) }
        scope.launch {
            try {
                packages.download(available) { percent ->
                    mutableState.update { it.copy(progress = percent) }
                }
                mutableState.update { it.copy(ready = true) }
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                val error = when (failure) {
                    is ApkSignerMismatchException -> "当前安装包的签名与正式版不同，无法覆盖安装。"
                    is ApkIntegrityException -> "更新包校验失败，请重新下载。"
                    else -> "下载失败，请检查网络或剩余空间后重试。"
                }
                mutableState.update { it.copy(error = error) }
            } finally {
                mutableState.update { it.copy(progress = null) }
            }
        }
    }

    fun installerAllowed(): Boolean = packages.installerAllowed()

    suspend fun prepareInstall(): Intent? {
        val current = state.value
        val update = availableRelease ?: return null
        if (current.busy || !current.ready) return null
        mutableState.update { it.copy(verifyingForInstall = true, error = null) }
        return try {
            packages.installerIntent(update)
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            mutableState.update { it.copy(ready = false, error = "更新包无法验证，请重新下载。") }
            null
        } finally {
            mutableState.update { it.copy(verifyingForInstall = false) }
        }
    }

    fun installFailed() {
        mutableState.update { it.copy(error = "无法打开 Android 安装界面，请检查是否允许 Plume 安装应用。") }
    }
}
