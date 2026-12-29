# TeleCloud — Product Requirements Document (PRD)

Version covered: Android v0.5.3 (versionCode 19, package `app.telecloud.cloud`).
Status: working APK exists (`TeleCloud-v0.5.3.apk`); device confirmation by the
owner on his Xiaomi Mi 11 Lite is the release gate, not a green build alone.

## 1. Product in one line
TeleCloud turns the user's own Telegram account into a clean cloud file
manager: files live in private Telegram forum groups the user created, and
the app presents them as folders, gallery, music and documents — free,
with every paid/Pro-style feature unlocked at no cost.

## 2. Users and jobs
- Primary user: a phone-first owner who wants photo/video/music backup and
  file storage without paying for a cloud plan.
- Job 1: "Back up my gallery automatically, original quality, in background."
- Job 2: "See and organise my cloud files like folders, not chat messages."
- Job 3: "Play/view my media from the cloud; find anything fast."
- Job 4: "Keep private files in an encrypted Vault."

## 3. Locked product rules (do not drift)
1. Only the user's OWN created groups/channels plus TeleCloud folders show
   in the cloud lists. Other people's chats/groups never appear as storage.
2. Header shows the Telegram name and profile photo of the signed-in
   account (fallback label "TeleCloud" only before login).
3. Home follows the reference: black hero card, Upload / Folder /
   Sync-folder cards, and a New action. Layout is not redesigned per fix.
4. Background auto-backup is always on for the selected media types:
   Image, Video and Audio-Music. It runs without opening the app
   (WorkManager + boot receiver), original quality, no recompression.
5. Sector topics are exactly: All, Image, Video, Audio-Music, Document,
   Others. In code these map to the All Backup room plus TeleCloud
   Photos / Videos / Audio / Documents / Others rooms.
6. Select options exist wherever lists exist: multi-select, select-all,
   and batch actions (upload, download, move/copy, delete, star).
7. All data, no miss: backup and listing must cover everything selected;
   dedupe prevents repeats, never silently drops files. Failures are
   shown honestly with retry, never faked as success.
8. Everything else is manual: Document and Others upload only when the
   user chooses; no surprise background upload of documents.
9. User can Create group and Create channel from inside TeleCloud, in
   addition to folder topics.
10. Update popup: when a newer release exists, an in-app popup offers
    the update (see UpdateChecker.kt).
11. Core storage is 6 forum GROUPS, never channels (see ARCHITECTURE.md).
12. A "TeleCloud" chat-folder tab groups the rooms inside Telegram itself.
13. TeleCloud logo is used as app icon and as the rooms' group photo.
14. Paid features are free: no paywall, no Pro upsell blocking features.
15. Motion must stay light: animations are welcome but APK size (MB) and
    runtime cost stay low; no heavy animation libraries for decoration.
16. Skill-follow, test, then release: every change follows the assigned
    skills, is tested, and only then released (see AGENTS.md, TESTING.md).

## 4. Scope — in
- Telegram phone login (country code + number, OTP, 2-Step Verification).
- 6 private forum-group rooms with one default topic each; user folders
  become topics inside the matching room.
- Auto-backup (Image/Video/Audio-Music, selectable), manual upload with
  auto-sort by type, folder upload to that folder's topic.
- Home, Files, Telegram, Search, Tools tabs (MainActivity `Tab` enum).
- Gallery, video player (subtitles, PiP), music player (mini-player,
  equalizer, background playback service), document/other viewers.
- People grouping (on-device face detection), encrypted Vault (PIN),
  recycle bin, ZIP/archive tools, storage analysis, duplicate/large/
  hidden scans, installed-app listing.
- In-app update popup; stable signing so updates install over old builds.

## 5. Scope — out
- No Bot API storage; no server of ours holding user files.
- No public/social features, no sharing marketplace, no ads.
- No channel-based storage rooms (channels only when user creates one).
- Desktop (`desktop/`) and Apple (`apple/`) trees are secondary; Android
  is the shipping product for this version.

## 6. Success criteria
- Fresh login creates/adopts exactly 6 forum groups (verified
  isChannel=false, isForum=true), one TeleCloud tab, logo photos set.
- Selected Image/Video/Audio-Music back up in background with zero
  duplicates and zero silent misses; status text is always truthful.
- Home matches the reference; header shows real Telegram name/profile.
- APK stays lean (arm64-v8a only) and installs over the previous version.
- Owner confirms on device; only then is a version called solved.

## 7. Risks
- Telegram flood-wait/rate limits during setup and mass backup.
- Old wrong rooms (channels from pre-v0.4.9 builds) must be adopted,
  migrated or cleaned only with creator+marker proof — never blind delete.
- Android background limits (battery optimisation) can delay backup;
  status must say so instead of pretending.
