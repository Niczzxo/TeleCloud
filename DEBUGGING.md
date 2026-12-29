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
