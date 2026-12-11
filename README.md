<div align="center">

# 🌌 NexoCloud
### Personal Cloud Library for Android • Powered by Telegram MTProto (TDLib) & Room

[![Version](https://img.shields.io/badge/version-1.4.0-blue.svg)](https://github.com/nguyenthanhan12062001/NexoCloud)
[![Android](https://img.shields.io/badge/Platform-Android%2014%2B%20(API%2026%2B)-green.svg)](https://developer.android.com)
[![License](https://img.shields.io/badge/License-Non--Commercial-red.svg)](LICENSE)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20%2B%20Material%203-orange.svg)](https://developer.android.com/jetpack/compose)

*Turn your personal Telegram account into a secure, visual-first private cloud library with zero-cost storage, virtual folders, and lightning-fast streaming.*

</div>

---

## ✨ Overview

**NexoCloud** is a production-grade Android application designed to give users unlimited, private cloud storage backed by their personal Telegram account. Original media and documents are stored securely inside Telegram MTProto (via **TDLib**), while virtual folder structures, custom display names, tags, favorites, and soft-delete trash are indexed locally using **Room Database**.

Featuring a modern **Bento Cloud** UI overhaul (Cool Porcelain & Electric Cobalt / Obsidian Slate themes, variable Google Fonts, custom 3D glassmorphic art, and smooth animations), NexoCloud delivers a desktop-class cloud experience directly on mobile.

---

## 🚀 Key Features

### 📁 1. Virtual File System & Storage Peers
- **Saved Messages, Private Channels & Shared Cloud Groups:** Switch cleanly between `Saved Messages`, creator-owned private storage channels, and **Shared Cloud** private supergroups (`[NexoCloud:Shared]`) where invited members can upload/download files together and sync shared virtual folders via pinned metadata—without regular Telegram chats cluttering your library.
- **Virtual Folders & Private Vault:** Organize files into virtual folders, rename files freely without breaking Telegram references, and lock sensitive items inside a PIN/Biometric-protected **Private Vault**.
- **Smart Filters & Tags:** Instant filtering by category (Photos, Videos, Documents, Audio, Archives), favorites, large files (10MB+), unfiled items, offline-ready cache, and duplicate detector. Custom comma-separated tags for advanced organization.

### ⚡ 2. Advanced Transfer Manager & Background Engine
- **Foreground Transfer Service & Share-to-NexoCloud:** Live persistent notification progress (`dataSync`), batch *Pause All / Retry All*, and direct **Share to NexoCloud** support from Gallery or File Managers.
- **Per-Tab Cleaning Hub:** Dedicated cleanup actions for *Active* (Waiting/Paused), *Completed*, and *Failed/Cancelled* tasks.
- **Robust Network Recovery:** Intelligent `ConnectivityManager` monitoring that auto-retries network-interrupted tasks as soon as internet connectivity returns.
- **Device Cleanup Options:** Option to automatically delete original files on the device after successful upload (fully integrated with Android MediaStore OS delete consent permissions).

### 🗑️ 3. Soft Trash & Secure Deletion
- **30-Day Trash Bin:** Deleted cloud items move to a 30-day soft trash before permanent removal from Telegram Cloud, with 1-tap restore support.
- **Flexible Delete Choices:** Choose between deleting only the local cache copy or permanently purging the original message from Telegram.

### 🔒 4. Security & Privacy
- **App Lock:** Secure your library with Biometrics (Fingerprint / Face Unlock) or a 4–6 digit PIN code.
- **SHA-256 Deduplication:** Automatically detect and prevent duplicate file uploads across your library.
- **Background Readiness Hub:** Built-in health checker for background notifications and unrestricted battery access to ensure reliable background syncs and photo backups.

### 🌐 5. Internationalization & Localization
- Fully localized in **9 languages**: English (`en`), Vietnamese (`vi`), Chinese (`zh`), Indonesian (`in`), Japanese (`ja`), Korean (`ko`), Thai (`th`), Spanish (`es`), and French (`fr`), with automatic system locale detection.

---

## 🛠️ Architecture & Tech Stack

- **Language:** 100% Kotlin
- **UI Framework:** Jetpack Compose & Material 3 (Dynamic Color, Window Size Classes)
- **Architecture:** MVVM + Clean Core Layers (`core/telegram`, `core/data`, `core/sync`, `core/transfer`, `core/backup`, `core/update`)
- **Local Database:** Room with KSP
- **Networking & Telegram:** TDLib (`tdlib-core`, `tdlib-ktx`)
- **Image Loading:** Coil 3
- **Async:** Kotlin Coroutines & Flows (`StateFlow`, `SharedFlow`, `collectAsStateWithLifecycle`)

---

## ⚙️ Secrets Configuration

To connect NexoCloud to Telegram MTProto, configure the following secrets in **AI Studio Secrets** (`.env`) and **GitHub Actions Secrets**:

```env
API_ID=your_telegram_api_id
API_HASH=your_telegram_api_hash
```
*(Get your `API_ID` and `API_HASH` for free at [my.telegram.org](https://my.telegram.org).)*

---

## 📦 Versioning & Releases

NexoCloud uses an independent JSON-driven versioning and release lifecycle (`version.json`):
- **Active Channel:** `stable` (v1.4.0, versionCode `7`) / `beta`.
- **Workflow Automation:** Automated GitHub Actions workflows for dependency caching, linting, unit testing (`Robolectric`), and signed APK generation.

---

## 👤 Author

**Nguyen Thanh An**  
- Package ID: `com.nexo.cloud.an`
- Repository: [NexoCloud on GitHub](https://github.com/nguyenthanhan12062001/NexoCloud)

---
<div align="center">
  <sub>Built with passion for high-performance cloud storage and modern Android design.</sub>
</div>
