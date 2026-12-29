# TeleCloud — Auth and Security

## 1. Authentication model
- Users authenticate to Telegram, not to TeleCloud. There is no
  TeleCloud account, password or server session.
- Flow (Onboarding.kt + TelegramClientManager.kt): country code +
  phone number -> OTP code -> optional 2-Step Verification password.
  Email verification and new-account registration are follow-ups.
- App-wide Telegram API ID/Hash are build-time injected from CI
  secrets into BuildConfig; end users never see or enter them.
  Values never appear in source, docs, logs or chat.

## 2. Session storage
- TDLib local database holds the session; its encryption key is
  generated on-device and wrapped using Android Keystore.
- `android:allowBackup="false"`: session and Vault material are not
  copied by Android cloud backup.
- Logout/app-data clear removes the local session only; cloud rooms
  remain in the user's Telegram and are re-adopted after next login
  only with exact-title + marker + creator + forum-group proof.

## 3. Authorisation rules in code
- Own-chats rule: a group/channel is listed/used only if the signed-in
  user is its creator (ChatMemberStatusCreator check in
  TelegramClientManager/OwnTelegramChats). Other people's chats are
  never storage and never shown as TeleCloud folders.
- Room adoption/cleanup/deletion requires all of: exact TeleCloud
  title, description marker, creator = signed-in user, isForum group
  (isChannel=false). A proven channel is never labelled a group and
  is deleted only if history is service-messages-only.
- Folder removal deletes the local folder entry only; files in
  Telegram are untouched, and the confirmation dialog says so.

## 4. Vault cryptography (VaultCrypto.kt)
- Random 256-bit Vault Master Key; files AES-256-GCM in 64 KiB
  chunks, 12-byte IV (nonce prefix + chunk index), 128-bit tag, AAD
  binds header, chunk index and final flag — reorder/splice/
  truncation/bit-flip all fail authentication.
- VMK wrapped by PIN-derived key: PBKDF2-HmacSHA256, 600,000
  iterations, 16-byte random salt, 256-bit output. Wrong PIN cannot
  unwrap. PIN change re-wraps the same VMK; files are not re-encrypted.
- Disk names are random (`.tcv`); real filename lives only inside the
  encrypted first chunk. Forgotten PIN = unrecoverable, UI says so.
- Pure-JVM core, unit-tested off device (VaultCryptoTest).

## 5. App lock and permissions
- Optional app lock (biometric/device credential prompt via
  AppSettings.appLock) gates opening TeleCloud.
- Permissions are purpose-scoped: media read per kind (incl.
  selected-photos), notifications, foreground service (media
  playback + data sync), boot completed (resume backup), install
  packages (update popup flow), all-files access only for the Files
  tab file-manager behaviour, granted by the user in Settings.
- FileProvider exposes files for open/share/install with grantUri
  permissions; provider is not exported.

## 6. Transport and third parties
All cloud traffic is Telegram MTProto via official TDLib (pinned
upstream, Boost licence in licenses/). Update check is HTTPS to
GitHub. No analytics/ads SDKs in the dependency list; ML Kit face
detection runs on-device. Paid features are free — no billing SDK.

## 7. Secrets handling
CI secrets only: Telegram API credentials, signing keystore +
passwords. .gitignore excludes keystores; build.gradle.kts reads them
from environment variables. Any suspected leak = rotate the secret,
never paste values into issues/chat/docs to "check" them.
