# NexoCloud Changelog

Generated automatically from `version.json` and Git release history. Stable and Beta channels are tracked independently.

## Stable Releases

### v1.6.2 (code 11) — 2026-12-15
- Channel: `stable` | Tag: `v1.6.2`
- Optimized duplicate file detection to pre-filter and skip duplicates before enqueuing uploads (eliminating unnecessary file staging and re-hashing during transfer), and increased stream buffer size for faster file hashing.

### v1.6.1 (code 10) — 2026-12-15
- Channel: `stable` | Tag: `v1.6.1`
- Prioritized currently uploading and active transfers at the top of the Transfers tab ahead of queued and paused items, and ordered completed and failed lists by most recent activity.

### v1.6.0 (code 9) — 2026-12-15
- Channel: `stable` | Tag: `v1.6.0`
- In-app GitHub Releases auto-updater with automatic APK cleanup after install, reliable photo & video preview with TextureView + retry/external open fallback, fixed virtual folder upload routing without root leaks, unlimited Auto Backup queue (removed 15-file cap) with nested subfolder traversal, and file category / all-types filters for uploads and auto-backup.

### v1.5.0 (code 8) — 2026-12-15
- Channel: `stable` | Tag: `v1.5.0`
- Original-quality photo uploads, reliable Auto-Backup SHA cache & target folder tree, full SyncEngine pagination + realtime UpdateNewMessage, FloodWait & 4GB Premium limit, ForegroundService onTimeout, PBKDF2 PIN + encrypted backup export, Select All with total size, Screen Capture Block (FLAG_SECURE), and About & UI polish.

### v1.4.0 (code 7) — 2026-12-10
- Channel: `stable` | Tag: `v1.4.0`
- Multi-User Shared Cloud (tagged private groups, invite link joining/sharing, pinned metadata sync), Share-to-NexoCloud upload sheet, and Foreground Service live progress & network auto-retry.

### v1.3.1 (code 6) — 2026-12-09
- Channel: `stable` | Tag: `v1.3.1`
- Added per-tab transfer cleanup actions, robust network loss handling, and stability improvements.

### v1.3.0 (code 5) — 2026-12-09
- Channel: `stable` | Tag: `v1.3.0`
- Bento Cloud Modern UI overhaul (Home Bento Dashboard, unified Files Filter & Sort sheet, Segmented Transfers Hub with live NavigationBar badge, Settings Readiness Hub, custom 3D glassmorphic art, variable fonts) and MediaStore OS delete permission handling.

### v1.2.0 (code 4) — 2026-12-09
- Channel: `stable` | Tag: `v1.2.0`
- Creator-only Private Channel Storage (Main & Archive scan + 1-tap channel creation & refresh), runtime Background Execution & Notification permissions (dataSync foreground support + battery settings), and upload thumbnail generation.

### v1.1.0 (code 3) — 2026-12-09
- Channel: `stable` | Tag: `v1.1.0`
- Auto-Update Check (Stable/Beta via GitHub Releases), Cloud Unlimited + Device Storage summary, Configurable Per-File Upload Limit (2 GB Telegram max), Biometric & PIN App Lock + Private Vault Folders, SHA-256 Duplicate Detection, SAF Auto Photo Backup, Soft Trash (30-day restore) + Auto Metadata Sync, and Smart Filters + Editable Tags.

### v1.0.0 (code 2) — 2026-12-09
- Channel: `stable` | Tag: `v1.0.0`
- Initial NexoCloud Personal Cloud Library stable release.

## Beta Releases

### v1.0.0-beta.1 (code 1) — 2026-12-09
- Channel: `beta` | Tag: `v1.0.0-beta.1`
- Initial beta candidate for NexoCloud.

