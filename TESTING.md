# TeleCloud — Testing

Rule: skill-follow, test, then release. A green build alone never
means solved; solved = owner confirms on his Mi 11 Lite.

## 1. Unit tests (app/src/test/java/app/telecloud/cloud)
Run with `gradle testDebugUnitTest` (JUnit 4). Current suites:
- TeleCloudGroupCreationTest — bans direct supergroup creation in
  main sources; pins isChannel=false, isForum=true, creation steps.
- OwnTelegramChatsTest — only creator groups/channels are included.
- StorageAdoptionTest — room adoption verdicts (title+marker+creator
  +forum proof; half-finished rooms; duplicate cleanup guards).
- AutoBackupGateTest — backup gating by kind/mode/permission/login.
- AutoSetupRetryTest — setup retry resumes persisted chat, no dupes.
- TelegramFloodWaitTest — flood-wait parsing and wait handling.
- VaultCryptoTest — envelope encryption, wrong PIN, tamper/truncation.
- SubtitleParserTest — cue parsing edge cases.
- UpdateCheckerTest — version parsing/isNewer for the update popup.
- PeopleGroupingTest — face-group merge/name/cannot-link logic.
Pure cores (ForumGroupCreation, VaultCrypto, SubtitleParser,
UpdateChecker parsing) are JVM-testable by design; keep them that way.

## 2. CI verification (.github/workflows/android.yml)
Every push/PR: TDLib build, APK build, then verify package name,
signing certificate and TDLib native ABIs before uploading the
artifact. A failed verify step blocks the release asset.

## 3. Device test checklist (before any release is called done)
1. Fresh install: onboarding, login OTP + 2SV, header shows Telegram
   name/profile, Home black card + Upload/Folder/Sync-folder + New.
2. Setup: exactly 6 rooms, all forum GROUPS with topics (open each in
   Telegram), TeleCloud tab present, logo photos set, no duplicates
   after kill/retry mid-setup.
3. Own-chats: other people's groups/channels do not appear; own
   created group + channel do; create group/channel from app works.
4. Backup: select Image/Video/Audio-Music, close app, add media,
   confirm background upload, original quality, zero duplicates on
   re-run/reboot, counts match (all data, no miss), Document/Others
   do not auto-upload. Modes Wi-Fi/mobile/charging respected.
5. Manual: upload each sector type, auto-sort correct; folder upload
   lands in folder topic; select options + batch actions work.
6. Players/viewers: video subtitles + PiP, music mini-player +
   background + equalizer, photo/document previews.
7. Vault: set PIN, lock/unlock, wrong PIN rejected, PIN change.
8. Update: popup appears for newer version; APK installs over the
   previous version without uninstall (stable signing).
9. Motion/MB: animations smooth on device, APK size recorded, no
   regression vs previous release.

## 4. Regression discipline
Every bug fix adds or updates a test where the logic is testable
(channel bug -> TeleCloudGroupCreationTest is the model). Counts in
reports are recounted from the filesystem, never copied from memory.
QA pass/fail per skill-checklist item goes in the delivery report.

## v0.5.4
ShareLinkQualityTest added; run testDebugUnitTest + assembleDebug before release; device checklist add QR scan, expiry, revoke, lockout.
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
- Archive tools: file save copy, ZIP/RAR/7z/TAR extract, compress, password ZIP, split into parts and merge parts in name order (Tools > File save · Split · Merge, Organise hub).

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

## v0.6.4 nav padding, thumbnails, Tools collapse
- Bottom-nav overlap: Files/Search/Saved/Cloud screens used fixed 112dp bottom padding; now tcScreenBottomPadding() (116, or 184 while mini player shows) so last rows clear the floating nav. Tools screens use the same instead of fixed 184.
- Image/video thumbnails: Files list+grid showed icons only. loadThumbnailBitmap now falls back from MediaStore loadThumbnail (content URIs only) to sampled decode and MediaMetadataRetriever first frame for file:// Internal Storage URIs; Files rows/tiles render the real thumbnail with a play badge on videos, icon only while loading/undecodable.
- Tools too long: Clean up / Files / More tools / Smart tools groups start collapsed with count + chevron headers, one group open at a time, smooth expand/collapse; order, counts and actions unchanged.
- Not device-verified until owner confirms on Mi 11 Lite.

- v0.6.5: in-app document viewer (PDF/text/code, UI-file pager/zoom/share/star), Starred files list/grid (device+cloud+folders), Vault recovery key (create/copy/regenerate + forgot-PIN reset), Gallery viewer same-day scope, People scan all photos in 300-batches (no 300 cap).

- v0.6.6: bottom nav backdrop blur removed (opaque glass), backup toggles UI switch 54x32/48dp rows, folder toggles collapsed; extra-options audit in your_files/telecloud-extra-options-audit.md.

- v0.6.7: owner removed backup folder toggles (backup stays on, all folders for enabled Photos/Videos/Music) and the safe startup gate (app opens directly, normal init; crash log handler kept for diagnosis). Device test by Rafsan pending.

- v0.6.8: owner removed More ideas Colour palette, Date planner, Clipboard clear, Haptic test, Link checker and Backup/Restore checklist (20 to 13 small tools, count updated). Includes v0.6.7 removals. Device test pending.

## Emulator alternative: Robolectric screenshots (2026-12-30)
- Local machine has no /dev/kvm and the APK is arm64-only, so no local emulator. Alternative implemented: Robolectric 4.14.1 native-graphics screenshot tests (`ScreenshotRobolectricTest`) render real Compose screens (Onboarding, AutoSyncCard) on the JVM at 390x844dp xxhdpi and save PNGs to `app/build/screenshots/`; compared against headless-Chromium screenshots of the HTML UI file.
- Run: `bash ~/workspace/tools/android-build/run-robo.sh` (syncs scratch, MLKit text-recognition stubbed locally only, offline android-all jars in `~/workspace/tools/android-build/robo-deps`). In CI, `testDebugUnitTest` downloads normally; the workflow does not run unit tests yet (workflow-file push is blocked by connector scope, owner/web edit needed to add the step).
- GitHub Actions emulator (reactivecircus/android-emulator-runner) is possible on ubuntu runners (KVM) but needs an x86_64 TDLib build + abi filter change; Robolectric covers UI compare without that. Neither replaces Mi 11 Lite device confirmation.
- Result 2026-12-30: BUILD SUCCESSFUL, both screenshots non-blank; onboarding matches HTML layout/copy (app shows final "Backed up 3/3", HTML shot mid-animation "Backing up 1/3"; HTML mock status bar absent in app as intended).
- Expanded 2026-12-30 to all main sectors (26 tests): onboarding, splash, Home disconnected/connected, Files, Telegram landing, phone, code, twofa, Cloud root, Saved (cloud home state), Overview, Cloud gallery, Search, Cloud search, Tools, Gallery, Music, Now playing, People, Starred, Settings, Vault settings, Photo viewer, Doc viewer, AutoSync card. Each screen composed with the same floating bottom nav MainActivity overlays (hidden on NO_NAV sectors); activity destroyed after each render or later screens draw blank. HTML pairs at same 390x844 viewport via Playwright headless Chromium, side-by-side sheets in `your_files/telecloud-screenshot-compare-2026-12-30/`, verdicts in `your_files/telecloud-screenshot-compare-report-2026-12-30.md`.
- Result: 26/26 PASS (BUILD SUCCESSFUL). Fixes from compare: code/2FA icon tile blue gradient (HTML rendered cascade), Paste/Resend ink colour (Material purple leak), Home vault subtitle one line, photo viewer bottom label clipping, doc viewer "1 page", Overview "Linked chats" label, and a real crash guard: `Environment.isExternalStorageManager()` can throw (found via Files screenshot) so `hasFullStorageAccess` is runCatching-wrapped.
- Known remaining HTML gaps (not faked): the "* tools" extra sections HTML places at the bottom of Search/Cloud search/Starred/Vault settings/Doc viewer/People/Music are not in the app screens (those tools live in the Tools hub); Home dark card + coloured library icons and collapsed Tools groups are owner-directed deviations kept as-is. Permission/empty states (Gallery/Music/People) and sample-data counts differ by state, not layout. Not device-verified; APK not built in this pass, owner confirmation on Mi 11 Lite still required.
- v0.6.9: Tools header counts match HTML UI file (Clean up 3, Files 5 = Downloads/Hidden files/Compress/Extract/Apps, More tools 3, Smart tools 7); feature rows beyond the Files card moved into Smart tools groups (Organise 16, Media tools 9, Backup & safety 14, Smart & albums 6, Share & transfer 7) and Widget shortcut is the 14th More ideas tool, so no selected feature is unreachable (ToolsCountsTest). Robolectric screenshot suite 26/26 PASS, pair-tools regenerated showing Files 5. Device test by Rafsan pending; not solved until he confirms on Mi 11 Lite.
- v0.7.0: Tools sections expanded exactly as HTML UI file (Clean up 3, Files 5, More tools 3, Smart tools 7 group rows, all cards open, plain seclabels, no collapsed headers/chevrons); ToolCard HTML metrics (radius 30, padding 18/6, row 72, pale icon 48, title 17.5, subtitle 13.5, divider inset 63). Screenshot test + CI verify; device test by Rafsan pending, not solved until he confirms on Mi 11 Lite.
- v0.7.1: Home card exact final HTML (TeleCloud logo/title, Connected to Telegram green dot, right file/folder counts, Upload/Folder/refresh pills; 50dp circular profile); OTP animation translated 1:1 from HTML JS (digit drop/lift, half bloom/tip, checking join/band/notch, success fold/pour/tick/ring, failure seam/bang); one group per account reuse: exact-title group/basic group created by signed-in account is adopted/resumed even if marker missing, channels still need marker, so no duplicate group/backup. Screenshot test + CI verify; device test pending.
- v0.7.2: folder cards one fixed size everywhere (154dp, HTML .fcard 142 wide/padding 15/glyph 44, 2-line name reserved; Home, New folder, Cloud root, subfolders; 1-line and 2-line names same height, screenshot-verified). Backup dedupe: same file never again - local SHA-256 set committed durably, auto-backup caption carries TeleCloud-SHA256 hash, and each run reads All Backup + room histories (caption hashes + legacy name+size) so reinstall/login or a timed-out upload cannot re-upload the same file. Link + QR crash fixed and nav overlap fixed for all sheets: TcBottomSheet hosts its own dialog window (overlays bottom nav, never composed inside a lazy list). Tools sections (Smart & albums, Organise, Share & transfer, Media tools, Backup & safety) open a separate screen like Files, back returns to Tools/section. Tests + CI verify; device test pending.

- v0.7.3: QR code now shows right away. Folder Link + QR auto-creates the invite link when the sheet opens (once per open, revoke does not recreate); file Link + QR falls back to the members-only https://t.me/c/<id>/<message> link when TDLib returns no public message link, so the QR always renders; viewer link state is keyed by file and error state has Try again; QR tools hint in English until WiFi/contact details are typed; QR-unavailable state shows English text. All app UI text is English (verified: no Bangla strings in app source/resources). Tests: privateMessageLink unit test + QR bitmap/sheet screenshot test. Device test pending, not solved until owner confirms on Mi 11 Lite.
- v0.7.3 bottom nav: opaque fill, no backdrop blur and no neumorphic blurred shadow (shadowScale 0), so no blur strip spills above the nav; content bottom padding 116dp (184dp with mini player) clears the 64dp nav + 12dp margin; sheets overlay nav in their own dialog window.
