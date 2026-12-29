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
