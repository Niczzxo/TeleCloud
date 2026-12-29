# TeleCloud — API

## 1. APIs used
TeleCloud has no public API of its own. It consumes:
1. Telegram MTProto via official TDLib (org.drinkless.tdlib.TdApi) —
   the real user-account client stack. Bot API is never used.
2. GitHub REST (read-only, unauthenticated) for the update popup.
3. Android platform APIs: MediaStore, Storage Access Framework,
   WorkManager, Keystore, ML Kit face detection (on-device).

## 2. Telegram API credentials
App-wide API ID/Hash are injected at build time from CI secrets into
BuildConfig (`TELEGRAM_API_ID`, `TELEGRAM_API_HASH` in
app/build.gradle.kts). Users never enter credentials; they sign in with
their own phone number, OTP and optional 2-Step Verification password.
Credential values never appear in source, docs, logs or chat.

## 3. TDLib surface actually used (by area)
- Auth: setTdlibParameters, checkAuthenticationPhoneNumber,
  checkAuthenticationCode, checkAuthenticationPassword, getMe.
- Rooms: CreateNewBasicGroupChat, UpgradeBasicGroupChatToSupergroupChat,
  ToggleSupergroupIsForum, SetChatDescription, SetChatPhoto,
  CreateForumTopic / edit topic, chat-folder (tab) create/update.
  Direct supergroup creation is banned (channel path, see
  ARCHITECTURE.md) and guarded by TeleCloudGroupCreationTest.
- Files: SendMessage with document input (original quality),
  GetChatHistory (paginated, topic-scoped), DownloadFile, DeleteMessages,
  ForwardMessages(sendCopy=true) for All Backup -> folder copies.
- Chats: GetChats, GetChat, GetSupergroup, member status checks for
  the own-created-groups/channels rule (creator proof).
- TdApi objects are built via default constructor + field assignment
  where constructor arity varies across TDLib versions.

## 4. Internal API contracts (Kotlin)
- TelegramStorage: setup/adopt rooms, ensureFolderTopic,
  updateFolderTopicAppearance, upload with UploadProgress
  (UPLOADING/DONE/FAILED), list topic files (StorageFilePage),
  copy/delete/star. Results are StorageResult<T>; callbacks on main
  thread; failures carry Telegram's real message.
- TelegramClientManager / TelegramClientHub: single TDLib client,
  TelegramAuthUiState flow, own-chats listing, create group/channel.
- AutoSyncStore/AutoSyncScheduler/BackupGate: backup state machine;
  exactly three BackupModes; Sync-now forces one run.
- UpdateChecker: parseVersionParts/isNewer pure functions (unit
  tested); download via FileProvider + REQUEST_INSTALL_PACKAGES flow.

## 5. GitHub update check
Source of truth for newest version: versionName/versionCode in
app/build.gradle.kts on main, plus latest release asset for download;
a "Version: x.y.z" line in the release body is honoured if present.
HTTP via HttpURLConnection, Accept: application/vnd.github+json,
User-Agent: TeleCloud-Android, 12s connect / 20s read timeouts.
Newer version -> in-app update popup; never silent install.

## 6. Rate limits and errors
Telegram flood-wait errors are parsed (TelegramFloodWait) and surfaced
with wait time; setup retries resume the persisted chat id instead of
creating duplicates. 2 GB document limit: oversize files are reported
by name/size, not truncated or silently skipped.
