# XMediaSaver

一个轻量、开源、免后端的 Android 原生 App（Jetpack Compose + Material 3），粘贴推文链接或直接从 X / Twitter 系统分享菜单唤起，即可高速下载**高清视频、无损原图和动图 (GIF)**，并支持一键分享到微信、Telegram 等应用。

## 核心特性

- **粘贴即用 + 系统分享直达**：支持 `x.com`、`twitter.com`、`mobile.twitter.com`、`fxtwitter.com`、`vxtwitter.com`、`t.co` 短链；在 X App 内点击「分享 → XMediaSaver」即可自动解析。
- **多源自动容错解析引擎**（纯客户端，免自建服务器）：
  1. 主源：`api.fxtwitter.com`
  2. 备源 1：`api.vxtwitter.com`
  3. 备源 2：`cdn.syndication.twimg.com/tweet-result`
- **视频 / 图片 / 动图全覆盖**：
  - **视频**：列出全部 MP4 清晰度与码率（1080p HD / 720p HD / 480p 等），支持自选画质下载与实时进度显示；
  - **图片**：自动追加 `?name=orig` 获取 Twitter CDN 无损原图，多图推文支持单张下载或一键保存全部；
  - **动图 (GIF)**：直接保存 Twitter 底层无声循环 MP4（高画质、小体积，兼容相册与社交分享）；
  - **引用推文媒体**：当外层推文无媒体时，自动提取引用推文中的视频/图片。
- **原生相册与系统分享**：
  - Android 10+ 通过 `MediaStore` 零权限直接保存到 `Movies/XMediaSaver` 与 `Pictures/XMediaSaver`；
  - 支持下载后立即分享、下载并分享、多图多文件批量分享（`ACTION_SEND_MULTIPLE`）、分享直链，以及下载历史记录管理与筛选。
- **Material 3 浅色 / AMOLED 深色主题**：跟随系统自动切换，亦可在顶栏一键切换。

## 工作原理

Twitter/X 公开推文的视频、图片与动图托管在公开 CDN（`video.twimg.com` / `pbs.twimg.com`）上且无 DRM 加密：

1. 从推文链接（或跟踪 `t.co` 301/302 重定向后）提取数字 `tweet_id`；
2. 通过公开元数据接口（FxTwitter → VxTwitter → Twitter Syndication API）查询推文媒体清单；
3. 从视频 `variants` 中筛选 `video/mp4` 并按分辨率/码率降序排列，图片 URL 升级为 `?name=orig`；
4. Android 客户端通过 OkHttp 直连官方 CDN 流式写入 `MediaStore` 并刷新相册。

## 本地开发与构建

环境要求：JDK 17、Android SDK (`platforms;android-35`、`build-tools;36.0.0`)。

```bash
cd android
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

构建未签名 Release APK 并本地签名校验：

```bash
cd android
./gradlew :app:testDebugUnitTest :app:assembleRelease

ANDROID_SIGNING_PASSWORD="<your-keystore-password>" \
  bash sign-release-apk.sh /path/to/x-media-saver-release.p12 \
  app/build/outputs/apk/release/app-release-unsigned.apk \
  x-media-saver-android-release.apk
```

## CI 与 Release 发布流程

参考 [`huhuanming/ds-mobile`](https://github.com/huhuanming/ds-mobile) 的 Android CI / Release 发布体系（[`.github/workflows/android-apk.yml`](.github/workflows/android-apk.yml)）：

1. **Pull Request / 非 `main` 分支**：自动运行单元测试并构建 Debug APK 上传 Artifact；
2. **`main` 分支推送**：在受保护的 `android-release` Environment 中运行单元测试、构建 Release APK，使用 Secrets（`ANDROID_SIGNING_KEYSTORE_BASE64`、`ANDROID_SIGNING_PASSWORD`）执行 `zipalign -P 16 4` + `apksigner` 签名并通过 `verify-release-apk.sh` 校验签名指纹与非 debuggable 属性；
3. **推送语义化标签 `vMAJOR.MINOR.PATCH`**（如 `v1.0.0`）：
   - `queue-release` 自动在 `main` 上安全触发受信任发布流水线；
   - `release` 校验 tag 位于 `main` 祖先提交、构建并签名校验 APK；
   - `publish` 调用 [`android/publish-release.py`](android/publish-release.py) 校验 `versionName`/`versionCode` 单调递增及 SHA-256 摘要后，自动发布为 GitHub Latest Release 并附带 `x-media-saver-android-vX.Y.Z.apk`。

## License

[MIT](LICENSE)
