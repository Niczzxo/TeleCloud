# TeleCloud — Design

## 1. Design source of truth
The supplied TeleCloud UI references (HTML reference folder) define the
look. Structure and flow do not change during bug fixes; a fix is only
the fix. If a change drifts the UI, restore the reference UI.

## 2. Home (locked layout)
- Top header: Telegram profile photo + Telegram account name of the
  signed-in user (CloudFolders.kt header; "TeleCloud" only pre-login),
  tap opens the profile sheet (account, settings entry).
- Black hero card (dark gradient, e.g. 0xFF131C2A -> 0xFF0A111E family)
  carrying storage/account summary and the TeleCloud logo mark.
- Action cards row: Upload, Folder, Sync folder — plus a New action for
  creating folder/group/channel. These are the primary entry points.
- Below: TeleCloud folders (starred first, then name), own created
  groups/channels, recent/cloud sections. Nothing from other people's
  chats is shown as storage.

## 3. Navigation
Five-item floating bottom navigation: Home, Files, Telegram, Search,
Tools (MainActivity.kt `Tab { Home, Files, Telegram, Search, Tools }`).
Back returns through tab history and opener origins (TcBackStack);
scroll position is remembered per route. Mini music player floats above
the nav and never hides it permanently.

## 4. Visual system (UiTheme.kt, ~3,255 lines)
- Font: Manrope (regular/medium/semibold/bold/extrabold), bundled as
  base64 text in repo, decoded at build time; OFL licence in assets.
- Palette: TcPalette with light/dark variants; ink, muted, surface,
  selected-pill (black pill light theme / white pill dark theme),
  TeleCloud blue gradient accents matching the logo.
- Folder colours: TeleCloudFolderPalette; colour applies to card/icon
  everywhere in-app and syncs to the topic name (Telegram cannot
  recolour a topic icon after creation — UI says so honestly).
- Glass/dark-glass pills for toasts and overlays (BackdropBlur.kt),
  rounded cards only where they carry meaning, consistent spacing,
  short headings, left-aligned text (App Design Playbook checks apply).

## 5. Motion (light, low-MB rule)
- Press-scale feedback, pill glide, skeleton/empty-state transitions,
  origin-aware menus: small Compose animations only.
- No Lottie/heavy animation assets; motion must not grow APK MB or
  jank low-end phones. Animations can be turned off in Settings
  (AppSettings.animations) and that setting is respected everywhere.
- Toasts are HTML-reference-style dark-glass pills, not Android Toast.

## 6. Sectors and lists
- Sector topics: All, Image, Video, Audio-Music, Document, Others.
- Every list supports select options: long-press/multi-select,
  select-all, batch upload/download/move/copy/delete/star.
- Empty states explain the next action ("Create a folder, or upload a
  file and TeleCloud will start one for you.").
- Errors show Telegram's real message; never a fake success state.

## 7. Players and viewers (ViewerScreens.kt, MusicPlayer.kt)
- Video: subtitles (SubtitleParser), PiP on Home when enabled, track
  options, equalizer sheet. Music: queue, mini-player, background
  PlaybackService with notification, equalizer (EqualizerSheet.kt).
- Photos/documents/audio/animations/voice notes preview in-app;
  originals are stored as documents so quality is never compressed.

## 8. Icon and brand
TeleCloud logo artwork (`app/src/main/launcher/teledrive_logo.webp.b64`)
is decoded by Gradle into launcher icon, foreground and
`telecloud_logo.webp`; the same logo is set as each room's group photo
and shown in headers/onboarding. No other brand mark is introduced.

## 9. Open UI two-example evidence
- Example 1: Arc Search compact-button search expand (trigger: tap search pill; anchor: pill origin; settling: spring grow + icon nudge, reduced-motion = instant). Adapted: TcSearchPill press-scale grow, Home pill navigates to Search.
- Example 2: Airbnb/Netflix pill-tab glide (trigger: tab tap; anchor: selected pill; settling: 460ms cubic offset/width glide + label cross-fade). Adapted: bottom-nav pill in UiTheme.kt with logo-blue ring flash.
- Local source: ~/workspace/open-ui/AI.md + guides/index.json. Touch/keyboard/reduced-motion: animations-off gives instant final state (LocalTcAnimationsEnabled); device test pending.
