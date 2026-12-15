# NexoCloud Changelog

Generated automatically from `version.json` and Git release history. Stable and Beta channels are tracked independently.

## Stable Releases

### v1.5.0 (code 8) — 2026-12-15
- Channel: `stable` | Tag: `v1.5.0`
- Reliability & Engine: Preserve original photo quality by default (`InputMessageDocument` toggle), record Auto-Backup success only after completed upload with cached SHA-256 skipping, paginate full history + realtime `UpdateNewMessage` sync, handle TDLib `FLOOD_WAIT_X` & Telegram Premium 4 GB uploads, Android 15/16 `TransferForegroundService.onTimeout`, `MediaStore.Downloads` export + `OptimizeStorage` cache pruning, and salted PBKDF2 PIN + encrypted metadata backup.
- Features & UI: Select All / Deselect All on long press with total size pill & Trash multi-select, unified hierarchical Tree FolderPicker with recent folders & inline folder creation, Screen Capture Block (`FLAG_SECURE`), Settings & About dialog overhaul, adaptive grids, and transfer ETA + speed display.

### v1.4.0 (code 7) — 2026-12-10
- Channel: `stable` | Tag: `v1.4.0`
- Multi-User Shared Cloud: create/join private Telegram supergroups (`[NexoCloud:Shared]`) without polluting the picker with regular chats, share invite links, and auto-sync virtual folder structure via pinned `nexocloud_shared_meta.json`.
- Share-to-NexoCloud external upload integration (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`) and `TransferForegroundService` (`dataSync`) with live notification, batch Pause All / Retry All, and automatic network reconnect retry.

### v1.3.1 (code 6) — 2026-12-09
- Channel: `stable` | Tag: `v1.3.1`
- Added per-tab cleanup actions in Transfers Hub and robust network-loss exception recovery.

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

