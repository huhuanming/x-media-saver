import AppKit
import PlumeCore
import SwiftUI

struct MenuBarContentView: View {
    @ObservedObject var viewModel: PlumeViewModel
    @FocusState private var isUrlFocused: Bool

    private let accentBlue = Color(red: 0.114, green: 0.608, blue: 0.941) // #1D9BF0

    var body: some View {
        VStack(spacing: 0) {
            headerBar
            Divider()

            tabSwitcher
                .padding(.horizontal, 14)
                .padding(.top, 10)
                .padding(.bottom, 6)

            Group {
                if viewModel.selectedTab == .home {
                    homeContent
                } else {
                    downloadsContent
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)

            if let toast = viewModel.toastMessage {
                toastBanner(toast)
                    .padding(.horizontal, 14)
                    .padding(.bottom, 8)
                    .transition(.opacity)
            }

            Divider()
            footerBar
        }
        .background(Color(nsColor: .windowBackgroundColor))
        .onAppear {
            viewModel.onPopoverAppear()
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.1) {
                isUrlFocused = true
            }
        }
    }

    // MARK: - Header

    private var headerBar: some View {
        HStack(spacing: 10) {
            if let logo = loadAppLogo() {
                Image(nsImage: logo)
                    .resizable()
                    .scaledToFill()
                    .frame(width: 30, height: 30)
                    .clipShape(RoundedRectangle(cornerRadius: 7, style: .continuous))
            } else {
                RoundedRectangle(cornerRadius: 7, style: .continuous)
                    .fill(accentBlue)
                    .frame(width: 30, height: 30)
                    .overlay(
                        Image(systemName: "arrow.down")
                            .font(.system(size: 14, weight: .bold))
                            .foregroundStyle(.white)
                    )
            }

            VStack(alignment: .leading, spacing: 1) {
                HStack(spacing: 6) {
                    Text("Plume")
                        .font(.system(size: 14, weight: .bold))
                    Text("v\(viewModel.appVersion)")
                        .font(.system(size: 10, weight: .medium))
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, 5)
                        .padding(.vertical, 1)
                        .background(Color.secondary.opacity(0.14), in: Capsule())
                }
                Text("X 视频 · 高清原图 · 动图")
                    .font(.system(size: 11))
                    .foregroundStyle(.secondary)
            }

            Spacer()

            if let update = viewModel.availableUpdate {
                Button {
                    viewModel.openUpdateDownload()
                } label: {
                    Label("v\(update.version)", systemImage: "arrow.down.circle.fill")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(accentBlue, in: Capsule())
                }
                .buttonStyle(.plain)
                .help("下载 Plume v\(update.version)")
            } else {
                Button {
                    viewModel.checkForUpdates(automatic: false)
                } label: {
                    Image(systemName: viewModel.isCheckingUpdate ? "arrow.triangle.2.circlepath" : "arrow.down.circle")
                        .font(.system(size: 14))
                        .foregroundStyle(.secondary)
                }
                .buttonStyle(.plain)
                .help("检查更新")
            }

            Button {
                viewModel.openDownloadFolder()
            } label: {
                Image(systemName: "folder")
                    .font(.system(size: 14))
                    .foregroundStyle(.secondary)
            }
            .buttonStyle(.plain)
            .help("打开保存目录 (\(viewModel.downloadDirectory.path))")

            Button {
                NSApplication.shared.terminate(nil)
            } label: {
                Image(systemName: "power")
                    .font(.system(size: 13))
                    .foregroundStyle(.secondary)
            }
            .buttonStyle(.plain)
            .help("退出 Plume")
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
    }

    // MARK: - Tabs

    private var tabSwitcher: some View {
        HStack(spacing: 6) {
            ForEach(MacTab.allCases, id: \.self) { tab in
                let active = viewModel.selectedTab == tab
                Button {
                    viewModel.selectedTab = tab
                } label: {
                    HStack(spacing: 5) {
                        Image(systemName: tab == .home ? "link" : "arrow.down.doc")
                            .font(.system(size: 11, weight: .semibold))
                        Text(tab == .downloads ? "\(tab.rawValue) (\(viewModel.history.count))" : tab.rawValue)
                            .font(.system(size: 12, weight: .semibold))
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 6)
                    .foregroundStyle(active ? accentBlue : .secondary)
                    .background(
                        RoundedRectangle(cornerRadius: 8, style: .continuous)
                            .fill(active ? accentBlue.opacity(0.14) : Color.secondary.opacity(0.08))
                    )
                }
                .buttonStyle(.plain)
            }
        }
    }

    // MARK: - Home Tab

    private var homeContent: some View {
        ScrollView {
            VStack(spacing: 12) {
                if let detected = viewModel.detectedClipboardLink {
                    Button {
                        viewModel.useDetectedClipboardLink()
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: "doc.on.clipboard.fill")
                                .foregroundStyle(accentBlue)
                            VStack(alignment: .leading, spacing: 1) {
                                Text("检测到剪贴板推文链接 · 点击直接解析")
                                    .font(.system(size: 11, weight: .semibold))
                                    .foregroundStyle(accentBlue)
                                Text(detected)
                                    .font(.system(size: 10))
                                    .foregroundStyle(.secondary)
                                    .lineLimit(1)
                                    .truncationMode(.middle)
                            }
                            Spacer()
                            Image(systemName: "chevron.right")
                                .font(.system(size: 11, weight: .semibold))
                                .foregroundStyle(accentBlue)
                        }
                        .padding(10)
                        .background(
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .fill(accentBlue.opacity(0.10))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                                        .stroke(accentBlue.opacity(0.35), lineWidth: 1)
                                )
                        )
                    }
                    .buttonStyle(.plain)
                }

                // Link Input Card
                VStack(alignment: .leading, spacing: 8) {
                    HStack {
                        Text("推文链接")
                            .font(.system(size: 12, weight: .semibold))
                        Spacer()
                        Button {
                            viewModel.pasteAndParse()
                        } label: {
                            Label("粘贴并解析", systemImage: "doc.on.clipboard")
                                .font(.system(size: 11, weight: .semibold))
                                .foregroundStyle(accentBlue)
                        }
                        .buttonStyle(.plain)
                    }

                    HStack(spacing: 6) {
                        TextField("粘贴 x.com / twitter.com / t.co 链接...", text: $viewModel.urlInput)
                            .textFieldStyle(.plain)
                            .font(.system(size: 12))
                            .focused($isUrlFocused)
                            .onSubmit {
                                viewModel.parseTweet()
                            }

                        if !viewModel.urlInput.isEmpty {
                            Button {
                                viewModel.clearInput()
                            } label: {
                                Image(systemName: "xmark.circle.fill")
                                    .font(.system(size: 13))
                                    .foregroundStyle(.secondary)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 8)
                    .background(
                        RoundedRectangle(cornerRadius: 9, style: .continuous)
                            .fill(Color(nsColor: .controlBackgroundColor))
                            .overlay(
                                RoundedRectangle(cornerRadius: 9, style: .continuous)
                                    .stroke(Color.secondary.opacity(0.22), lineWidth: 1)
                            )
                    )

                    Button {
                        viewModel.parseTweet()
                    } label: {
                        HStack(spacing: 6) {
                            if viewModel.isParsing {
                                ProgressView()
                                    .controlSize(.small)
                                    .tint(.white)
                                Text("正在解析媒体...")
                            } else {
                                Image(systemName: "sparkles")
                                Text("解析推文媒体")
                            }
                        }
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(accentBlue, in: RoundedRectangle(cornerRadius: 9, style: .continuous))
                    }
                    .buttonStyle(.plain)
                    .disabled(viewModel.isParsing)
                }
                .padding(12)
                .background(cardBackground)

                if viewModel.isParsing {
                    VStack(spacing: 10) {
                        ProgressView()
                        Text("正在提取视频 / 原图 / 动图直链...")
                            .font(.system(size: 12))
                            .foregroundStyle(.secondary)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(24)
                    .background(cardBackground)
                } else if let error = viewModel.parseError {
                    VStack(alignment: .leading, spacing: 8) {
                        Label("解析未成功", systemImage: "exclamationmark.triangle.fill")
                            .font(.system(size: 12, weight: .bold))
                            .foregroundStyle(.red)
                        Text(error)
                            .font(.system(size: 11))
                            .foregroundStyle(.secondary)
                            .fixedSize(horizontal: false, vertical: true)
                        Button("重试解析") {
                            viewModel.parseTweet()
                        }
                        .font(.system(size: 11, weight: .semibold))
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(12)
                    .background(
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .fill(Color.red.opacity(0.08))
                            .overlay(
                                RoundedRectangle(cornerRadius: 12, style: .continuous)
                                    .stroke(Color.red.opacity(0.25), lineWidth: 1)
                            )
                    )
                } else if let tweet = viewModel.parsedTweet {
                    parsedTweetCard(tweet)
                } else {
                    emptyHintCard
                }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 8)
        }
    }

    private var emptyHintCard: some View {
        VStack(spacing: 10) {
            Image(systemName: "arrow.down.circle.fill")
                .font(.system(size: 28))
                .foregroundStyle(accentBlue)
            Text("粘贴链接即可高速保存")
                .font(.system(size: 13, weight: .bold))
            Text("复制 X / Twitter 链接后点击状态栏图标，即可下载 1080p 高清视频、无损原图和动图 (GIF)，自动保存到本地文件夹。")
                .font(.system(size: 11))
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: .infinity)
        .padding(18)
        .background(cardBackground)
    }

    private func parsedTweetCard(_ tweet: ParsedTweet) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            // Author row
            HStack(spacing: 8) {
                if let avatarUrl = tweet.authorAvatarUrl, let url = URL(string: avatarUrl) {
                    AsyncImage(url: url) { image in
                        image.resizable().scaledToFill()
                    } placeholder: {
                        Circle().fill(Color.secondary.opacity(0.2))
                    }
                    .frame(width: 32, height: 32)
                    .clipShape(Circle())
                } else {
                    Circle()
                        .fill(accentBlue)
                        .frame(width: 32, height: 32)
                        .overlay(
                            Text(String(tweet.authorName.prefix(1)).uppercased())
                                .font(.system(size: 13, weight: .bold))
                                .foregroundStyle(.white)
                        )
                }

                VStack(alignment: .leading, spacing: 1) {
                    HStack(spacing: 4) {
                        Text(tweet.authorName)
                            .font(.system(size: 12, weight: .bold))
                            .lineLimit(1)
                        if !tweet.authorHandle.isEmpty {
                            Text(tweet.authorHandle)
                                .font(.system(size: 11))
                                .foregroundStyle(.secondary)
                                .lineLimit(1)
                        }
                    }
                    Text("解析源: \(tweet.sourceProvider)\(tweet.isFromQuotedTweet ? " · 引用推文" : "")")
                        .font(.system(size: 10))
                        .foregroundStyle(.secondary)
                }

                Spacer()

                if let first = tweet.mediaItems.first {
                    let idx = viewModel.selectedVariantIndices[first.id] ?? 0
                    let link = first.variants.indices.contains(idx) ? first.variants[idx].url : first.downloadUrl
                    Button {
                        viewModel.copyDirectLink(link)
                    } label: {
                        Image(systemName: "link")
                            .font(.system(size: 11, weight: .semibold))
                            .foregroundStyle(accentBlue)
                            .padding(6)
                            .background(accentBlue.opacity(0.12), in: RoundedRectangle(cornerRadius: 7))
                    }
                    .buttonStyle(.plain)
                    .help("复制直链")
                }

                let badgeText: String = {
                    if tweet.mediaItems.count > 1 { return "\(tweet.mediaItems.count) 项" }
                    switch tweet.mediaItems.first?.type {
                    case .video: return "VIDEO"
                    case .gif: return "GIF"
                    default: return "PHOTO"
                    }
                }()
                Text(badgeText)
                    .font(.system(size: 10, weight: .bold))
                    .foregroundStyle(accentBlue)
                    .padding(.horizontal, 7)
                    .padding(.vertical, 3)
                    .background(accentBlue.opacity(0.14), in: RoundedRectangle(cornerRadius: 6))
            }

            if !tweet.text.isEmpty {
                Text(tweet.text)
                    .font(.system(size: 11.5))
                    .lineLimit(3)
                    .fixedSize(horizontal: false, vertical: true)
            }

            if tweet.mediaItems.count == 1, let item = tweet.mediaItems.first {
                singleMediaSection(item)
            } else {
                multiMediaSection(tweet.mediaItems)
            }
        }
        .padding(12)
        .background(cardBackground)
    }

    private func singleMediaSection(_ item: MediaItem) -> some View {
        let selectedIdx = viewModel.selectedVariantIndices[item.id] ?? 0
        let variant = item.variants.indices.contains(selectedIdx) ? item.variants[selectedIdx] : nil
        let key = viewModel.downloadKey(mediaId: item.id, variantIdx: selectedIdx)
        let progress = viewModel.downloadProgress[key] ?? 0
        let savedRecord = viewModel.savedRecordsByKey[key]

        return VStack(alignment: .leading, spacing: 10) {
            ZStack {
                RoundedRectangle(cornerRadius: 10, style: .continuous)
                    .fill(Color.black.opacity(0.25))
                if let url = URL(string: item.previewUrl), !item.previewUrl.isEmpty {
                    AsyncImage(url: url) { image in
                        image.resizable().scaledToFill()
                    } placeholder: {
                        ProgressView()
                    }
                }
                if item.type == .video || item.type == .gif {
                    Circle()
                        .fill(Color.black.opacity(0.55))
                        .frame(width: 40, height: 40)
                        .overlay(
                            Image(systemName: "play.fill")
                                .font(.system(size: 16))
                                .foregroundStyle(.white)
                                .offset(x: 1)
                        )
                }
            }
            .frame(height: 148)
            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
            .overlay(alignment: .topLeading) {
                let dims = (variant?.dimensionsText.isEmpty == false ? variant!.dimensionsText : item.dimensionsText)
                if !dims.isEmpty {
                    Text(item.type == .photo ? "原图 \(dims)" : dims)
                        .font(.system(size: 10, weight: .medium))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 6)
                        .padding(.vertical, 2)
                        .background(Color.black.opacity(0.65), in: RoundedRectangle(cornerRadius: 5))
                        .padding(6)
                }
            }
            .overlay(alignment: .bottomTrailing) {
                if !item.durationFormatted.isEmpty {
                    Text(item.durationFormatted)
                        .font(.system(size: 10, weight: .medium, design: .monospaced))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 6)
                        .padding(.vertical, 2)
                        .background(Color.black.opacity(0.7), in: RoundedRectangle(cornerRadius: 5))
                        .padding(6)
                }
            }

            // Quality picker
            if item.variants.count > 1 {
                VStack(alignment: .leading, spacing: 6) {
                    Text("选择画质 (MP4)")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundStyle(.secondary)
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            ForEach(Array(item.variants.enumerated()), id: \.offset) { idx, v in
                                let active = idx == selectedIdx
                                Button {
                                    viewModel.selectVariant(mediaId: item.id, index: idx)
                                } label: {
                                    VStack(alignment: .leading, spacing: 1) {
                                        Text(v.label)
                                            .font(.system(size: 11, weight: .bold))
                                            .foregroundStyle(active ? accentBlue : .primary)
                                        let sub = v.bitrateText.isEmpty ? v.dimensionsText : v.bitrateText
                                        if !sub.isEmpty {
                                            Text(sub)
                                                .font(.system(size: 9.5))
                                                .foregroundStyle(.secondary)
                                        }
                                    }
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .background(
                                        RoundedRectangle(cornerRadius: 8, style: .continuous)
                                            .fill(active ? accentBlue.opacity(0.14) : Color.secondary.opacity(0.08))
                                            .overlay(
                                                RoundedRectangle(cornerRadius: 8, style: .continuous)
                                                    .stroke(active ? accentBlue : Color.secondary.opacity(0.2), lineWidth: 1)
                                            )
                                    )
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }
            }

            // Download / Progress / Saved actions
            if progress > 0 && progress < 1 {
                VStack(spacing: 4) {
                    HStack {
                        Text("正在下载...")
                            .font(.system(size: 11, weight: .medium))
                        Spacer()
                        Text("\(Int(progress * 100))%")
                            .font(.system(size: 11, weight: .bold, design: .monospaced))
                    }
                    ProgressView(value: progress)
                        .tint(accentBlue)
                }
            } else if let record = savedRecord {
                HStack(spacing: 8) {
                    Button {
                        viewModel.revealInFinder(record)
                    } label: {
                        Label("在 Finder 中显示", systemImage: "folder")
                            .font(.system(size: 11.5, weight: .semibold))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 8)
                            .foregroundStyle(.green)
                            .background(Color.green.opacity(0.14), in: RoundedRectangle(cornerRadius: 9))
                    }
                    .buttonStyle(.plain)

                    ShareButton(items: [record.fileURL]) {
                        Label("分享", systemImage: "square.and.arrow.up")
                            .font(.system(size: 11.5, weight: .semibold))
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .foregroundStyle(.white)
                            .background(accentBlue, in: RoundedRectangle(cornerRadius: 9))
                    }
                }
            } else {
                let title: String = {
                    switch item.type {
                    case .video: return "下载视频 (\(variant?.label ?? "MP4"))"
                    case .gif: return "下载动图 (GIF MP4)"
                    case .photo: return "下载无损原图"
                    }
                }()
                HStack(spacing: 8) {
                    Button {
                        viewModel.downloadItem(item, revealAfter: false)
                    } label: {
                        Label(title, systemImage: "arrow.down.to.line")
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundStyle(.white)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 8)
                            .background(accentBlue, in: RoundedRectangle(cornerRadius: 9))
                    }
                    .buttonStyle(.plain)

                    Button {
                        viewModel.downloadItem(item, revealAfter: true)
                    } label: {
                        Image(systemName: "folder.badge.plus")
                            .font(.system(size: 13))
                            .foregroundStyle(accentBlue)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 8)
                            .background(accentBlue.opacity(0.14), in: RoundedRectangle(cornerRadius: 9))
                    }
                    .buttonStyle(.plain)
                    .help("下载并在 Finder 中显示")
                }
            }
        }
    }

    private func multiMediaSection(_ items: [MediaItem]) -> some View {
        let columns = [GridItem(.flexible(), spacing: 8), GridItem(.flexible(), spacing: 8)]
        return VStack(spacing: 10) {
            LazyVGrid(columns: columns, spacing: 8) {
                ForEach(items) { item in
                    let idx = viewModel.selectedVariantIndices[item.id] ?? 0
                    let key = viewModel.downloadKey(mediaId: item.id, variantIdx: idx)
                    let progress = viewModel.downloadProgress[key] ?? 0
                    let saved = viewModel.savedRecordsByKey[key]

                    VStack(spacing: 0) {
                        ZStack(alignment: .topLeading) {
                            Rectangle().fill(Color.black.opacity(0.2))
                            if let url = URL(string: item.previewUrl), !item.previewUrl.isEmpty {
                                AsyncImage(url: url) { image in
                                    image.resizable().scaledToFill()
                                } placeholder: {
                                    ProgressView()
                                }
                            }
                            Text(item.type == .photo ? "原图" : (item.type == .gif ? "GIF" : "视频"))
                                .font(.system(size: 9.5, weight: .bold))
                                .foregroundStyle(.white)
                                .padding(.horizontal, 5)
                                .padding(.vertical, 2)
                                .background(Color.black.opacity(0.65), in: RoundedRectangle(cornerRadius: 4))
                                .padding(5)
                        }
                        .frame(height: 86)
                        .clipped()

                        HStack(spacing: 4) {
                            Text(item.type == .photo ? "无损图" : "MP4")
                                .font(.system(size: 10))
                                .foregroundStyle(.secondary)
                            Spacer()
                            if let record = saved {
                                ShareButton(items: [record.fileURL]) {
                                    Image(systemName: "square.and.arrow.up")
                                        .font(.system(size: 10, weight: .semibold))
                                        .foregroundStyle(accentBlue)
                                }
                                Button {
                                    viewModel.revealInFinder(record)
                                } label: {
                                    Text("已存")
                                        .font(.system(size: 10, weight: .semibold))
                                        .foregroundStyle(.green)
                                        .padding(.horizontal, 6)
                                        .padding(.vertical, 2)
                                        .background(Color.green.opacity(0.14), in: RoundedRectangle(cornerRadius: 5))
                                }
                                .buttonStyle(.plain)
                            } else if progress > 0 && progress < 1 {
                                Text("\(Int(progress * 100))%")
                                    .font(.system(size: 10, weight: .bold, design: .monospaced))
                                    .foregroundStyle(accentBlue)
                            } else {
                                Button {
                                    viewModel.downloadItem(item)
                                } label: {
                                    Text("下载")
                                        .font(.system(size: 10, weight: .semibold))
                                        .foregroundStyle(accentBlue)
                                        .padding(.horizontal, 6)
                                        .padding(.vertical, 2)
                                        .background(accentBlue.opacity(0.14), in: RoundedRectangle(cornerRadius: 5))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                        .padding(.horizontal, 7)
                        .padding(.vertical, 5)
                        .background(Color(nsColor: .controlBackgroundColor))
                    }
                    .clipShape(RoundedRectangle(cornerRadius: 9, style: .continuous))
                    .overlay(
                        RoundedRectangle(cornerRadius: 9, style: .continuous)
                            .stroke(Color.secondary.opacity(0.2), lineWidth: 1)
                    )
                }
            }

            Button {
                viewModel.downloadAll()
            } label: {
                Label(viewModel.batchProgressText ?? "一键保存全部 \(items.count) 项", systemImage: "arrow.down.to.line")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 8)
                    .background(accentBlue, in: RoundedRectangle(cornerRadius: 9))
            }
            .buttonStyle(.plain)
            .disabled(viewModel.isBatchDownloading)
        }
    }

    // MARK: - Downloads Tab

    private var downloadsContent: some View {
        let filtered = viewModel.history.filter { viewModel.historyFilter.matches($0.type) }
        return VStack(spacing: 8) {
            HStack(spacing: 6) {
                ForEach(MacHistoryFilter.allCases, id: \.self) { filter in
                    let active = viewModel.historyFilter == filter
                    Button {
                        viewModel.historyFilter = filter
                    } label: {
                        Text(filter.rawValue)
                            .font(.system(size: 11, weight: .semibold))
                            .foregroundStyle(active ? accentBlue : .secondary)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 4)
                            .background(
                                Capsule().fill(active ? accentBlue.opacity(0.15) : Color.secondary.opacity(0.08))
                            )
                    }
                    .buttonStyle(.plain)
                }
                Spacer()
            }
            .padding(.horizontal, 14)

            if filtered.isEmpty {
                VStack(spacing: 8) {
                    Spacer()
                    Image(systemName: "tray")
                        .font(.system(size: 24))
                        .foregroundStyle(.secondary)
                    Text("暂无下载记录")
                        .font(.system(size: 12))
                        .foregroundStyle(.secondary)
                    Spacer()
                }
            } else {
                ScrollView {
                    LazyVStack(spacing: 8) {
                        ForEach(filtered) { record in
                            downloadRow(record)
                        }
                    }
                    .padding(.horizontal, 14)
                    .padding(.bottom, 8)
                }
            }
        }
    }

    private func downloadRow(_ record: DownloadedRecord) -> some View {
        let iconName: String
        let iconColor: Color
        switch record.type {
        case .video:
            iconName = "film"
            iconColor = accentBlue
        case .gif:
            iconName = "sparkles.rectangle.stack"
            iconColor = .orange
        case .photo:
            iconName = "photo"
            iconColor = .green
        }

        return HStack(spacing: 10) {
            RoundedRectangle(cornerRadius: 8, style: .continuous)
                .fill(iconColor.opacity(0.14))
                .frame(width: 34, height: 34)
                .overlay(
                    Image(systemName: iconName)
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(iconColor)
                )

            VStack(alignment: .leading, spacing: 2) {
                Text(record.title)
                    .font(.system(size: 11.5, weight: .semibold))
                    .lineLimit(1)
                Text("\(record.authorHandle) · \(formatSize(record.fileSizeBytes)) · \(formatTime(record.timestampMillis))")
                    .font(.system(size: 10))
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }

            Spacer(minLength: 4)

            HStack(spacing: 6) {
                if record.fileExists {
                    ShareButton(items: [record.fileURL]) {
                        Image(systemName: "square.and.arrow.up")
                            .font(.system(size: 11.5))
                            .foregroundStyle(accentBlue)
                            .padding(5)
                            .background(accentBlue.opacity(0.12), in: RoundedRectangle(cornerRadius: 6))
                    }
                    Button {
                        viewModel.revealInFinder(record)
                    } label: {
                        Image(systemName: "folder")
                            .font(.system(size: 11.5))
                            .foregroundStyle(.secondary)
                            .padding(5)
                            .background(Color.secondary.opacity(0.12), in: RoundedRectangle(cornerRadius: 6))
                    }
                    .buttonStyle(.plain)
                    .help("在 Finder 中显示")

                    Button {
                        viewModel.openRecord(record)
                    } label: {
                        Image(systemName: "arrow.up.right.square")
                            .font(.system(size: 11.5))
                            .foregroundStyle(.secondary)
                            .padding(5)
                            .background(Color.secondary.opacity(0.12), in: RoundedRectangle(cornerRadius: 6))
                    }
                    .buttonStyle(.plain)
                    .help("打开")
                }
                Button {
                    viewModel.removeHistoryItem(record.id)
                } label: {
                    Image(systemName: "trash")
                        .font(.system(size: 11))
                        .foregroundStyle(.secondary)
                }
                .buttonStyle(.plain)
                .help("移除记录")
            }
        }
        .padding(10)
        .background(cardBackground)
    }

    // MARK: - Footer

    private var footerBar: some View {
        HStack(spacing: 8) {
            Button {
                viewModel.chooseDownloadFolder()
            } label: {
                HStack(spacing: 4) {
                    Image(systemName: "folder.fill")
                        .font(.system(size: 10.5))
                    Text("保存至：\(abbreviatePath(viewModel.downloadDirectory.path))")
                        .font(.system(size: 10.5))
                        .lineLimit(1)
                        .truncationMode(.middle)
                }
                .foregroundStyle(.secondary)
            }
            .buttonStyle(.plain)
            .help("点击修改默认下载目录")

            Spacer()

            Button {
                viewModel.toggleLaunchAtLogin()
            } label: {
                HStack(spacing: 3) {
                    Image(systemName: viewModel.launchAtLogin ? "checkmark.circle.fill" : "circle")
                        .font(.system(size: 10.5))
                        .foregroundStyle(viewModel.launchAtLogin ? accentBlue : .secondary)
                    Text("开机自启")
                        .font(.system(size: 10.5))
                        .foregroundStyle(.secondary)
                }
            }
            .buttonStyle(.plain)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 8)
    }

    private func toastBanner(_ text: String) -> some View {
        HStack(spacing: 6) {
            Image(systemName: "checkmark.circle.fill")
                .font(.system(size: 11))
            Text(text)
                .font(.system(size: 11, weight: .medium))
                .lineLimit(2)
            Spacer()
        }
        .foregroundStyle(.white)
        .padding(.horizontal, 10)
        .padding(.vertical, 7)
        .background(accentBlue, in: RoundedRectangle(cornerRadius: 8, style: .continuous))
    }

    private var cardBackground: some View {
        RoundedRectangle(cornerRadius: 12, style: .continuous)
            .fill(Color(nsColor: .controlBackgroundColor).opacity(0.75))
            .overlay(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .stroke(Color.secondary.opacity(0.16), lineWidth: 1)
            )
    }

    private func loadAppLogo() -> NSImage? {
        if let path = Bundle.main.path(forResource: "plume_logo", ofType: "png"),
           let img = NSImage(contentsOfFile: path) {
            return img
        }
        return nil
    }

    private func abbreviatePath(_ path: String) -> String {
        let home = FileManager.default.homeDirectoryForCurrentUser.path
        if path.hasPrefix(home) {
            return "~" + path.dropFirst(home.count)
        }
        return path
    }

    private func formatSize(_ bytes: Int64) -> String {
        if bytes <= 0 { return "未知" }
        let kb = Double(bytes) / 1024.0
        let mb = kb / 1024.0
        if mb >= 1.0 { return String(format: "%.1f MB", mb) }
        if kb >= 1.0 { return String(format: "%.0f KB", kb) }
        return "\(bytes) B"
    }

    private func formatTime(_ millis: Int64) -> String {
        let date = Date(timeIntervalSince1970: Double(millis) / 1000.0)
        let formatter = DateFormatter()
        formatter.dateFormat = "MM-dd HH:mm"
        return formatter.string(from: date)
    }
}

/// Native macOS Share Sheet trigger (AirDrop, Messages, Mail, etc.)
struct ShareButton<Label: View>: View {
    let items: [Any]
    @ViewBuilder let label: () -> Label

    @State private var anchorView: NSView?

    var body: some View {
        Button {
            guard let view = anchorView else { return }
            let picker = NSSharingServicePicker(items: items)
            picker.show(relativeTo: view.bounds, of: view, preferredEdge: .minY)
        } label: {
            label()
                .background(AnchorViewRepresentable(nsView: $anchorView))
        }
        .buttonStyle(.plain)
    }
}

private struct AnchorViewRepresentable: NSViewRepresentable {
    @Binding var nsView: NSView?

    func makeNSView(context: Context) -> NSView {
        let view = NSView()
        DispatchQueue.main.async { self.nsView = view }
        return view
    }

    func updateNSView(_ nsView: NSView, context: Context) {}
}
