# TeleCloud — Architecture

## 1. Stack
- Android, Kotlin, Jetpack Compose (Material 3), single module `:app`.
- Package/namespace `app.telecloud.cloud`, minSdk 26, targetSdk 34,
  compileSdk 36, Java/Kotlin target 17, arm64-v8a only (low MB).
- Telegram via official TDLib Java/JNI, built in CI from pinned upstream
  source; native libs packaged into the APK, not committed to git.
- WorkManager for background backup; ML Kit face detection on-device;
  commons-compress/junrar/xz for archives. No backend server of ours.

## 2. Code map (app/src/main/java/app/telecloud/cloud, ~44k lines)
- MainActivity.kt (7,412) — app root, 5 tabs, back stack, upload flow.
- TelegramStorage.kt (7,641) — rooms/topics, setup, adoption, cleanup,
  upload/download, routing. The storage brain.
- CloudFolders.kt (3,614) — Home dashboard, folders, create group/channel.
- UiTheme.kt (3,255) — palette, nav geometry, shared components.
- ToolsScreen.kt (2,627), ViewerScreens.kt (2,492), CloudScreens.kt
  (2,349), AutoSync.kt (2,180), LibraryScreens.kt (1,977),
  MusicPlayer.kt (1,663), Onboarding.kt (1,609), SettingsScreen.kt
  (1,430), PeopleGrouping.kt (1,193), EqualizerSheet.kt (1,082),
  TelegramClientManager.kt (1,025) — TDLib session/auth/own-chats.
- Small cores: VaultCrypto.kt, UpdateChecker.kt, SubtitleParser.kt,
  PlaybackService.kt, PlayerMenus.kt, BackdropBlur.kt,
  TelegramApiCredentialsStore.kt.

## 3. Storage model (locked)
- One "TeleCloud" chat-folder tab in Telegram where Telegram allows it.
- 6 private forum supergroups ("rooms"), never channels:
  TeleCloud Photos, Videos, Audio, Documents, Others + All Backup.
  Sectors shown to the user: All / Image / Video / Audio-Music /
  Document / Others.
- Each room has exactly one default topic named for its sector; each
  user folder becomes its own topic inside the matching room.
- Folder from a sector screen belongs to that sector; a generic folder
  locks to the sector of its first uploaded file.
- Manual upload auto-sorts by type into the sector room's default
  topic; uploading inside a folder goes to that folder's topic.
- Auto-backup collects in All Backup; copy to a folder uses
  forwardMessages(sendCopy=true) — no "forwarded from", original stays.
- Photos/videos always sent as documents: no Telegram compression.

## 4. Forum-group creation (channel bug root fix, v0.4.9)
Direct supergroup creation produced channels on device, so it is banned.
ForumGroupCreation pins IS_CHANNEL=false, IS_FORUM=true, forum
tabs/sidebar off. ForumGroupCreator path, verified after every step:
CreateNewBasicGroupChat -> SetChatDescription (marker) ->
UpgradeBasicGroupChatToSupergroupChat -> ToggleSupergroupIsForum ->
SetChatDescription. Chat id is persisted the moment it exists so a
flood-wait/killed process resumes the same chat instead of duplicating.
If any step proves a channel: stop, never label it a group, delete only
when history is proven service-messages-only, else keep for migration.
TeleCloudGroupCreationTest bans the direct path in main sources.

## 5. Own-chats rule
OwnTelegramChats (TelegramClientManager.kt) includes a group/channel
only when the signed-in user is its creator; TeleCloud rooms are
separated by id/title/marker. Other people's chats never become storage.

## 6. Background backup
AutoSyncWorker (CoroutineWorker) + AutoSyncScheduler + boot/package-
replaced receiver. Selected Image/Video/Audio-Music back up always in
background; BackupMode = Wi-Fi only / Wi-Fi + mobile / Charging only.
Dedupe by namespaced MediaStore ids + SHA-256 hashes. >2 GB files are
marked too-large with name/size and retried only on user tap. No Saved
Messages fallback for backup: if All Backup is not ready, status says
setup is needed and nothing uploads to the wrong place.

## 7. Threading and honesty
TDLib callbacks are delivered on the main thread; every callback reports
the real TDLib result (StorageResult Success/Failure with Telegram's
message). Flood-wait handling (TelegramFloodWait), setup retry
(AutoSetupRetry), half-finished room adoption (HalfFinishedRoom) and
duplicate cleanup (DuplicateGroupCleanup) are separate testable objects.

## 8. Other trees
`desktop/` (Node) and `apple/` (Swift Package) exist but Android is the
shipping target; `replica/` holds UI-match audit notes, not runtime code.

## v0.5.4
ShareLinks.kt (Telegram message/invite links, QR via ZXing core), Quality.kt (TcSpacing/TcLog/PinSecurity/PinLockout). Deep link telecloud://share.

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
