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

## v0.5.4
Link + QR for files/folders, PIN lockout, People Uncertain, all archive formats, haptics/spacing, tests/logging, motion audit.
QR scanner: top Scan option in Link + QR sheet, Camera2 + ZXing decode, graceful camera permission, result opens in app.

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

## v0.5.6 What's new hub
- Tools > What's new is a hub like the UI file: dark hero, feature/group/
  library/micro-motion stats, five group cards (Smart & albums, Organise,
  Share & transfer, Media tools, Backup & safety); tapping a card expands
  its working tools in place, sheets close back onto the hub.
- Previous 10+10 are all reachable from the hub, including duplicates,
  large files, recycle bin (trash restore) and the new home-screen widget
  shortcut (AppWidgetProvider, pin request where supported).
- 20 more on-device ideas in Tools > More ideas: backup schedule planner,
  mobile data cap, storage forecast, upload estimator, cache cleaner,
  battery advisor, network checker, storage info, size converter, password
  generator, text hash, quick note, expense quick add, backup/restore
  checklists, link checker, colour palette, date planner, clipboard clear,
  haptic test. No new library, no API.
- Not device-verified until owner confirms on Mi 11 Lite.

## v0.5.7 Nearby Share
TeleCloud app-to-app Nearby Share: NSD discovery on same Wi-Fi, receiver Accept/Decline, 64 KB streaming for big files, progress with speed, .part resume from receiver offset, Bluetooth/Wi-Fi/Location + runtime permission prompts. Saved to Download/TeleCloudNearby. Not device-verified until owner confirms on Mi 11 Lite with a second phone.

## v0.5.8 approved UI preview
- Tools order Clean up, Files, More tools, Smart tools as list rows (no card grid, no New here/What's new labels); counts Smart & albums 6, Organise 12, Share & transfer 7 incl. Nearby Share, Media tools 5, Backup & safety 13, More ideas 21, Future lab 25. Previous glass/neumorphism feel and smooth animation kept. Album place/date cards match UI with no side shadow. QA: static button/action dispatch audit + CI build; device test by Rafsan pending.
## v0.5.9 count match
- Smart tools counts now match UI preview in APK: Organise 12 (Archive old files added), Backup & safety 13 (Dark schedule, Fingerprint app lock, File history added); other counts unchanged. Device test by Rafsan pending.

## v0.6.0 bot download + auto subtitle
- Bot download link: owner's own bot backend (server/telecloud_bot.py, stdlib only, BOT_TOKEN/OWNER_ID env, token never in app). App forwards file to bot + TCREG code; anyone with t.me/<bot>?start=<code> downloads from bot. Owner must create bot via BotFather and keep server running; revoke by deleting sqlite row.
- Auto subtitle: embedded text track extraction to timed .srt; otherwise device on-device speech recognizer (Android 12+ explicit, Bangla/English, mic, language pack depends on device, accuracy varies) with manual fallback. No API, no bundled model, APK MB low.
- Device test by Rafsan pending; not solved until he confirms on Mi 11 Lite.

- v0.6.7: owner removed backup folder toggles (backup stays on, all folders for enabled Photos/Videos/Music) and the safe startup gate (app opens directly, normal init; crash log handler kept for diagnosis). Device test by Rafsan pending.

- v0.6.8: owner removed More ideas Colour palette, Date planner, Clipboard clear, Haptic test, Link checker and Backup/Restore checklist (20 to 13 small tools, count updated). Includes v0.6.7 removals. Device test pending.
- v0.6.9: Tools header counts match HTML UI file (Clean up 3, Files 5 = Downloads/Hidden files/Compress/Extract/Apps, More tools 3, Smart tools 7); feature rows beyond the Files card moved into Smart tools groups (Organise 16, Media tools 9, Backup & safety 14, Smart & albums 6, Share & transfer 7) and Widget shortcut is the 14th More ideas tool, so no selected feature is unreachable (ToolsCountsTest). Robolectric screenshot suite 26/26 PASS, pair-tools regenerated showing Files 5. Device test by Rafsan pending; not solved until he confirms on Mi 11 Lite.
- v0.7.0: Tools sections expanded exactly as HTML UI file (Clean up 3, Files 5, More tools 3, Smart tools 7 group rows, all cards open, plain seclabels, no collapsed headers/chevrons); ToolCard HTML metrics (radius 30, padding 18/6, row 72, pale icon 48, title 17.5, subtitle 13.5, divider inset 63). Screenshot test + CI verify; device test by Rafsan pending, not solved until he confirms on Mi 11 Lite.
- v0.7.1: Home card exact final HTML (TeleCloud logo/title, Connected to Telegram green dot, right file/folder counts, Upload/Folder/refresh pills; 50dp circular profile); OTP animation translated 1:1 from HTML JS (digit drop/lift, half bloom/tip, checking join/band/notch, success fold/pour/tick/ring, failure seam/bang); one group per account reuse: exact-title group/basic group created by signed-in account is adopted/resumed even if marker missing, channels still need marker, so no duplicate group/backup. Screenshot test + CI verify; device test pending.
- v0.7.2: folder cards one fixed size everywhere (154dp, HTML .fcard 142 wide/padding 15/glyph 44, 2-line name reserved; Home, New folder, Cloud root, subfolders; 1-line and 2-line names same height, screenshot-verified). Backup dedupe: same file never again - local SHA-256 set committed durably, auto-backup caption carries TeleCloud-SHA256 hash, and each run reads All Backup + room histories (caption hashes + legacy name+size) so reinstall/login or a timed-out upload cannot re-upload the same file. Link + QR crash fixed and nav overlap fixed for all sheets: TcBottomSheet hosts its own dialog window (overlays bottom nav, never composed inside a lazy list). Tools sections (Smart & albums, Organise, Share & transfer, Media tools, Backup & safety) open a separate screen like Files, back returns to Tools/section. Tests + CI verify; device test pending.

- v0.7.3: QR code now shows right away. Folder Link + QR auto-creates the invite link when the sheet opens (once per open, revoke does not recreate); file Link + QR falls back to the members-only https://t.me/c/<id>/<message> link when TDLib returns no public message link, so the QR always renders; viewer link state is keyed by file and error state has Try again; QR tools hint in English until WiFi/contact details are typed; QR-unavailable state shows English text. All app UI text is English (verified: no Bangla strings in app source/resources). Tests: privateMessageLink unit test + QR bitmap/sheet screenshot test. Device test pending, not solved until owner confirms on Mi 11 Lite.
- v0.7.3 bottom nav: opaque fill, no backdrop blur and no neumorphic blurred shadow (shadowScale 0), so no blur strip spills above the nav; content bottom padding 116dp (184dp with mini player) clears the 64dp nav + 12dp margin; sheets overlay nav in their own dialog window.
