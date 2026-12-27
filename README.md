<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="assets/banner-dark.svg">
  <source media="(prefers-color-scheme: light)" srcset="assets/banner-light.svg">
  <img alt="ReShape" src="assets/banner-light.svg" width="100%">
</picture>

<br><br>

[![Release](https://img.shields.io/github/v/release/Shishir-ip/ReShape?color=E53935&label=release)](https://github.com/Shishir-ip/ReShape/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Shishir-ip/ReShape/total?color=E53935)](https://github.com/Shishir-ip/ReShape/releases)
![Platform](https://img.shields.io/badge/platform-Android%208.0%2B-E53935)
![Size](https://img.shields.io/badge/APK-~7%20MB-E53935)
![License](https://img.shields.io/badge/license-Proprietary-lightgrey)

**Your files, reshaped.** A fast, private, all-in-one file toolkit for Android —
convert, scan, resize and organize documents and images, entirely on your device.

[**Download APK**](https://github.com/Shishir-ip/ReShape/releases/latest) · [Report an issue](https://github.com/Shishir-ip/ReShape/issues)

</div>

---

## Features

| | Tool | What it does |
|---|------|--------------|
| 📷 | **Scan Document** | Camera or gallery capture, automatic edge detection, manual corner adjustment with magnifier, perspective correction, multi-page PDF export |
| 🎨 | **Edit Image** | Crop, rotate, freehand drawing, and scan filters — Enhance, B&W, Grayscale |
| 🖼️ | **PDF to Images** | Export a single page, selected pages or the whole PDF as PNG / JPG / WebP with live preview |
| 📄 | **Images to PDF** | Combine photos into one PDF, reorder pages, A4 or fit-to-image |
| 📐 | **Resize Image** | Exact dimensions with aspect lock, or percentage scaling |
| 🔁 | **Convert Image** | Batch convert between PNG, JPG and WebP with quality control |
| 📝 | **DOCX → PDF** | Word documents to PDF, rendered on device |
| 📊 | **PPTX → PDF** | Slides to PDF pages |
| 🗂️ | **Merge PDF** | Join several PDFs in any order |
| 🧩 | **Organize PDF** | Reorder, extract or remove pages |

**And the details that matter:**

- Red & white identity, fully optimized **light / dark / auto** themes
- Smooth, consistent transitions and haptics across every screen
- Responsive layout — phones, tablets and foldables
- Built-in **update checker**: download new versions in-app and install seamlessly
- 100% offline processing — your files never leave your device
- Tiny footprint (~7 MB), tuned for low-RAM phones

## Screenshots

<div align="center">
<img src="assets/screenshots/home.png" width="24%"> <img src="assets/screenshots/scan.png" width="24%"> <img src="assets/screenshots/edit.png" width="24%"> <img src="assets/screenshots/settings.png" width="24%">
</div>

## Install

1. Download the latest APK from [**Releases**](https://github.com/Shishir-ip/ReShape/releases/latest).
2. Open it and allow installation from your browser / file manager when prompted.
3. Done — updates are delivered in-app via **Settings → Check for updates**.

Requires Android 8.0 (API 26) or newer.

## Build from source

```bash
git clone https://github.com/Shishir-ip/ReShape.git
cd ReShape
./gradlew assembleRelease
```

Requirements: JDK 17+, Android SDK 35. The release build is minified and resource-shrunk with R8.

## Tech stack

- **Kotlin + Jetpack Compose** (Material 3) — single-activity, navigation-compose
- **PDFBox-Android** for PDF rendering, merging and page manipulation
- Native scan engine: Sobel edge detection → convex-hull quad → homography perspective crop → integral-image adaptive threshold (scan flow inspired by [AndroidDocumentScanner](https://github.com/mayuce/AndroidDocumentScanner), implemented without OpenCV to keep the app small)
- Custom DOCX/PPTX parsers — no heavyweight office suite bundled
- DataStore preferences, DownloadManager-based updater

## Privacy

ReShape processes everything locally. No accounts, no analytics, no uploads.
The only network call is the optional update check against GitHub Releases.

## Developer

**Shishir** — [github.com/Shishir-ip](https://github.com/Shishir-ip)

ReShape is designed, built and maintained by Shishir. If you fork or reference this project, please keep attribution intact.

## License

Copyright © 2026 Shishir. All rights reserved.
See [LICENSE](LICENSE) for terms. The source is published for transparency and review; reuse, redistribution and rebranding are not permitted without written permission.