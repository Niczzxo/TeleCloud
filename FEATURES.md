# TeleCloud — Features

All features below are in the v0.5.3 codebase; paid/Pro-style features
are free — there is no paywall anywhere in the app.

## 1. Account and Home
- Telegram login: country code + phone, OTP, 2-Step Verification.
- Header with real Telegram name + profile photo; profile sheet.
- Reference Home: black hero card, Upload / Folder / Sync-folder
  cards, New action (folder, group, channel).
- Only own created groups/channels + TeleCloud folders are listed.
- Five tabs: Home, Files, Telegram, Search, Tools; floating bottom
  nav, back-stack with tab history, per-route scroll memory.

## 2. Cloud storage (6 forum groups, never channels)
- Rooms: All Backup, Photos (Image), Videos (Video), Audio
  (Audio-Music), Documents (Document), Others — sector topics
  All/Image/Video/Audio-Music/Document/Others.
- TeleCloud chat-folder tab inside Telegram; logo as room photo.
- User folders/subfolders as topics in the matching room; folder
  colour, star, rename, move, delete (device list only; Telegram
  files are not deleted by folder removal — UI says so).
- Create group and Create channel from inside the app.
- Manual upload auto-sorts by type; upload inside a folder targets
  that folder's topic. Original quality always (documents, no
  compression). Download, copy (All Backup -> folder, no forward
  header), delete, star, paginated listing (100/page).

## 3. Background auto-backup
- Always-on for selected Image, Video and Audio-Music; runs in
  background (WorkManager, boot receiver), survives app close/reboot.
- Modes: Wi-Fi only, Wi-Fi + mobile data, Charging only; Sync now
  forces a run. Toggle persists; explicit OFF respected.
- All data, no miss: dedupe by MediaStore id + SHA-256, honest counts
  and status, failures listed with retry, >2 GB marked too-large.
- Document/Others are manual-only by design.

## 4. Select options everywhere
Multi-select with select-all and batch actions (upload, download,
move/copy, delete, star) in cloud folders, gallery, files and search.

## 5. Media
- Gallery with People grouping (on-device ML Kit face detection,
  name/cover/cannot-link decisions stored locally).
- Video player: subtitles (SRT-style parsing, SubtitleParser), PiP,
  track options, equalizer. Music player: queue, mini-player,
  background PlaybackService + notification, equalizer sheet,
  player menus. Photo/document/audio/animation/voice previews.

## 6. Files and Tools
Internal-storage file manager (all-files access on request), SAF
folder picker with persisted permission, search, storage analysis,
large/duplicate/hidden scans, downloads, recycle bin, ZIP/archive
tools (commons-compress, xz, junrar), installed-app listing.

## 7. Privacy and safety
- Encrypted Vault: PIN, AES-256-GCM envelope encryption (VaultCrypto).
- App lock option; allowBackup=false; TDLib DB key in Android Keystore.
- Destructive cloud actions need creator+marker proof; honest errors.

## 8. Updates and polish
- In-app update popup (GitHub check) with download/install flow.
- Manrope font, light/dark themes, glass pills, light Compose motion
  (can be disabled), low-MB arm64 APK, stable signing for updates.
