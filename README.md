# NexoCloud

Personal Cloud Library for Android powered by **Telegram MTProto (TDLib)** and **Room Database**.

- **Author:** Nguyen Thanh An
- **Package / Application ID:** `com.nexo.cloud.an`
- **Architecture:** MVVM + Clean Core (`core/telegram`, `core/data`, `core/sync`, `core/transfer`, `core/backup`) + Jetpack Compose (Material 3)

## Key Features
- **Client-side Virtual File System:** Media stays in Telegram (`Saved Messages` or `Private Channel` selectable per user); virtual folders, display names, favorites, tags, and search indices live in Room scoped strictly by `telegramPeerId`.
- **Immutable Identification:** Every file has a permanent `clientFileId` (UUID) bound to `(telegramPeerId, telegramMessageId)` so renames, moves, and previews never drift or mismatch.
- **Transfer Manager:** Concurrent upload/download queue with live speed, pause/resume/cancel/retry, and optional **delete original file on device after upload completes** (executed strictly after Telegram confirms delivery and Room commits the record).
- **3-Option Delete:** Choose **Delete on device** (clears local copy, keeps cloud record & Telegram message), **Delete on cloud** (deletes Telegram message + local record), or **Cancel**.
- **Backup & Restore:** Export/import virtual folder structure and custom metadata as JSON or back up directly to Saved Messages (`#NexoCloudBackup`).
- **Multi-language & Onboarding:** 9 languages (`en`, `vi`, `zh`, `in`, `ja`, `ko`, `th`, `es`, `fr`) with automatic system locale detection (falling back to `en`), plus first-launch Onboarding + interactive Feature Discovery.

## Secrets Configuration
Configure the following secrets in **AI Studio Secrets** (`.env`) and **GitHub Repository Secrets**:
- `API_ID` — Telegram API ID from `my.telegram.org`
- `API_HASH` — Telegram API Hash from `my.telegram.org`
- `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_PASSWORD`, `RELEASE_KEY_ALIAS` (`upload`) — Android release signing in GitHub Actions.

## Versioning & Workflow Lifecycle
- **App Versions (`version.json`):** Independent `stable` and `beta` channels. Run `./gradlew validateVersionHistory` and `./gradlew generateChangelog`.
- **Workflow Versions (`workflow-version.json`):** Tracked independently under `workflow-v*` tags. Run `python3 .github/scripts/validate_workflows.py` or roll back workflows independently with `.github/scripts/rollback_workflow.sh <ref>`.
