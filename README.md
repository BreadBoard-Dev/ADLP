# ADLP — Smart Media & Link Downloader for Android

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android_8.0%2B-green.svg)](https://developer.android.com)
[![Build](https://img.shields.io/badge/Build-Passing-brightgreen.svg)]()
[![Target API](https://img.shields.io/badge/Target_SDK-37-orange.svg)](https://developer.android.com)

**ADLP (Android Downloader & Link Parser)** is a powerful, lightweight, modern Android application designed for real-time web media detection, link parsing, and multi-threaded download management. Featuring a dark navy Material 3 interface, ADLP inspects web traffic, DOM elements, embedded streams (HLS/m3u8), dynamic JavaScript audio/video triggers, and direct media links to present user-downloadable content instantly.

---

## 🌟 Features

- **🌐 Smart Real-Time Media Sniffing**: Intercepts HTTP requests, HTML5 `<video>`, `<audio>`, `<img>`, `<iframe>` tags, OpenGraph metadata, and dynamically loaded scripts.
- **⚡ Live XHR & Fetch Interception**: Injects a lightweight JavaScript bridge into embedded web views to detect live streaming media and background network requests as you browse.
- **🎯 Multi-Format Detection**:
  - **Video**: MP4, WebM, MKV, MOV, AVI, FLV, HLS (`.m3u8`), MPEG-DASH (`.mpd`).
  - **Audio**: MP3, M4A, AAC, WAV, OGG, FLAC.
  - **Images**: JPG, PNG, GIF, WebP, SVG, BMP.
- **📥 Integrated Download Manager**:
  - Seamless Android `DownloadManager` integration.
  - Real-time progress updates, file size calculation, pause, resume, retry, and cancellation.
  - Filter downloads by **In Progress**, **Completed**, and **Failed**.
- **🎨 Modern Dark Navy UI (Material 3)**:
  - Sleek top header with URL search/go/paste controls.
  - Web browser tab with real-time detection floating button and progress bar.
  - Media inspection bottom sheet with category filter chips and "Download All" option.
  - Dedicated Downloads Manager tab with badge counters and quick-action buttons.
- **🔒 Ad & Tracker Blocking**: Built-in filter patterns to suppress popup ads, telemetry requests, and tracker redirects during browsing.

---

## 📱 Screenshots & User Interface

| In-App Browser | Media Detection Sheet | Downloads Manager |
|:---:|:---:|:---:|
| Integrated web browsing with live media sniffing badge | Filterable bottom sheet displaying detected videos, audio, images | Full download progress tracking and file management |

---

## 🛠️ Architecture & Tech Stack

- **Language**: 100% Modern Java & Android SDK
- **Min SDK**: API 24 (Android 7.0+)
- **Target SDK**: API 37 (Android 17 / 最新)
- **UI Framework**: Material 3 Design Components, ViewBinding, ConstraintLayout, RecyclerView, BottomSheetDialog
- **HTML Parsing**: [Jsoup](https://jsoup.org/)
- **Web Engine**: Android `WebView` with custom `WebViewClient`, `WebChromeClient`, and `@JavascriptInterface` bridge
- **Download Engine**: System `DownloadManager` with `FileProvider` for safe URI sharing

---

## 🚀 Building & Releasing

### Prerequisites
- Android Studio Ladybug (2024.2.1) or newer
- JDK 17 / JDK 21
- Android SDK 37 installed

### Building Debug APK
```bash
./gradlew app:assembleDebug
```
The generated APK will be located at `app/build/outputs/apk/debug/app-debug.apk`.

### Building Release APK
```bash
./gradlew app:assembleRelease
```
The generated APK will be located at `app/build/outputs/apk/release/app-release-unsigned.apk`.

### Building Android App Bundle (.aab) for Google Play
```bash
./gradlew app:bundleRelease
```
The generated App Bundle will be located at `app/build/outputs/bundle/release/app-release.aab`.

---

## 🧪 Running Tests

Run local unit tests:
```bash
./gradlew test
```

---

## 📋 Release Checklist for Google Play Store

1. **Keystore Signing**:
   Configure release signing in `app/build.gradle.kts` or sign the generated `.aab` / `.apk` using `apksigner` / `jarsigner`.
2. **Data Safety & Privacy Disclosures**:
   - Application requires `INTERNET` and `ACCESS_NETWORK_STATE` permissions.
   - Requires `POST_NOTIFICATIONS` permission (Android 13+ / API 33+) for download completion notifications.
   - Uses `FileProvider` for opening downloaded media securely.
3. **App Listing Assets**:
   - App Name: `ADLP - Smart Media Downloader`
   - Short Description: `Discover, parse, and download videos, audio, and media from any webpage.`
   - Category: `Tools / Utilities`

---

## 📄 License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.
