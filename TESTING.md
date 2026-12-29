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
