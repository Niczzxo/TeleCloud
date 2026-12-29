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
