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

## v0.5.4
Share sheet: QR card, copy/share/open, expiry chips, skeleton handoff, magnetic copy, hold-to-revoke, liquid heart. Motion tokens TcMotion, spacing TcSpacing, haptics on shared pressables.
QR scanner: top Scan option in Link + QR sheet, Camera2 + ZXing decode, graceful camera permission, result opens in app.

## v0.5.4 final additions
- QR: logo centre, coloured/dark-light preview card, multi-file QR album prev/next,
  scan saves to history, save QR image, favourite heart, share QR card, folder QR,
  WiFi/contact QR, gallery QR read, direct open/download from viewer. No expiry,
  password or one-time limits imposed; folder invite revocable anytime.
- Tools: duplicate finder + large files (existing) plus space cleaner, offline saved,
  image text search OCR, document content search, document scanner + OCR extract,
  one-tap organise with undo, WiFi phone-PC transfer (token link + QR, same WiFi),
  Trash/recycle restore (existing), batch rename, tags + favourite folders,
  transfer queue pause/resume, storage chart, image to PDF, video to audio extract,
  password ZIP (AES-256). No widget added.

- Future on-device: AI image search labels/OCR/people link, auto album date/place,
  location album GPS sections + pins list with graceful media-location permission,
  version history snapshots, smart backup changed-only hash manifest, offline folder,
  file note reminder, shared folder comments (local, sync partial), video subtitle
  .srt creator (speech model partial), photo background change (simple edge replace,
  complex edges partial), one-click phone migration export/import. No API used.

- More tools: memories day, screenshots auto folder, smaller video copy (original kept),
  resume last position, phone restore, family shared album, QR print card PDF,
  weekly backup report, NID/passport auto folder, receipt expense, duplicate cleanup,
  low-battery backup pause, data saver, fingerprint folder lock, archive old files,
  backup health + upload speed + storage warning, preview formats, PDF bookmark,
  photo edit crop/filter, video trim, audio playlist, folder size + recent,
  file history, dark schedule, fingerprint app lock, high-speed performance measure.
  Performance: lazy lists, downscaled previews, hash dedupe, changed-only backup.

## v0.5.5 crash fix
- Tools composes only the selected extra sheet; hidden TcBottomSheet composes nothing (49 sheets previously composed at once, OOM/crash risk on Mi 11 Lite).
- AutoSync scheduling guarded so it cannot crash startup.
- Not device-verified until owner confirms on Mi 11 Lite.

## v0.5.6 What's new hub
- Tools > What's new is a hub like the UI file: dark hero, feature/group/
  library/micro-motion stats, five group cards (Smart & albums, Organise,
  Share & transfer, Media tools, Backup & safety); tapping a card expands
  its working tools in place, sheets close back onto the hub.
- Previous 10+10 are all reachable from the hub, including duplicates,
  large files, recycle bin (trash restore) and the new home-screen widget
  shortcut (AppWidgetProvider, pin request where supported).
- 20 more on-device ideas in Tools > More ideas: backup schedule planner,
  mobile data cap, storage forecast, upload estimator, cache cleaner,
  battery advisor, network checker, storage info, size converter, password
  generator, text hash, quick note, expense quick add, backup/restore
  checklists, link checker, colour palette, date planner, clipboard clear,
  haptic test. No new library, no API.
- Not device-verified until owner confirms on Mi 11 Lite.

## v0.5.7 Nearby Share
TeleCloud app-to-app Nearby Share: NSD discovery on same Wi-Fi, receiver Accept/Decline, 64 KB streaming for big files, progress with speed, .part resume from receiver offset, Bluetooth/Wi-Fi/Location + runtime permission prompts. Saved to Download/TeleCloudNearby. Not device-verified until owner confirms on Mi 11 Lite with a second phone.

## v0.5.8 approved UI preview
- Tools order Clean up, Files, More tools, Smart tools as list rows (no card grid, no New here/What's new labels); counts Smart & albums 6, Organise 12, Share & transfer 7 incl. Nearby Share, Media tools 5, Backup & safety 13, More ideas 21, Future lab 25. Previous glass/neumorphism feel and smooth animation kept. Album place/date cards match UI with no side shadow. QA: static button/action dispatch audit + CI build; device test by Rafsan pending.
## v0.5.9 count match
- Smart tools counts now match UI preview in APK: Organise 12 (Archive old files added), Backup & safety 13 (Dark schedule, Fingerprint app lock, File history added); other counts unchanged. Device test by Rafsan pending.

## v0.6.0 bot download + auto subtitle
- Bot download link: owner's own bot backend (server/telecloud_bot.py, stdlib only, BOT_TOKEN/OWNER_ID env, token never in app). App forwards file to bot + TCREG code; anyone with t.me/<bot>?start=<code> downloads from bot. Owner must create bot via BotFather and keep server running; revoke by deleting sqlite row.
- Auto subtitle: embedded text track extraction to timed .srt; otherwise device on-device speech recognizer (Android 12+ explicit, Bangla/English, mic, language pack depends on device, accuracy varies) with manual fallback. No API, no bundled model, APK MB low.
- Device test by Rafsan pending; not solved until he confirms on Mi 11 Lite.

## v0.6.4 nav padding, thumbnails, Tools collapse
- Bottom-nav overlap: Files/Search/Saved/Cloud screens used fixed 112dp bottom padding; now tcScreenBottomPadding() (116, or 184 while mini player shows) so last rows clear the floating nav. Tools screens use the same instead of fixed 184.
- Image/video thumbnails: Files list+grid showed icons only. loadThumbnailBitmap now falls back from MediaStore loadThumbnail (content URIs only) to sampled decode and MediaMetadataRetriever first frame for file:// Internal Storage URIs; Files rows/tiles render the real thumbnail with a play badge on videos, icon only while loading/undecodable.
- Tools too long: Clean up / Files / More tools / Smart tools groups start collapsed with count + chevron headers, one group open at a time, smooth expand/collapse; order, counts and actions unchanged.
- Not device-verified until owner confirms on Mi 11 Lite.

- v0.6.7: owner removed backup folder toggles (backup stays on, all folders for enabled Photos/Videos/Music) and the safe startup gate (app opens directly, normal init; crash log handler kept for diagnosis). Device test by Rafsan pending.

- v0.6.8: owner removed More ideas Colour palette, Date planner, Clipboard clear, Haptic test, Link checker and Backup/Restore checklist (20 to 13 small tools, count updated). Includes v0.6.7 removals. Device test pending.
- v0.6.9: Tools header counts match HTML UI file (Clean up 3, Files 5 = Downloads/Hidden files/Compress/Extract/Apps, More tools 3, Smart tools 7); feature rows beyond the Files card moved into Smart tools groups (Organise 16, Media tools 9, Backup & safety 14, Smart & albums 6, Share & transfer 7) and Widget shortcut is the 14th More ideas tool, so no selected feature is unreachable (ToolsCountsTest). Robolectric screenshot suite 26/26 PASS, pair-tools regenerated showing Files 5. Device test by Rafsan pending; not solved until he confirms on Mi 11 Lite.
- v0.7.0: Tools sections expanded exactly as HTML UI file (Clean up 3, Files 5, More tools 3, Smart tools 7 group rows, all cards open, plain seclabels, no collapsed headers/chevrons); ToolCard HTML metrics (radius 30, padding 18/6, row 72, pale icon 48, title 17.5, subtitle 13.5, divider inset 63). Screenshot test + CI verify; device test by Rafsan pending, not solved until he confirms on Mi 11 Lite.
- v0.7.1: Home card exact final HTML (TeleCloud logo/title, Connected to Telegram green dot, right file/folder counts, Upload/Folder/refresh pills; 50dp circular profile); OTP animation translated 1:1 from HTML JS (digit drop/lift, half bloom/tip, checking join/band/notch, success fold/pour/tick/ring, failure seam/bang); one group per account reuse: exact-title group/basic group created by signed-in account is adopted/resumed even if marker missing, channels still need marker, so no duplicate group/backup. Screenshot test + CI verify; device test pending.
- v0.7.2: folder cards one fixed size everywhere (154dp, HTML .fcard 142 wide/padding 15/glyph 44, 2-line name reserved; Home, New folder, Cloud root, subfolders; 1-line and 2-line names same height, screenshot-verified). Backup dedupe: same file never again - local SHA-256 set committed durably, auto-backup caption carries TeleCloud-SHA256 hash, and each run reads All Backup + room histories (caption hashes + legacy name+size) so reinstall/login or a timed-out upload cannot re-upload the same file. Link + QR crash fixed and nav overlap fixed for all sheets: TcBottomSheet hosts its own dialog window (overlays bottom nav, never composed inside a lazy list). Tools sections (Smart & albums, Organise, Share & transfer, Media tools, Backup & safety) open a separate screen like Files, back returns to Tools/section. Tests + CI verify; device test pending.

- v0.7.3: QR code now shows right away. Folder Link + QR auto-creates the invite link when the sheet opens (once per open, revoke does not recreate); file Link + QR falls back to the members-only https://t.me/c/<id>/<message> link when TDLib returns no public message link, so the QR always renders; viewer link state is keyed by file and error state has Try again; QR tools hint in English until WiFi/contact details are typed; QR-unavailable state shows English text. All app UI text is English (verified: no Bangla strings in app source/resources). Tests: privateMessageLink unit test + QR bitmap/sheet screenshot test. Device test pending, not solved until owner confirms on Mi 11 Lite.
- v0.7.3 bottom nav: opaque fill, no backdrop blur and no neumorphic blurred shadow (shadowScale 0), so no blur strip spills above the nav; content bottom padding 116dp (184dp with mini player) clears the 64dp nav + 12dp margin; sheets overlay nav in their own dialog window.
