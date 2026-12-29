# TeleCloud for Android

An Android cloud-file-manager project inspired by the supplied TeleCloud UI references.

## Current milestone

- [x] Android/Kotlin/Jetpack Compose project scaffold
- [x] Screenshot-inspired onboarding and Telegram connect UI
- [x] Five-item floating bottom navigation
- [x] GitHub Actions debug APK build workflow
- [x] Android Storage Access Framework folder picker with persisted folder permission
- [x] Local folder listing, nested folder navigation, refresh and open-file action
- [x] App-wide Telegram API ID/API Hash configuration through GitHub Actions secrets (no per-user credential entry)
- [x] Official TDLib Java/JNI Android integration in GitHub Actions
- [x] Phone-number login request, OTP verification and 2-Step Verification password flow
- [x] Saved Messages browser with paginated history loading
- [x] Saved Messages upload/download/delete actions (requires real-device Telegram testing)
- [x] Local file search, storage analysis, large-file/duplicate/hidden-file scans, downloads folder, recycle bin, ZIP tools and installed-app listing (requires real-device permission testing)
- [x] Backup and gallery-specific workflows
- [x] TeleCloud v0.4.3: forum groups with topics, People grouping, encrypted Vault, subtitles, PiP, background audio

**Current status:** Local device folder browsing is implemented using Android's Storage Access Framework. The app only receives access to the folder the user explicitly selects; it requests MANAGE_EXTERNAL_STORAGE for full-device backup scanning (owner-approved; see AUTH_SECURITY.md). The Connect Telegram screen asks only for a country calling code and phone number; login code and optional Two-Step Verification password follow. The app-wide Telegram API ID and API Hash are supplied to GitHub Actions from repository secrets and are not requested from each user. The official Telegram TDLib Java/JNI engine is built from the pinned upstream TDLib source in GitHub Actions and packaged into the APK. The Connect Telegram screen is wired for phone-number login, OTP verification and 2-Step Verification. Saved Messages browsing now supports loading older pages in batches of 100 messages, and file upload/download/delete controls are wired to TDLib. Supported file previews currently include documents, videos, audio, animations, photos and voice notes. Email verification and new-account registration are still follow-up work. The APK build must complete successfully before the new authentication flow can be tested on a device.

## Build

The GitHub Actions workflow builds a debug APK on pushes to `main` and on pull requests. Open the repository's **Actions** tab, select the latest **Android CI** run, and download the `telecloud-debug-apk` artifact after a successful build.

Local build requirements:
- JDK 17
- Gradle 8.13
- Android SDK platform 36 and build tools installed

Run:

```bash
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk` locally; GitHub Actions publishes it as `TeleCloud.apk`.

## Telegram API credentials

The app-wide API ID and API Hash are supplied to GitHub Actions as repository secrets (`TELEGRAM_API_ID` and `TELEGRAM_API_HASH`) and embedded into the APK at build time. End users do not need to enter API credentials; each person signs in with their own Telegram phone number, login code and optional Two-Step Verification password. Do not commit API credentials to source control. The local Android Keystore store is used for the TDLib database encryption key. A real user-account client must use Telegram's supported MTProto client stack (for example TDLib), not the Bot API. Follow Telegram's API terms and current technical limits.

## Package

`app.telecloud.cloud`


## Telegram TDLib integration

TeleCloud builds the official [Telegram TDLib](https://github.com/tdlib/td) Android Java/JNI client from a pinned upstream revision during GitHub Actions. Native libraries are packaged for Android ABIs and are not checked into the repository. The TDLib database encryption key is encrypted locally using Android Keystore. The shared API ID and API Hash are injected at build time from GitHub Actions secrets. Each user signs in with their own phone number and Telegram verification code. TDLib is distributed under the Boost Software License 1.0; see [licenses/TDLIB_BOOST_LICENSE_1_0.txt](licenses/TDLIB_BOOST_LICENSE_1_0.txt).

## Project docs
PRD.md DESIGN.md ARCHITECTURE.md DATABASE.md API.md AGENTS.md PLAN.md SETUP.md FEATURES.md AUTH_SECURITY.md MCP.md INTEGRATIONS.md TESTING.md DEBUGGING.md

## Current version
v0.5.3 (versionCode 19). Core storage is 6 private Telegram forum
groups (All Backup, Photos, Videos, Audio, Documents, Others) under a
TeleCloud chat-folder tab — never channels. Home follows the reference
(black card, Upload/Folder/Sync-folder cards, New) with the Telegram
name/profile header; only own created groups/channels plus TeleCloud
folders show. Background auto-backup covers selected Image, Video and
Audio-Music (all data, no miss, deduped); Document/Others are manual.
Select options, create group/channel, update popup and free paid
features are included. Motion stays light and APK size low. Release
flow: skill-follow, test, then release; solved only after owner device
confirmation. See the 15 project docs listed above for detail.

## v0.5.4
v0.5.4: Link + QR, PIN lockout, Uncertain folder, ZIP/7Z/RAR-extract/TAR/TAR.GZ/TAR.XZ/TAR.BZ2/GZ/XZ/BZ2.

## v0.5.4 final additions
- QR: logo centre, coloured/dark-light preview card, multi-file QR album prev/next,
  scan saves to history, save QR image, favourite heart, share QR card, folder QR,
  WiFi/contact QR, gallery QR read, direct open/download from viewer. No expiry,
  password or one-time limits imposed; folder invite revocable anytime.
- Tools: duplicate finder + large files (existing) plus space cleaner, offline saved,
  image text search OCR, document content search, document scanner + OCR extract,
  one-tap organise with undo, WiFi phone-PC transfer (token link + QR, same WiFi),
  Trash/recycle restore (existing), batch rename, tags + favourite folders,
  transfer queue pause/resume, storage chart, image to PDF, video to audio extract,
  password ZIP (AES-256). No widget added.

- Future on-device: AI image search labels/OCR/people link, auto album date/place,
  location album GPS sections + pins list with graceful media-location permission,
  version history snapshots, smart backup changed-only hash manifest, offline folder,
  file note reminder, shared folder comments (local, sync partial), video subtitle
  .srt creator (speech model partial), photo background change (simple edge replace,
  complex edges partial), one-click phone migration export/import. No API used.

- More tools: memories day, screenshots auto folder, smaller video copy (original kept),
  resume last position, phone restore, family shared album, QR print card PDF,
  weekly backup report, NID/passport auto folder, receipt expense, duplicate cleanup,
  low-battery backup pause, data saver, fingerprint folder lock, archive old files,
  backup health + upload speed + storage warning, preview formats, PDF bookmark,
  photo edit crop/filter, video trim, audio playlist, folder size + recent,
  file history, dark schedule, fingerprint app lock, high-speed performance measure.
  Performance: lazy lists, downscaled previews, hash dedupe, changed-only backup.

## v0.5.5 crash fix
- Tools composes only the selected extra sheet; hidden TcBottomSheet composes nothing (49 sheets previously composed at once, OOM/crash risk on Mi 11 Lite).
- AutoSync scheduling guarded so it cannot crash startup.
- Not device-verified until owner confirms on Mi 11 Lite.
