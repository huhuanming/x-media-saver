<p align="center">
  <img src="docs/icon.png" width="108" height="108" alt="Plume App Icon" />
</p>

<h1 align="center">Plume</h1>

<p align="center">
  A lightweight, open-source, serverless Android app for saving <strong>X / Twitter videos, lossless original photos, and GIFs</strong> straight to your gallery.
</p>

<p align="center">
  <a href="https://github.com/huhuanming/x-media-saver/releases/latest"><strong>Download Latest APK</strong></a>
</p>

---

## Features

- **Paste or Share Directly from X**: Supports `x.com`, `twitter.com`, `mobile.twitter.com`, `fxtwitter.com`, `vxtwitter.com`, and `t.co` short links. Tap **Share → Plume** inside the X/Twitter app to parse media immediately without copying and pasting.
- **Multi-Source Client-Side Resolver** (no backend server required):
  1. Primary: `api.fxtwitter.com`
  2. Fallback 1: `api.vxtwitter.com`
  3. Fallback 2: `cdn.syndication.twimg.com/tweet-result`
- **Videos, Original Photos & GIFs**:
  - **Videos**: Lists all available MP4 resolutions and bitrates (1080p HD, 720p HD, 480p, etc.) with real-time download progress.
  - **Photos**: Automatically requests `?name=orig` from Twitter's CDN for full lossless resolution; multi-photo posts support single downloads or one-tap batch saving.
  - **GIFs**: Saves Twitter's native looping MP4 stream for crisp quality, small file size, and seamless sharing.
  - **Quoted Tweets**: Automatically extracts media from quoted posts when the outer post has no media of its own.
- **Native Gallery & One-Tap Sharing**:
  - Saves directly to `Movies/Plume` and `Pictures/Plume` via Android `MediaStore` with zero storage permission prompts on Android 10+.
  - Built-in Share buttons everywhere: share direct media links, download & share immediately, batch share multiple files (`ACTION_SEND_MULTIPLE`), or browse and share from your download history.
- **Material 3 Light & AMOLED Dark Themes**: Follows system theme automatically with a quick toggle in the top bar.
- **Verified In-App Updates**: Automatically checks GitHub Releases for newer versions, verifies the APK's SHA-256 digest and pinned release signing certificate, and hands off seamlessly to Android's package installer.

## How It Works

Public X/Twitter videos, photos, and GIFs are hosted on public CDNs (`video.twimg.com` and `pbs.twimg.com`) without DRM:

1. Extract the numeric `tweet_id` from the pasted or shared URL (following `t.co` redirects when present).
2. Query public tweet metadata endpoints (`FxTwitter` → `VxTwitter` → `Syndication API`) to retrieve media manifests.
3. Filter progressive `video/mp4` variants sorted by resolution and bitrate, and upgrade `pbs.twimg.com` image URLs to `?name=orig`.
4. Stream files directly from Twitter's CDN into Android `MediaStore` so they appear instantly in your gallery.

## Build from Source

Requirements: JDK 17 and Android SDK (`platforms;android-35`, `build-tools;36.0.0`).

```bash
cd android
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

## License

[MIT](LICENSE)
