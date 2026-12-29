# TeleCloud — MCP

## 1. Current state (honest)
TeleCloud itself ships no MCP (Model Context Protocol) server or client
in v0.5.3. The Android app talks to Telegram via TDLib and to GitHub
for update checks; no MCP endpoint is exposed by the APK, and no MCP
tool is required to build, test or release it. This file records how
MCP fits the surrounding workflow so nobody invents a fake integration.

## 2. MCP in the development workflow
- The agent company that builds TeleCloud may use MCP-connected tools
  (for example GitHub, Composio, Firecrawl, PostHog connectors) for
  research, repo work and reporting. Those are development-time tools
  only: they never ship in the APK, never see user files, and never
  receive Telegram credentials, keystore material or Vault data.
- GitHub work (issues, PRs, releases) goes through the GitHub
  connector/MCP or git directly; release publishing still needs owner
  approval (see AGENTS.md safety gates).
- Any MCP tool that can write (push, publish, delete, message) is
  treated like any other outside-world action: owner approval first.

## 3. Rules if MCP is ever added to the product
1. Owner decision first; no silent addition of an MCP server/client.
2. Read-only by default (list rooms/topics/files metadata); any write
   (upload/delete/create group or channel) needs explicit per-action
   confirmation in the app UI.
3. Same authorisation as the app: own created groups/channels +
   TeleCloud folders only, creator+marker proof before destructive
   actions, sector topics All/Image/Video/Audio-Music/Document/Others.
4. No secrets over MCP: API id/hash, session keys, Vault PIN/VMK and
   signing material are never exposed as MCP resources or tool output.
5. Motion/MB rule still applies: an MCP layer must not bloat the APK;
   prefer a separate optional component over bundling into the app.
6. Skill-follow, test, then release — MCP features follow the same
   gate, with unit tests for every tool contract.

## 4. What to use instead today
- Automation: Gradle + GitHub Actions (build, verify, release asset).
- Inspection: unit tests (app/src/test), TDLib logs on device,
  DEBUGGING.md runbooks.
- Agent coordination: sector briefs and delivery reports with the
  skill checklist (AGENTS.md), not in-app MCP calls.
