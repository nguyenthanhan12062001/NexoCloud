<div align="center">

# 🌌 NexoCloud
### Personal Cloud Library for Android • Powered by Telegram MTProto (TDLib) & Room

[![Version](https://img.shields.io/badge/version-1.6.2-blue.svg)](https://github.com/nguyenthanhan12062001/NexoCloud)
[![Android](https://img.shields.io/badge/Platform-Android%20API%2026%2B-green.svg)](https://developer.android.com)
[![License](https://img.shields.io/badge/License-Non--Commercial-orange.svg)](LICENSE)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20%2B%20Material%203-orange.svg)](https://developer.android.com/jetpack/compose)

*A personal cloud library for Android, using Telegram MTProto (TDLib) for file storage and Room for local organization.*

</div>

---

## Overview

**NexoCloud** is an Android application that uses a personal Telegram account for cloud file storage. Files and media are stored in Telegram, while virtual folders, custom display names, tags, favorites, and trash information are managed locally using **Room Database**.

The application is built with Kotlin and Jetpack Compose, providing a mobile interface for browsing, organizing, uploading, and downloading files.

---

## Key Features

### 📁 1. Virtual File System & Storage Peers

- **Saved Messages, Private Channels & Shared Cloud Groups:** Supports Saved Messages, creator-owned private storage channels, and Shared Cloud private supergroups (`[NexoCloud:Shared]`) for file sharing between invited members.
- **Virtual Folders & Private Vault:** Organize files into virtual folders, rename files without changing their Telegram references, and protect sensitive folders using PIN or biometric authentication.
- **Smart Filters & Tags:** Filter files by category (Photos, Videos, Documents, Audio, Archives), favorites, large files (10MB+), unfiled items, offline-ready cache, and duplicates. Supports custom comma-separated tags.

### ⚡ 2. Advanced Transfer Manager & Background Engine

- **Foreground Transfer Service & Share-to-NexoCloud:** Displays transfer progress through persistent notifications and supports batch Pause All / Retry All actions. Files can also be shared to NexoCloud from Gallery and file manager applications.
- **Per-Tab Cleaning Hub:** Manage Active (Waiting/Paused), Completed, and Failed/Cancelled transfer tasks.
- **Network Recovery:** Monitors network connectivity and retries eligible interrupted tasks when the connection returns.
- **Device Cleanup Options:** Option to delete original files from the device after a successful upload, using Android MediaStore delete consent where required.

### 🗑️ 3. Soft Trash & Secure Deletion

- **30-Day Trash Bin:** Deleted cloud items are moved to a temporary trash area before permanent removal, with restore support.
- **Flexible Delete Choices:** Choose between deleting only the local cached copy or removing the original message from Telegram.

### 🔒 4. Security & Privacy

- **App Lock:** Protect the application using biometric authentication (Fingerprint / Face Unlock) or a 4–6 digit PIN.
- **SHA-256 Deduplication:** Uses SHA-256 hashes to identify duplicate files in the library.
- **Background Readiness Hub:** Provides checks for background notifications and battery settings related to background operations and photo backups.

### 🌐 5. Internationalization & Localization

The application includes language resources for 9 languages:

- English (`en`)
- Vietnamese (`vi`)
- Chinese (`zh`)
- Indonesian (`in`)
- Japanese (`ja`)
- Korean (`ko`)
- Thai (`th`)
- Spanish (`es`)
- French (`fr`)

Supports automatic system locale detection.

---

## 🛠️ Architecture & Tech Stack

- **Language:** Kotlin
- **UI Framework:** Jetpack Compose & Material 3
- **Architecture:** MVVM with core layers (`core/telegram`, `core/data`, `core/sync`, `core/transfer`, `core/backup`, `core/update`)
- **Local Database:** Room with KSP
- **Networking & Telegram:** TDLib (`tdlib-core`, `tdlib-ktx`)
- **Image Loading:** Coil 3
- **Async:** Kotlin Coroutines & Flows (`StateFlow`, `SharedFlow`, `collectAsStateWithLifecycle`)

---

## ⚙️ Secrets Configuration

To connect NexoCloud to Telegram MTProto, configure the following environment variables in `.env` and GitHub Actions Secrets:

```env
API_ID=your_telegram_api_id
API_HASH=your_telegram_api_hash
```

You can obtain your Telegram API credentials at [my.telegram.org](https://my.telegram.org).

Do not commit your actual API credentials to the repository.

---

## 📦 Versioning & Releases

NexoCloud uses a JSON-based versioning and release configuration through `version.json`.

- **Active Channel:** `stable` (v1.6.2, versionCode `11`) / `beta`.
- **Workflow Automation:** GitHub Actions workflows for dependency caching, linting, unit testing (Robolectric), and APK generation.

---

## 👤 Author

**Nguyen Thanh An**

- Package ID: `com.nexo.cloud.an`
- Repository: [NexoCloud on GitHub](https://github.com/nguyenthanhan12062001/NexoCloud)

---

## 📄 License

NexoCloud is distributed under a **Non-Commercial License**.

The source code is available for viewing and non-commercial use, subject to the terms specified in the repository's `LICENSE` file.

Commercial use, redistribution for commercial purposes, or other uses outside the permitted license terms require permission from the copyright holder.

---

<div align="center">
  <sub>NexoCloud — Android cloud file management powered by Telegram.</sub>
</div>
