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
- Archive tools: file save copy, ZIP/RAR/7z/TAR extract, compress, password ZIP, split into parts and merge parts in name order (Tools > File save · Split · Merge, Organise hub).
- Future lab: 25 futuristic ideas in Tools with honest Working/Partial/Needs-device-or-backend status; summarizer and time-capsule note work locally, the rest are labelled partials, never faked.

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

- v0.6.5: in-app document viewer (PDF/text/code, UI-file pager/zoom/share/star), Starred files list/grid (device+cloud+folders), Vault recovery key (create/copy/regenerate + forgot-PIN reset), Gallery viewer same-day scope, People scan all photos in 300-batches (no 300 cap).

- v0.6.6: bottom nav backdrop blur removed (opaque glass), backup toggles UI switch 54x32/48dp rows, folder toggles collapsed; extra-options audit in your_files/telecloud-extra-options-audit.md.

- v0.6.7: owner removed backup folder toggles (backup stays on, all folders for enabled Photos/Videos/Music) and the safe startup gate (app opens directly, normal init; crash log handler kept for diagnosis). Device test by Rafsan pending.

- v0.6.8: owner removed More ideas Colour palette, Date planner, Clipboard clear, Haptic test, Link checker and Backup/Restore checklist (20 to 13 small tools, count updated). Includes v0.6.7 removals. Device test pending.
- v0.6.9: Tools header counts match HTML UI file (Clean up 3, Files 5 = Downloads/Hidden files/Compress/Extract/Apps, More tools 3, Smart tools 7); feature rows beyond the Files card moved into Smart tools groups (Organise 16, Media tools 9, Backup & safety 14, Smart & albums 6, Share & transfer 7) and Widget shortcut is the 14th More ideas tool, so no selected feature is unreachable (ToolsCountsTest). Robolectric screenshot suite 26/26 PASS, pair-tools regenerated showing Files 5. Device test by Rafsan pending; not solved until he confirms on Mi 11 Lite.
- v0.7.0: Tools sections expanded exactly as HTML UI file (Clean up 3, Files 5, More tools 3, Smart tools 7 group rows, all cards open, plain seclabels, no collapsed headers/chevrons); ToolCard HTML metrics (radius 30, padding 18/6, row 72, pale icon 48, title 17.5, subtitle 13.5, divider inset 63). Screenshot test + CI verify; device test by Rafsan pending, not solved until he confirms on Mi 11 Lite.
- v0.7.1: Home card exact final HTML (TeleCloud logo/title, Connected to Telegram green dot, right file/folder counts, Upload/Folder/refresh pills; 50dp circular profile); OTP animation translated 1:1 from HTML JS (digit drop/lift, half bloom/tip, checking join/band/notch, success fold/pour/tick/ring, failure seam/bang); one group per account reuse: exact-title group/basic group created by signed-in account is adopted/resumed even if marker missing, channels still need marker, so no duplicate group/backup. Screenshot test + CI verify; device test pending.
- v0.7.2: folder cards one fixed size everywhere (154dp, HTML .fcard 142 wide/padding 15/glyph 44, 2-line name reserved; Home, New folder, Cloud root, subfolders; 1-line and 2-line names same height, screenshot-verified). Backup dedupe: same file never again - local SHA-256 set committed durably, auto-backup caption carries TeleCloud-SHA256 hash, and each run reads All Backup + room histories (caption hashes + legacy name+size) so reinstall/login or a timed-out upload cannot re-upload the same file. Link + QR crash fixed and nav overlap fixed for all sheets: TcBottomSheet hosts its own dialog window (overlays bottom nav, never composed inside a lazy list). Tools sections (Smart & albums, Organise, Share & transfer, Media tools, Backup & safety) open a separate screen like Files, back returns to Tools/section. Tests + CI verify; device test pending.

- v0.7.3: QR code now shows right away. Folder Link + QR auto-creates the invite link when the sheet opens (once per open, revoke does not recreate); file Link + QR falls back to the members-only https://t.me/c/<id>/<message> link when TDLib returns no public message link, so the QR always renders; viewer link state is keyed by file and error state has Try again; QR tools hint in English until WiFi/contact details are typed; QR-unavailable state shows English text. All app UI text is English (verified: no Bangla strings in app source/resources). Tests: privateMessageLink unit test + QR bitmap/sheet screenshot test. Device test pending, not solved until owner confirms on Mi 11 Lite.
- v0.7.3 bottom nav: opaque fill, no backdrop blur and no neumorphic blurred shadow (shadowScale 0), so no blur strip spills above the nav; content bottom padding 116dp (184dp with mini player) clears the 64dp nav + 12dp margin; sheets overlay nav in their own dialog window.
