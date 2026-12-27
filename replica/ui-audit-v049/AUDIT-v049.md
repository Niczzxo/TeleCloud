# TeleCloud UI look + animation audit v0.4.9 (evidence, not code-only claims)

Rafsan: HTML moto UI hoi nai, look + animation dutai. Tai ei audit e
code comment er "matched" claim na, headless render theke computed
value neya hoyeche.

## Method / evidence
- HTML file render: Playwright headless Chromium, viewport 430x932,
  37 screen x light+dark = 74 screenshot, `shots/<screen>-light.png`
  + `shots/<screen>-dark.png` ei folder e. Dark = `.phone.darkmode`
  class (HTML theme sheet jeta toggle kore).
- Caveat (Farhana QA): HTML `show()` IIFE er bhitore, tai screen
  activation DOM class diye kora; nav pill position / connected-state
  render ei shot e exact na. Screen content, colour, size, spacing
  computed style theke neya, shot diye cross-check kora.
- Kotlin value: UiTheme.kt token + sector file grep. APK device
  screenshot nai (Mi 11 Lite te test hoi nai), tai "exact match"
  claim kora hocche na; jeta measure kora jai nai seta baki.

## Global tokens (Inara Rahman, onboarding/nav/theme)
| Item | HTML computed | Kotlin | Result |
|---|---|---|---|
| --ink / --muted / --faint light | #12171b / #3f4a57 / #4e5a68 | TcInk/TcMuted/TcFaint same | matched |
| --muted / --faint dark | #c7d3e2 / #aebfd2 | palette same | matched |
| --blue | #5a8dff | TcBlue same | matched |
| --card | #fcfefb | TcCard same | matched |
| glass-strong light | white .86 -> .66, 150deg | palette same | matched |
| glass dark (card) | #344256 .82 -> #182130 .88 | palette.glass same | matched |
| --ease / --spring | cubic-bezier(.22,1,.36,1) / (.34,1.45,.4,1) | TcEase / TcSpringEasing same | matched |
| font | Manrope | bundled Manrope 400-800 | matched |
| .card radius | 27px | TcCardRadius chilo 26dp | FIXED v0.4.9 -> 27dp |
| screen padding | 54 / 16 / 112 (54 te 46 mock status bar shoho) | TcScreenTopPadding 18dp system bar er niche, side 16 | matched by inset model, device e verify baki |
| screen-in | .34s, translateX 34px + fade | tween 340 TcEase slide+fade | matched |
| rise/fadeup | .5s --ease, translateY 14, delay d1 .06 d3 .18 d4 .24 | sector stagger ache, sob jaygay same delay kina measure hoi nai | Farhana QA: baki verify |
| sheet | radius 29 top, pad 12/20/23, sheet-in .44s --ease, grab 46x5 | TcBottomSheet same value | matched |
| toast | dark-glass pill, 15px, pad 11/19, bottom 92, toast-in .36s --spring, 2600ms | Android Toast.makeText 130 jaygay | MISMATCH baki (sob sector) |
| chip :active | scale .94, transform .16s --ease | pressScale .94 chip e, card .965, row .985 | chip matched, card/row HTML :active value measure hoi nai |

## Sector table
| Sector / worker | HTML computed | Kotlin | Result |
|---|---|---|---|
| Onboarding (Inara) | title 34/800, skip 68x36 14.5/600, next 58 circle, dots active 24x8 width .32s spring, obhead .38s | Onboarding.kt | size matched spot-check; page-by-page animation timing device baki |
| Bottom nav (Inara/Nabhan) | 406x64 pad 6 r999, button h50 14.5/600, pill 52, flex .46s cubic-bezier(.32,.9,.26,1.05), nav transform .38s cubic-bezier(.32,.72,.24,1) | TcBottomNavGeometry 64/6/52, flex 460 same curve | matched; pill gradient light #1d242c->#12171b vs Kotlin selected #303d4e.8->#111720.86, halka difference baki (Inara) |
| Home (Nabhan) | title 27/800, avatar 44, searchpill 398x52 pad 14/18 font 15/500, darkcard r27 pad 16, vaultcard 398x70 r27 pad 11/12, seclabel h3 18 | TcSearchPill font chilo 15.5 | FIXED font 15; SectionLabel 18 ExtraBold vs HTML Library h3 18/400, Vault 18/800, Tools 15.5/400 inconsistent, baki (Nabhan) |
| Files/Search/Upload (Nabhan) | filerow 398x64 r24 pad 10/12, search input 16/500 h44 | sector file | filerow spot matched; upload animation frame-by-frame compare hoi nai, baki |
| Cloud/Vault (Safwan) | title 27/800, circlebtn 38 (cloud) / 42 (vault), blackpill h48-54 16/600, seclabel 18/800 | CloudScreens/CloudFolders | spot matched; PIN pad/dots selector measure hoi nai, baki (Safwan) |
| Gallery/Music/People/Viewer/EQ (Sakib) | segtabs 398x48 pad 4, seg button h38 15/600, chip 132x40 14.5/600 pad 12, songrow 398x70 r20 pad 10/12, person 125x147, np-art 272 r24, np controls 46, viewer-top pad 52/12/28, viewer actions h64 r18 15/500 | TcSegmentedTabs height chilo 46 | FIXED segtabs 48; chip exact 132x40 14.5/600; mini-player selector measure hoi nai, baki (Sakib) |
| Tools/Settings (Tanisha) | title Tools 27/800, Settings 34/800, analyzer r27 pad 18, row 364x64 pad 11/0, setrow 398x68 r23 pad 12/16, switch 54x32 bg rgba(160,175,194,.75) bg .25s --ease, themecard r23 pad 11/11/12 | SettingsSwitch 54x32 #a0afc2 .75 exact | matched spot-check; Tools seclabel 15.5 vs Kotlin 18 baki (Tanisha) |

## Fixed in v0.4.9 (UiTheme.kt, shared token/component)
1. TcCardRadius 26 -> 27dp (HTML .card computed 27).
2. TcSegmentedTabs height 46 -> 48dp (HTML .segtabs computed 48).
3. TcSearchPill font 15.5 -> 15sp (HTML .searchpill computed 15/500).

## Honest mismatch baki (worker name + sector)
- Sob sector: Android Toast vs HTML custom toast pill (look + animation dutai alada). 130 call site, ekbare bodlano risky bole v0.4.9 e hoi nai.
- Inara Rahman (nav/theme): nav pill gradient halka alada; in-flow glass e true backdrop blur nai (nav/sheet e ache), tai card look HTML er cheye flat lagte pare.
- Nabhan Rahman (home/files/search/upload): SectionLabel weight/size HTML variant onujayi na; upload cloud animation frame compare baki; scroll memory kichu screen e baki (v0.4.4 audit theke).
- Safwan Ahmed (cloud/vault): vault PIN pad/dots, cloud folder tile computed compare baki; folder file count data nai.
- Sakib Rahman (gallery/music/people/viewer/equalizer): mini-player, equalizer sheet computed compare baki; viewer chrome fade vs HTML split slide; video slider thumb Material.
- Tanisha Ahmed (tools/settings): Tools seclabel size; Compress/Extract ZIP only; App lock "Lock now" sheet baki.
- Farhana QA: APK vs HTML side-by-side device screenshot evidence nai. Rafsan er Mi 11 Lite te v0.4.9 install kore light+dark screenshot nile tobei exact bola jabe. Ekhon exact claim na.
