# TeleCloud — Database and Local Storage

## 1. Principle
There is no TeleCloud server database. The user's Telegram account is
the cloud database (6 forum groups + topics + messages-as-files).
On-device state is small: SharedPreferences stores, the TDLib database,
and encrypted Vault files. No Room/SQLite app database is used.

## 2. Cloud "schema" (Telegram side)
- Room = private forum supergroup (Photos/Videos/Audio/Documents/
  Others/All Backup), description carries a TeleCloud marker used for
  adoption/cleanup proof, photo = TeleCloud logo.
- Topic = sector default topic, or one user folder inside its room.
- File = one message with a document attachment (original quality).
  Listing = paginated topic history (HistoryPaging, batches of 100).
- Identity proof for any destructive action: exact title + description
  marker + signed-in user is creator + isForum group. Without all four,
  nothing is deleted or adopted as a room.

## 3. On-device SharedPreferences stores (MODE_PRIVATE)
- `telecloud_storage` — room/topic layout mapping (StorageLayout).
- `telecloud_cloud_folders` — TeleCloudFolder list as JSON (id, name,
  colour, parent, category, chatKind topic/group/channel, starred).
- `telegram_cloud_folders` — Telegram-side folder/tab bookkeeping.
- `telecloud_autosync` — backup toggle, BackupMode, selected kinds
  (backup_photos/videos/music), uploaded ids/hashes, too-large list,
  last status/sync time, failure details. Toggle persists; an explicit
  OFF is respected, never silently flipped.
- `telecloud_telegram_credentials` — credential store metadata only;
  API id/hash themselves are build-time injected (see API.md).
- `telecloud_app_settings`, `telecloud_tool_settings`,
  `telecloud_tools`, `telecloud_onboarding` — UI/app/tool settings.
- `telecloud_music` — player queue/state; `telecloud_people` — People
  grouping names/covers/cannot-link decisions; `telecloud_vault` —
  vault setup state (never the PIN or plaintext key);
  `telecloud_recycle_bin`, `telecloud_media_stars`,
  `telecloud_folder_file_stars` — bin and star state.

## 4. TDLib database
TDLib keeps its own local database (session, chats, files cache). Its
encryption key is generated locally and wrapped with Android Keystore.
Deleting app data signs the user out locally; cloud files remain in
Telegram and are re-adopted on next login via marker+creator proof.

## 5. Vault files (VaultCrypto.kt)
- Random 256-bit Vault Master Key encrypts files (AES-256-GCM,
  64 KiB chunks, AAD binds header/index/final-flag).
- VMK is wrapped by a PIN-derived key: PBKDF2-HmacSHA256, 600,000
  iterations, 16-byte random salt. Wrong PIN fails GCM tag.
- On disk: random filename + `.tcv`; real name exists only inside the
  encrypted first chunk. PIN change re-wraps the VMK only.

## 6. Dedupe and integrity data
Auto-backup stores namespaced MediaStore ids (`i:<id>`, `v:<id>`, audio
equivalent) plus SHA-256 content hashes, so re-runs, reboots and
reinstalls with restored prefs never upload the same file twice, and
"all data, no miss" can be audited against counts (AutoSyncCounts).

## 7. Backup of local state
`android:allowBackup="false"` — app data is not auto-backed-up to
Google, so session/Vault material never leaves the device that way.
Cloud recovery path is Telegram itself: log in, rooms are re-adopted.

## v0.5.4
ShareLinkStore prefs telecloud_share_links (title/url/chatId/kind/expiry). Pin guard prefs telecloud_pin_guard_*.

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
