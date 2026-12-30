# TeleCloud — Debugging

## 1. First checks (any bug)
Record: app version/versionCode, device + Android version, exact
screen, steps, expected vs actual, screenshot/video. Check whether
the build was signed with the stable key and whether TDLib native
libs are present (CI verify step). Never paste secrets, OTP codes,
Vault PIN or API credentials into a bug report.

## 2. Rooms became channels / topics missing
Root cause historically: direct supergroup creation (channel path).
Current code bans it (ForumGroupCreation + TeleCloudGroupCreationTest)
and creates basic group -> upgrade -> ToggleSupergroupIsForum with
verification per step. If a channel room is found: it is kept for
migration unless history is proven service-messages-only; do not
delete manually in Telegram before checking adoption/cleanup state
(TelegramStorage: HalfFinishedRoom, DuplicateGroupCleanup,
TeleCloudAdoption). Check exact title, description marker, creator.

## 3. Duplicate rooms/groups after setup retry
Cause: chat id not persisted before flood-wait/kill. Current code
persists the id the moment CreateNewBasicGroupChat returns and again
after upgrade. If duplicates exist, cleanup may remove only proven
TeleCloud duplicates (title+marker+creator+forum); user folders and
own groups are guarded by id. Verify counts before/after in Telegram.

## 4. Auto-backup not running / files missing
Check in order: backup toggle ON (explicit OFF is respected), kinds
selected (Image/Video/Audio-Music), media permission granted (incl.
selected-photos limits), Telegram login valid, All Backup room is a
forum group with its topic, BackupMode (Wi-Fi only/charging) vs
current state, battery optimisation killing WorkManager, flood-wait
status text, too-large (>2 GB) list. Dedupe ids/hashes in
`telecloud_autosync` explain "already backed up"; status text and
AutoSyncCounts are the source of truth — all data, no miss, and no
Saved Messages fallback ever.

## 5. Upload fails or lands in wrong place
Manual upload auto-sorts by type into the sector room default topic;
inside a folder it targets the folder topic regardless of type.
Generic folder locks to its first file's sector. Check room readiness
message ("rooms are not ready" -> Saved Messages fallback is for
manual upload only and is announced), file size vs 2 GB limit, and
Telegram's exact error in the failure callback — never guess.

## 6. Login problems
Wrong country code, OTP expiry, 2SV password, flood-wait on auth,
missing API credentials in a local build (BuildConfig defaults are
empty without env/CI secrets), TDLib DB corruption (clear app data
signs out locally; rooms re-adopt after login). Email verification /
new registration are known follow-ups, not silent failures.

## 7. Update popup / install-over fails
Popup source: version in app/build.gradle.kts on main + latest GitHub
release asset (UpdateChecker). Install-over refusal usually means
signing mismatch (stable keystore env absent in that build) — check
CI signing step and certificate verify output before uninstalling;
uninstall clears local session/Vault state.

## 8. UI drift, motion, size
Compare against the reference Home (black card, Upload/Folder/
Sync-folder, New; Telegram name/profile header). Restore reference
layout instead of patching around drift. Motion jank: check
AppSettings.animations, backdrop blur cost, list recomposition.
APK MB growth: check ABI filters (arm64-v8a only), ML Kit/native lib
changes, bundled assets; motion must stay light and low-MB.

## v0.5.4
TcLog event codes only, redacted; QR/link failures surface exact Telegram error in sheet.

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

## v0.6.1 crash hardening
- Owner reported v0.6.0 crash on Mi 11 Lite (no logcat; static diagnosis).
- ML Kit auto-init provider removed; OCR/face initialize ML Kit lazily and guarded on first use. EmojiCompat startup initializer removed. largeHeap enabled. TDLib init deferred 700ms and auto-sync scheduling 1200ms after first frame. Uncaught-exception handler records last_crash.txt for diagnosis. Not device-verified until owner confirms.

## v0.6.2 safe startup / crash log
Startup shows SafeStartupGate before composing the full app. If last_crash.txt exists it is displayed; Open in safe mode disables TDLib auto-init, auto-sync scheduling, MediaStore observer, app lock and all glass blur. Normal Open enables heavy init after the tap. WorkManager initializes lazily via tcWorkManager().

## v0.6.3 crash log fix
- Symptom: app crashed, safe-startup screen showed RuntimeException starting androidx.work.impl.foreground.SystemForegroundService: foregroundServiceType 0x00000001 is not a subset of foregroundServiceType attribute 0x00000000.
- Cause: AutoSyncWorker.getForegroundInfo() passes FOREGROUND_SERVICE_TYPE_DATA_SYNC, but the library service element declared no foregroundServiceType.
- Fix: app AndroidManifest merges androidx.work.impl.foreground.SystemForegroundService with android:foregroundServiceType="dataSync" (FOREGROUND_SERVICE_DATA_SYNC permission already declared). ForegroundServiceManifestTest guards regression.
- Safe gate now only shows after a recorded crash; normal launch opens directly.

## v0.6.4 nav padding, thumbnails, Tools collapse
- Bottom-nav overlap: Files/Search/Saved/Cloud screens used fixed 112dp bottom padding; now tcScreenBottomPadding() (116, or 184 while mini player shows) so last rows clear the floating nav. Tools screens use the same instead of fixed 184.
- Image/video thumbnails: Files list+grid showed icons only. loadThumbnailBitmap now falls back from MediaStore loadThumbnail (content URIs only) to sampled decode and MediaMetadataRetriever first frame for file:// Internal Storage URIs; Files rows/tiles render the real thumbnail with a play badge on videos, icon only while loading/undecodable.
- Tools too long: Clean up / Files / More tools / Smart tools groups start collapsed with count + chevron headers, one group open at a time, smooth expand/collapse; order, counts and actions unchanged.
- Not device-verified until owner confirms on Mi 11 Lite.
- Sector audit fixes: splash touch block, nav ring removed + press .97, primer notification permission removed + media-only success, OTP no auto-submit, Tools analyzer double spacer, Gallery source chips auto-width + delete toast copy, Music/People search clears on close, EmptyState HTML size, Files search trim. Owner-directed extras kept (Home reference card, expanded auto-backup controls, full country list, create group/channel, People Uncertain, Tools collapse). Remaining audit items are larger sector rebuilds (doc viewer, starred files, recovery key, gallery viewer scope, cloud duplicate implementation) not in this release.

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
