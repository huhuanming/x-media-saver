<p align="center">
  <img src="docs/icon.png" width="108" height="108" alt="Plume App Icon" />
</p>

<h1 align="center">Plume</h1>

<p align="center">
  A lightweight, open-source, serverless <strong>Android &amp; macOS Menu Bar</strong> app for saving <strong>X / Twitter videos, lossless original photos, and GIFs</strong>.
</p>

<p align="center">
  <a href="https://github.com/huhuanming/x-media-saver/releases/latest"><strong>Download Latest Release (Android APK &amp; macOS DMG)</strong></a>
</p>

---

## Features

- **Android & macOS Menu Bar**:
  - **Android**: Paste a link or tap **Share → Plume** directly from the X/Twitter app; saves straight into `Movies/Plume` and `Pictures/Plume` via `MediaStore` with zero storage prompts on Android 10+.
  - **macOS (Menu Bar)**: Lives quietly in your menu bar (`LSUIElement`), detects X/Twitter links in your clipboard on open, lets you paste & download in one click, reveal in Finder, share via AirDrop/macOS Share Sheet, customize the download folder (`~/Downloads/Plume` by default), and launch at login.
- **Multi-Source Client-Side Resolver** (no backend server required):
  1. Primary: `api.fxtwitter.com`
  2. Fallback 1: `api.vxtwitter.com`
  3. Fallback 2: `cdn.syndication.twimg.com/tweet-result`
- **Videos, Original Photos & GIFs**:
  - **Videos**: Lists all available MP4 resolutions and bitrates (1080p HD, 720p HD, 480p, etc.) with real-time download progress.
  - **Photos**: Automatically requests `?name=orig` from Twitter's CDN for full lossless resolution; multi-photo posts support single downloads or one-tap batch saving.
  - **GIFs**: Saves Twitter's native looping MP4 stream for crisp quality, small file size, and seamless sharing.
  - **Quoted Tweets**: Automatically extracts media from quoted posts when the outer post has no media of its own.
- **One-Tap Sharing & History**: Share direct links, download & share immediately, batch share multiple files on Android (`ACTION_SEND_MULTIPLE`), or browse and share from your download history.
- **In-App Updates**: Automatically checks GitHub Releases for newer versions (with full SHA-256 + signing certificate verification on Android).

## How It Works

Public X/Twitter videos, photos, and GIFs are hosted on public CDNs (`video.twimg.com` and `pbs.twimg.com`) without DRM:

1. Extract the numeric `tweet_id` from the pasted or shared URL (following `t.co` redirects when present).
2. Query public tweet metadata endpoints (`FxTwitter` → `VxTwitter` → `Syndication API`) to retrieve media manifests.
3. Filter progressive `video/mp4` variants sorted by resolution and bitrate, and upgrade `pbs.twimg.com` image URLs to `?name=orig`.
4. Stream files directly from Twitter's CDN straight to your gallery or local folder.

## Build from Source

### Android
Requirements: JDK 17 and Android SDK (`platforms;android-35`, `build-tools;36.0.0`).

```bash
cd android
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

### macOS
Requirements: macOS 13+ and Swift 5.9+ / Xcode.

```bash
cd macos
swift test
bash package-mac-release.sh v1.1.0 ./Plume.dmg
```

## License

[MIT](LICENSE)
