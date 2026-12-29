# TeleCloud — Setup

## 1. Requirements
- JDK 17, Gradle 8.13, Android SDK platform 36 + build tools.
- Android device/emulator API 26+ (arm64-v8a for release APKs).
- For a full build: TDLib native libraries (built in CI; see below)
  and Telegram API credentials supplied as environment/CI secrets.

## 2. Local build
```bash
gradle assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```
Gradle preBuild tasks decode bundled assets from base64 text so the
repo stays text-only: launcher/logo artwork
(`app/src/main/launcher/teledrive_logo.webp.b64`) and Manrope fonts
(`app/src/main/fonts/manrope_*.ttf.b64`). Missing files fail the build
with a clear GradleException — do not delete them.

## 3. Environment variables (never commit values)
- `TELEGRAM_API_ID`, `TELEGRAM_API_HASH` — injected into BuildConfig.
  Without them the app builds but Telegram login cannot work.
- Stable signing (optional locally, required for update-over-install):
  `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
  When all four exist and the keystore file is present, debug and
  release are signed with that key; otherwise default debug signing.
  Never commit a keystore or passwords (see .gitignore).

## 4. CI build (.github/workflows/android.yml)
On push to main and PRs, GitHub Actions: checks out TeleCloud and the
pinned official TDLib source, sets up Java/Gradle, installs Android
build tools and TDLib dependencies, caches/builds TDLib for Android,
integrates TDLib Java API + native libs, decodes the stable signing
keystore from secrets, builds the debug APK, verifies package name,
signing certificate and TDLib native ABIs, uploads the
`telecloud-debug-apk` artifact and publishes the GitHub release asset.

## 5. First run on device
1. Install APK (allow install from unknown sources if sideloading).
2. Grant media permissions for the kinds you want backed up
   (Images/Video/Audio; selected-photos permission is supported).
3. Sign in: country code + phone number -> OTP -> 2-Step Verification
   password if enabled. No API credentials are asked from the user.
4. Storage setup creates/adopts the 6 forum groups + TeleCloud tab and
   sets logo photos. If Telegram flood-waits, setup resumes the same
   chats on retry — do not delete half-created rooms manually.
5. Auto-backup starts for selected Image/Video/Audio-Music; choose
   Wi-Fi only / Wi-Fi + mobile / Charging only on the Sync card.
6. Files tab may ask for all-files access (MANAGE_EXTERNAL_STORAGE)
   to browse Internal Storage like a file manager; grant in Settings
   only if wanted.

## 6. Updates
In-app update popup checks GitHub (see API.md); download installs over
the existing app when signing matches. If Android refuses an update,
check signing first (DEBUGGING.md) before uninstalling — uninstalling
clears local session/Vault state (cloud files stay in Telegram).

## 7. Desktop/Apple trees
`desktop/` is a Node project (package.json) and `apple/` a Swift
Package; neither is needed for the Android build or release.
