# TeleCloud — Plan

## 1. Where we are (v0.5.3, versionCode 19)
- Android APK v0.5.3 exists; package app.telecloud.cloud, arm64-v8a.
- Core shipped: Telegram login (OTP + 2SV), 6 forum-group rooms with
  sector topics, TeleCloud tab, logo room photos, Home reference layout
  with Telegram name/profile header, own groups/channels only,
  background auto-backup for selected Image/Video/Audio-Music, manual
  Document/Others, create group/channel, select options, update popup,
  Vault, People, players, tools. Paid features are free.
- Release gate still open: owner device confirmation (Mi 11 Lite) for
  look/animation, group-with-topic-rooms behaviour and update install.

## 2. Milestones done
- v0.1–v0.2: scaffold, onboarding, SAF folder browsing, desktop zip.
- v0.4.x: TDLib login, Saved Messages, then forum rooms, People,
  Vault, subtitles, PiP, background audio (v0.4.3).
- v0.4.9: channel root fix — basic group -> upgrade -> forum toggle,
  verified per step; direct supergroup creation banned by unit test.
- v0.5.0: UI uniqueness pass (dark-glass pill toasts, nav/glass/
  upload/PIN/mini-player/EQ fixes, logo-blue touches), structure kept.
- v0.5.1–v0.5.2: audit fixes; stable signing path in build.gradle.kts
  (CI keystore env) so updates install over previous versions.

## 3. Now (audit hardening)
1. Docs: all 15 project docs real and current (this pass).
2. Verify on device: 6 rooms are groups with topics, TeleCloud tab,
   header name/profile, Home cards, backup completeness (all data,
   no miss, no duplicates), select/batch actions, update popup.
3. Confirm stable signing secrets are set in CI; prove update install
   over v0.5.1 without uninstall.
4. Run code audits (knip/jscpd/madge/bundle/react-scan where relevant)
   and the 48 app-quality + 10 design checks; fix SECURE items first.

## 4. Next
- Email verification / new-account registration follow-up in auth.
- Backup resilience: battery-optimisation guidance screen, clearer
  flood-wait countdown, per-kind backup counts on the Sync card.
- Folder topic appearance limits communicated in UI (icon colour).
- Search across rooms/topics with select-and-act on results.
- Keep APK MB low: audit native libs/ML Kit weight each release;
  motion stays Compose-only, no heavy animation assets.

## 5. Later / undecided (owner decision)
- Desktop and Apple trees: keep as secondary or revive after Android
  is confirmed stable.
- Public release channel (Play Store vs GitHub releases + update
  popup). Publishing needs owner approval; nothing is published
  without it.
- Any paid tier: locked rule says paid features stay free.

## 6. Working rhythm
Direction once from owner -> CEO plans and briefs sector workers with
skills -> skill-follow checklist -> build -> self-QA -> test -> release
-> report with file/link, pass/fail per checklist item, honest
remaining list. Daily CEO report and Monday weekly review cover
TeleCloud alongside other sectors.
