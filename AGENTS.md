# TeleCloud — Agents and Working Rules

## 1. Who does what
- Owner (Rafsan): gives direction once; approves contact/publish/spend/
  delete/account decisions; confirms builds on his Mi 11 Lite.
- CEO agent (Rumi): plans, splits work by sector, briefs each worker
  with exact job + skills, verifies output, reports done/not-done/
  remaining with a file or link. Owner must not have to re-explain
  standing rules.
- Sector workers: storage/TDLib, UI/Home, backup, player/viewers,
  tools, QA/release. Each worker uses ALL skills assigned to its sector.

## 2. Skill Follow Gate (mandatory, every task)
1. Before building: pick matching skills by sector and actually read
   their SKILL.md files in that turn — never from memory alone.
2. Write the checklist first: worker, sector, skill, where it is used.
3. Build only within the exact instruction scope; no widened scope,
   no bundled redesign inside a bug fix.
4. After building: self-QA against the checklist and the owner's exact
   instruction (counts recounted from filesystem, mobile/scroll/
   alignment/controls where relevant).
5. Delivery report shows the skill checklist with QA pass/fail per
   item. No "done" until the checklist passes; unchecked = said plainly.
6. Flow is always: skill-follow -> test -> release. Never release first.

## 3. Locked TeleCloud rules for every worker
- 6 forum GROUPS are the storage core, never channels; direct
  supergroup creation is banned (TeleCloudGroupCreationTest).
- Only own created groups/channels + TeleCloud folders show.
- Header = Telegram name/profile. Home = reference black card +
  Upload/Folder/Sync-folder cards + New. Do not redesign.
- Background auto-backup: selected Image/Video/Audio-Music, always,
  all data no miss, dedupe, honest status. Document/Others manual.
- Sector topics: All/Image/Video/Audio-Music/Document/Others.
- Select options on every list. Create group + Create channel exist.
- Update popup on new version. TeleCloud tab + logo everywhere.
- Paid features free. Motion light, APK MB low (arm64 only).
- Change only what was named; restore reference UI if a fix drifts it.
- Never call a fix solved on build success alone: solved = installs
  and works on the owner's device and he confirms.

## 4. Safety gates (ask owner first)
Contacting anyone, publishing, spending, deleting (cloud data, rooms,
repos), opening accounts, quoting prices. Destructive Telegram actions
additionally need creator+marker+exact-title+forum proof in code.

## 5. Secrets
API id/hash, keystore and passwords live only in CI secrets / secure
vault. Never in source, docs, logs, chat or commits. Report credential
checks by result only, never by value.

## 6. Docs rule
Every project keeps these 15 docs with real content, updated in the
same change that makes them stale: PRD, DESIGN, ARCHITECTURE,
DATABASE, API, AGENTS, README, PLAN, SETUP, FEATURES, AUTH_SECURITY,
MCP, INTEGRATIONS, TESTING, DEBUGGING. Missing/stub doc = not done.
CEO verifies all 15 before reporting done.

## 7. Code audits after finishing
Run and report: knip, jscpd, madge, vite-bundle-visualizer, react-scan
(where applicable to the tree touched), plus the 48 app-quality checks
(SECURE first) and App Design Playbook 10 checks with pass/fail.

## v0.5.4
v0.5.4 scope locked rules unchanged; micro 10 report each release.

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

## v0.6.1 crash hardening
- Owner reported v0.6.0 crash on Mi 11 Lite (no logcat; static diagnosis).
- ML Kit auto-init provider removed; OCR/face initialize ML Kit lazily and guarded on first use. EmojiCompat startup initializer removed. largeHeap enabled. TDLib init deferred 700ms and auto-sync scheduling 1200ms after first frame. Uncaught-exception handler records last_crash.txt for diagnosis. Not device-verified until owner confirms.

## v0.6.2 safe startup
- Owner reported v0.6.1 still crashes same on Mi 11 Lite; earlier builds opened. Bisect: crash began v0.5.4 (Tools sheets/OCR), bundled OCR native lib added v0.5.5.
- SafeStartupGate opens first with no full-app composition; heavy init (TDLib auto-init, auto-sync, MediaStore observer, app lock) only after user taps Open. Safe mode keeps heavy init off and removes all glass blur (backdrop recording, window blur, frosted RenderEffect); normal blur radius reduced 14dp to 8dp.
- Previous crash log (last_crash.txt) shown on startup screen with safe-mode option.
- WorkManager/ProfileInstaller startup initializers removed; WorkManager initializes lazily on first use. Not device-verified until owner confirms.

## v0.6.3 foreground service crash fix
- Exact device crash log: WorkManager SystemForegroundService foregroundServiceType 0x1 (dataSync, requested by AutoSyncWorker) was not a subset of manifest 0x0. App manifest now merges SystemForegroundService with foregroundServiceType=dataSync; regression test ForegroundServiceManifestTest pins it.
- Safe startup gate no longer blocks normal opens: it only appears when a previous crash log exists; otherwise the app opens directly. Safe mode remains available from the crash screen.
- Not device-verified until owner confirms on Mi 11 Lite.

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
