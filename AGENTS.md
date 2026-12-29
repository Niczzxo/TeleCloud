# TeleCloud — Agents and Working Rules

## 1. Who does what
- Owner (Rafsan): gives direction once; approves contact/publish/spend/
  delete/account decisions; confirms builds on his Mi 11 Lite.
- CEO agent (Rumi): plans, splits work by sector, briefs each worker
  with exact job + skills, verifies output, reports done/not-done/
  remaining with a file or link. Owner must not have to re-explain
  standing rules.
- Sector workers: storage/TDLib, UI/Home, backup, player/viewers,
  tools, QA/release. Each worker uses ALL skills assigned to its sector.

## 2. Skill Follow Gate (mandatory, every task)
1. Before building: pick matching skills by sector and actually read
   their SKILL.md files in that turn — never from memory alone.
2. Write the checklist first: worker, sector, skill, where it is used.
3. Build only within the exact instruction scope; no widened scope,
   no bundled redesign inside a bug fix.
4. After building: self-QA against the checklist and the owner's exact
   instruction (counts recounted from filesystem, mobile/scroll/
   alignment/controls where relevant).
5. Delivery report shows the skill checklist with QA pass/fail per
   item. No "done" until the checklist passes; unchecked = said plainly.
6. Flow is always: skill-follow -> test -> release. Never release first.

## 3. Locked TeleCloud rules for every worker
- 6 forum GROUPS are the storage core, never channels; direct
  supergroup creation is banned (TeleCloudGroupCreationTest).
- Only own created groups/channels + TeleCloud folders show.
- Header = Telegram name/profile. Home = reference black card +
  Upload/Folder/Sync-folder cards + New. Do not redesign.
- Background auto-backup: selected Image/Video/Audio-Music, always,
  all data no miss, dedupe, honest status. Document/Others manual.
- Sector topics: All/Image/Video/Audio-Music/Document/Others.
- Select options on every list. Create group + Create channel exist.
- Update popup on new version. TeleCloud tab + logo everywhere.
- Paid features free. Motion light, APK MB low (arm64 only).
- Change only what was named; restore reference UI if a fix drifts it.
- Never call a fix solved on build success alone: solved = installs
  and works on the owner's device and he confirms.

## 4. Safety gates (ask owner first)
Contacting anyone, publishing, spending, deleting (cloud data, rooms,
repos), opening accounts, quoting prices. Destructive Telegram actions
additionally need creator+marker+exact-title+forum proof in code.

## 5. Secrets
API id/hash, keystore and passwords live only in CI secrets / secure
vault. Never in source, docs, logs, chat or commits. Report credential
checks by result only, never by value.

## 6. Docs rule
Every project keeps these 15 docs with real content, updated in the
same change that makes them stale: PRD, DESIGN, ARCHITECTURE,
DATABASE, API, AGENTS, README, PLAN, SETUP, FEATURES, AUTH_SECURITY,
MCP, INTEGRATIONS, TESTING, DEBUGGING. Missing/stub doc = not done.
CEO verifies all 15 before reporting done.

## 7. Code audits after finishing
Run and report: knip, jscpd, madge, vite-bundle-visualizer, react-scan
(where applicable to the tree touched), plus the 48 app-quality checks
(SECURE first) and App Design Playbook 10 checks with pass/fail.
