import AppKit
import PlumeCore
import ServiceManagement
import SwiftUI

enum MacTab: String, CaseIterable {
    case home = "解析下载"
    case downloads = "已下载"
}

enum MacHistoryFilter: String, CaseIterable {
    case all = "全部"
    case video = "视频"
    case photo = "图片"
    case gif = "动图"

    func matches(_ type: MediaType) -> Bool {
        switch self {
        case .all: return true
        case .video: return type == .video
        case .photo: return type == .photo
        case .gif: return type == .gif
        }
    }
}

@MainActor
final class PlumeViewModel: ObservableObject {
    @Published var selectedTab: MacTab = .home
    @Published var urlInput: String = ""
    @Published var detectedClipboardLink: String? = nil
    @Published var isParsing: Bool = false
    @Published var parseError: String? = nil
    @Published var parsedTweet: ParsedTweet? = nil
    @Published var selectedVariantIndices: [String: Int] = [:]
    @Published var downloadProgress: [String: Double] = [:]
    @Published var savedRecordsByKey: [String: DownloadedRecord] = [:]
    @Published var isBatchDownloading: Bool = false
    @Published var batchProgressText: String? = nil
    @Published var history: [DownloadedRecord] = []
    @Published var historyFilter: MacHistoryFilter = .all
    @Published var toastMessage: String? = nil
    @Published var downloadDirectory: URL
    @Published var availableUpdate: (version: String, downloadUrl: String, releaseUrl: String)? = nil
    @Published var isCheckingUpdate: Bool = false
    @Published var launchAtLogin: Bool = false

    private let resolver = TweetMediaResolver()
    private let downloader = MediaDownloader()
    private let historyStore = DownloadHistoryStore()
    private var lastAutoDetectedClipboard: String?
    private var lastUpdateCheck: Date?
    private var toastTask: Task<Void, Never>?

    private static let downloadDirKey = "plume_mac_download_dir"

    var appVersion: String {
        Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "1.1.0"
    }

    init() {
        if let savedPath = UserDefaults.standard.string(forKey: Self.downloadDirKey), !savedPath.isEmpty {
            self.downloadDirectory = URL(fileURLWithPath: savedPath, isDirectory: true)
        } else {
            self.downloadDirectory = MediaDownloader.defaultDownloadDirectory
        }
        self.history = historyStore.load()
        self.launchAtLogin = SMAppService.mainApp.status == .enabled
    }

    func onPopoverAppear() {
        refreshClipboardSuggestion()
        checkForUpdates(automatic: true)
    }

    func refreshClipboardSuggestion() {
        guard let raw = NSPasteboard.general.string(forType: .string)?.trimmingCharacters(in: .whitespacesAndNewlines),
              !raw.isEmpty,
              TweetUrlParser.parse(raw) != nil else {
            detectedClipboardLink = nil
            return
        }
        if raw != urlInput.trimmingCharacters(in: .whitespacesAndNewlines) && raw != lastAutoDetectedClipboard {
            detectedClipboardLink = raw
        } else {
            detectedClipboardLink = nil
        }
    }

    func useDetectedClipboardLink() {
        guard let link = detectedClipboardLink else { return }
        lastAutoDetectedClipboard = link
        detectedClipboardLink = nil
        urlInput = link
        parseTweet(link)
    }

    func pasteAndParse() {
        guard let raw = NSPasteboard.general.string(forType: .string)?.trimmingCharacters(in: .whitespacesAndNewlines),
              !raw.isEmpty else {
            showToast("剪贴板为空")
            return
        }
        lastAutoDetectedClipboard = raw
        detectedClipboardLink = nil
        urlInput = raw
        parseTweet(raw)
    }

    func clearInput() {
        urlInput = ""
        parseError = nil
        parsedTweet = nil
        selectedVariantIndices = [:]
        downloadProgress = [:]
        savedRecordsByKey = [:]
    }

    func parseTweet(_ overrideInput: String? = nil) {
        let input = (overrideInput ?? urlInput).trimmingCharacters(in: .whitespacesAndNewlines)
        guard !input.isEmpty else {
            parseError = "请先粘贴 X / Twitter 推文链接"
            return
        }
        urlInput = input
        isParsing = true
        parseError = nil
        parsedTweet = nil
        selectedVariantIndices = [:]
        downloadProgress = [:]
        savedRecordsByKey = [:]

        Task {
            do {
                let tweet = try await resolver.resolve(input)
                self.isParsing = false
                self.parsedTweet = tweet
                self.showToast("解析成功 (\(tweet.sourceProvider))，共 \(tweet.mediaItems.count) 项媒体")
            } catch {
                self.isParsing = false
                self.parseError = error.localizedDescription
            }
        }
    }

    func downloadKey(mediaId: String, variantIdx: Int) -> String {
        "\(mediaId)_v\(variantIdx)"
    }

    func selectVariant(mediaId: String, index: Int) {
        selectedVariantIndices[mediaId] = index
    }

    func downloadItem(_ item: MediaItem, revealAfter: Bool = false) {
        guard let tweet = parsedTweet else { return }
        let variantIdx = selectedVariantIndices[item.id] ?? 0
        let variant = item.variants.indices.contains(variantIdx) ? item.variants[variantIdx] : nil
        let key = downloadKey(mediaId: item.id, variantIdx: variantIdx)

        if let existing = savedRecordsByKey[key], existing.fileExists {
            if revealAfter {
                revealInFinder(existing)
            }
            return
        }
        if let prog = downloadProgress[key], prog > 0, prog < 1 { return }

        downloadProgress[key] = 0.02
        let dest = downloadDirectory

        Task { [weak self] in
            guard let self else { return }
            do {
                let record = try await downloader.download(
                    tweet: tweet,
                    item: item,
                    selectedVariant: variant,
                    destinationDirectory: dest
                ) { [weak self] progress in
                    Task { @MainActor in
                        self?.downloadProgress[key] = progress
                    }
                }
                self.downloadProgress[key] = 1.0
                self.savedRecordsByKey[key] = record
                self.appendRecord(record)
                self.showToast("已保存到 \(dest.lastPathComponent)")
                if revealAfter {
                    self.revealInFinder(record)
                }
            } catch {
                self.downloadProgress.removeValue(forKey: key)
                self.showToast("下载失败：\(error.localizedDescription)")
            }
        }
    }

    func downloadAll() {
        guard let tweet = parsedTweet, !isBatchDownloading else { return }
        isBatchDownloading = true
        batchProgressText = "准备保存 0/\(tweet.mediaItems.count)..."
        let dest = downloadDirectory

        Task { [weak self] in
            guard let self else { return }
            var savedCount = 0
            var failedCount = 0

            for (idx, item) in tweet.mediaItems.enumerated() {
                let variantIdx = selectedVariantIndices[item.id] ?? 0
                let variant = item.variants.indices.contains(variantIdx) ? item.variants[variantIdx] : nil
                let key = downloadKey(mediaId: item.id, variantIdx: variantIdx)

                if let existing = savedRecordsByKey[key], existing.fileExists {
                    savedCount += 1
                    continue
                }

                batchProgressText = "正在保存 \(idx + 1)/\(tweet.mediaItems.count)..."
                downloadProgress[key] = 0.05

                do {
                    let record = try await downloader.download(
                        tweet: tweet,
                        item: item,
                        selectedVariant: variant,
                        destinationDirectory: dest
                    ) { [weak self] progress in
                        Task { @MainActor in
                            self?.downloadProgress[key] = progress
                        }
                    }
                    downloadProgress[key] = 1.0
                    savedRecordsByKey[key] = record
                    appendRecord(record)
                    savedCount += 1
                } catch {
                    downloadProgress.removeValue(forKey: key)
                    failedCount += 1
                }
            }

            isBatchDownloading = false
            batchProgressText = nil
            if savedCount == 0 {
                showToast("批量保存失败，请检查网络")
            } else if failedCount > 0 {
                showToast("已保存 \(savedCount) 项（\(failedCount) 项失败）")
            } else {
                showToast("已全部保存 \(savedCount) 项到 \(dest.lastPathComponent)")
            }
        }
    }

    func copyDirectLink(_ url: String) {
        NSPasteboard.general.clearContents()
        NSPasteboard.general.setString(url, forType: .string)
        showToast("已复制媒体直链")
    }

    func openRecord(_ record: DownloadedRecord) {
        guard record.fileExists else {
            showToast("本地文件已被移动或删除")
            return
        }
        NSWorkspace.shared.open(record.fileURL)
    }

    func revealInFinder(_ record: DownloadedRecord) {
        guard record.fileExists else {
            showToast("本地文件已被移动或删除")
            return
        }
        NSWorkspace.shared.activateFileViewerSelecting([record.fileURL])
    }

    func openDownloadFolder() {
        try? FileManager.default.createDirectory(at: downloadDirectory, withIntermediateDirectories: true)
        NSWorkspace.shared.open(downloadDirectory)
    }

    func chooseDownloadFolder() {
        let panel = NSOpenPanel()
        panel.canChooseFiles = false
        panel.canChooseDirectories = true
        panel.canCreateDirectories = true
        panel.allowsMultipleSelection = false
        panel.prompt = "选择保存目录"
        panel.directoryURL = downloadDirectory

        NSApp.activate(ignoringOtherApps: true)
        if panel.runModal() == .OK, let url = panel.url {
            downloadDirectory = url
            UserDefaults.standard.set(url.path, forKey: Self.downloadDirKey)
            showToast("保存目录已更改为 \(url.lastPathComponent)")
        }
    }

    func removeHistoryItem(_ id: String) {
        history.removeAll { $0.id == id }
        historyStore.save(history)
    }

    func toggleLaunchAtLogin() {
        do {
            if launchAtLogin {
                try SMAppService.mainApp.unregister()
                launchAtLogin = false
                showToast("已关闭开机自启")
            } else {
                try SMAppService.mainApp.register()
                launchAtLogin = true
                showToast("已开启开机自启")
            }
        } catch {
            showToast("开机自启设置需要从 /Applications 启动 Plume")
        }
    }

    func checkForUpdates(automatic: Bool) {
        if isCheckingUpdate { return }
        if automatic, let last = lastUpdateCheck, Date().timeIntervalSince(last) < 6 * 3600 {
            return
        }
        isCheckingUpdate = true
        lastUpdateCheck = Date()

        Task {
            defer { self.isCheckingUpdate = false }
            do {
                let result = try await GitHubMacUpdates.check(installedVersion: appVersion)
                switch result {
                case .available(let version, let downloadUrl, let releaseUrl, _):
                    self.availableUpdate = (version, downloadUrl, releaseUrl)
                    if !automatic {
                        self.showToast("发现新版本 Plume v\(version)")
                    }
                case .upToDate:
                    self.availableUpdate = nil
                    if !automatic { self.showToast("当前已是最新版本 (v\(appVersion))") }
                case .noDmg:
                    if !automatic { self.showToast("暂无新的 macOS 安装包") }
                }
            } catch {
                if !automatic {
                    self.showToast("检查更新失败，请确认可访问 GitHub")
                }
            }
        }
    }

    func openUpdateDownload() {
        guard let update = availableUpdate, let url = URL(string: update.downloadUrl) else { return }
        NSWorkspace.shared.open(url)
    }

    func showToast(_ message: String) {
        toastMessage = message
        toastTask?.cancel()
        toastTask = Task {
            try? await Task.sleep(nanoseconds: 2_600_000_000)
            if !Task.isCancelled {
                self.toastMessage = nil
            }
        }
    }

    private func appendRecord(_ record: DownloadedRecord) {
        history.insert(record, at: 0)
        historyStore.save(history)
    }
}
