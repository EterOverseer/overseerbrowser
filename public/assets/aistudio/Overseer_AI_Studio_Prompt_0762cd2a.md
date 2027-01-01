# Overseer-Browser: UI update and bug fixes

Repository: https://github.com/EterOverseer/Overseer-browser/ (Android, Kotlin, Jetpack Compose, Material 3, GeckoView). Written against commit `43b210d`. Code paths below are under `app/src/main/java/com/example/`.

Attached images:
- `Overseer_ref_1.png`: panels 1-6 (Home, process bar, search at top, Settings HUD, HUD panel, first-run screen)
- `Overseer_ref_2.png`: panels 7-13 (top tab group, delete bars, tabs panel grouping, BrowserHome, incognito, backup)

The images show layout, shape and colour. They are web mockups. **Do not copy their demo content**: the six dashed selector buttons and hint text at the top of panels 7-13, the "การ์ดหยดลง / แถวที่สอง" buttons, "แท็บ 1-6", "บุ๊กมาร์ก 1-4", "(ตัวอย่าง)", "เวลาจำลอง", "เริ่มใหม่", sample percentages and job names, and the sample values in panels 4-5. In panel 8 the option box at the bottom belongs in Custom Design, not on the drag screen. In panels 11-12 the large enter/exit button and the "แถบนำทาง" bar are placeholders.

## Rules (apply to every phase)
1. Read the current code before changing it. If the code differs from what this document says, stop and tell me. Do not guess.
2. Change only what is listed here. No unrelated refactors, renames or dependency upgrades.
3. Do not edit `.github/workflows`, signing configuration, or `applicationId`. Do not trigger a release.
4. Do not commit or push unless I ask.
5. No dummy or sample data anywhere. Empty states stay empty.
6. UI strings are in Thai, exactly as written here.
7. Do not break: media player and its animations, background and screen-off playback, orbit menu functions, Custom Layout long-press and swipe-up actions, swipe up on Home for incognito, locked swipe-up on the Media button.
8. Respect `reducedMotionEnabled`: replace animations with instant or static states.
9. **Do one phase per turn.** After each phase run the same Gradle checks as `ci.yml`, list the files changed, state what you could not verify, then wait for me to type "ต่อ". Never claim something was tested on a device if it was not.

---

## Phase 1: Bugs

### 1.1 Sharing a link into the app
Cause: `AndroidManifest.xml` has no `ACTION_SEND` filter, and `MainActivity.handleViewIntent` only handles `ACTION_VIEW`.
- Add to `MainActivity` an intent-filter: action `SEND`, category `DEFAULT`, `mimeType="text/plain"`.
- Handle it in `onCreate` and `onNewIntent`: read `Intent.EXTRA_TEXT`, take the first `http(s)` URL (the text often has a title around the link), open it in a new tab with `handleIncomingUrl`.
- If there is no URL, search the text with the current search engine in a new tab.
- A link received before initial setup finishes must open after setup, not be lost. Do not reopen the same intent after activity recreation.

### 1.2 App missing from the phone's default-browser list
The source manifest already declares `VIEW` + `DEFAULT` + `BROWSABLE` + `http/https`, yet on the device the app is not listed. **The cause is not known. Do not claim it is fixed without evidence.**
- Inspect the merged manifest of the built APK and report the `MainActivity` intent-filters you find.
- Add category `android.intent.category.APP_BROWSER` as a second `MAIN` intent-filter (keep the `LAUNCHER` one).
- Add a row "ตั้งเป็นเบราว์เซอร์เริ่มต้น" in General settings. API 29+: `RoleManager.createRequestRoleIntent(ROLE_BROWSER)` through an activity-result launcher. API 26-28: `Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS`.
- If the app already holds the role show "เป็นเบราว์เซอร์เริ่มต้นแล้ว". If the role is unavailable, or the request returns without the role, say so on screen instead of failing silently.

### 1.3 "Installing gecko bridge" on every launch
`browser/engine/GeckoRuntimeProvider.kt` calls `installBuiltIn` on every process start.
- Use `ensureBuiltIn(BRIDGE_EXTENSION_URI, "trueseekr-bridge@eteroverseer.internal")`.
- Rule from now on: bump `version` in `assets/trueseekr_bridge/manifest.json` whenever any bridge file changes, and bump it now if you change `background.js`.
- `background.js` calls `ensureNativePort()` once at startup; `onDisconnect` only clears the port, so it reconnects only when something is sent to native. Check that native-to-bridge messages still work after a restart without reinstall, and after a disconnect; add a reconnect if they do not.
- In `extensions/GeckoExtensionManager.kt`, do not show "Installing ..." for the internal bridge (`isBuiltInBridgeId`). Keep messages for user extensions.

---

## Phase 2: Theme "Night Amber"

| token | value |
|---|---|
| background | `#0F0D0B` |
| surface0 | `#15120F` |
| surface1 | `#1B1713` |
| surface2 | `#25201A` |
| outline soft | `#332C24` |
| outline | `#4A4034` |
| text | `#D8CFC2` |
| muted text | `#968C7C` |
| accent | `#C49A6C` |
| on accent | `#1A130B` |
| error | `#D07C6E` |

- Add `ThemeAccentPreset.NIGHT_AMBER` with these surfaces in DARK mode; make it and `ThemeMode.DARK` the defaults. AMOLED keeps pure black backgrounds. LIGHT accent is `#7A5628`. Keep all other presets.
- One-time migration: switch only users still on the old defaults (AMOLED + AMBER). Leave any other choice alone.
- Toasts and snackbars use dark surfaces. No bright fills or glows.
- Incognito currently looks almost the same as this theme. Change `IncognitoDarkColorScheme` to slate: bg `#0E1115`, surface0 `#13171C`, surface1 `#191E25`, surface2 `#222933`, outline soft `#2C343F`, outline `#414C5A`, text `#CDD3DB`, muted `#8791A0`, accent `#8AA1BC`, on accent `#0E141C`, error `#D07F7F`. Also replace every `0xFFE9A866` literal used for incognito (`DropDockOverlay.kt` `IncognitoAmberAccent`, `IncognitoTransitions.kt` in two places, `TabsSidePanelOverlay.kt`, `MainActivity.kt`).

---

## Phase 3: Navbar and process bar (panels 1-2)

### 3.1 Navbar
- Default height 56dp (migrate only if the saved value is still the old default 72), side margins 10dp, bottom 8dp, corner radius 28dp. Users can still change it in settings.
- Icons only: remove the expanding selection pill, the name labels that pop up, and the comet ring with its rotation. Leave `MiniMediaWidget` untouched.
- App icon button defaults: tap = Settings (HUD, phase 6), swipe up = orbit menu, long press = Process Center. Migrate only if the user still has the old defaults.

### 3.2 `ProcessEnergyBar` ("twin rail"), replaces the comet ring
Driven by `ProcessCometRingState` / `computeProcessCometRingState` (`browser/SmartNavigationModels.kt`).
- Shape: follows the navbar's top edge and both upper corners (corner radius 27dp, inset 1dp), ending at the navbar's mid height. Two parallel rails offset 3.5dp each side of that path.
- Rails: track 1.5dp in outline-soft colour; progress 2dp in accent, filled left to right.
- Small dots (2dp, every 14dp) flow along the centre line inside the filled part.
- Head: 8dp dot (text colour, 3dp accent stroke) with a soft ping ring.
- Chip above the head (24dp high, kept on screen): "<job name> NN%".
- Indeterminate: flowing dots, no percentage. Several jobs: add "+N".
- Completed: burst at the head, "เสร็จแล้ว ✓", fades out after 2.2s.
- Change from running to error: error colour, short shake, "ล้มเหลว NN%", fades after 2.2s. Do not show old errors at app start.
- Takes no touches. Draws below sheets and media overlays. Mirror it if the bar is at the top. Nothing is drawn when idle.

---

## Phase 4: Home, search and BrowserHome (panels 1, 3, 10)

### 4.1 Home (`ui/components/StartPage.kt`)
Keep the current content (logo, title, ad-block badge, search field, library / import ZIP / quick convert) and existing testTags. Search field corners 6/22dp alternating, cards 4/18dp, action cards 104dp high.

### 4.2 Search field moves to the top
Tapping the Home search field or the address bar animates it to 12dp from the top (420ms, cubic-bezier .2,.9,.25,1.04) with a back arrow and "ไป". Below it:
- "วางจาก Clipboard" (64dp)
- "วางแล้วเปิดเลย" (52dp)
- chips `https://` `www.` `.com`

Read the clipboard only when one of those two buttons is tapped. This also works when a page is already open. Back returns the field to its place.

### 4.3 BrowserHome folder
- Add a system bookmark folder, id `system_browserhome`, name "BrowserHome". Create it for new and existing installs, protect it from rename and delete like the other system folders, and include it in backup and restore (`BrowserDataBackupCodec.kt`).
- The area under the Home search field shows this folder's bookmarks as hexagon tiles (44x48dp, 4 columns), title "BrowserHome", with a last tile "Add URL" that opens a picker of existing bookmarks. **Picking there copies** the bookmark into BrowserHome.
- In the bookmarks sheet (`BookmarksBottomSheet`, `BookmarkFolderTree`), long-press and drag a bookmark onto the BrowserHome folder to **move** it there. Highlight the folder while hovering. There is no drag code in this tree today.
- On Home: long-press and drag tiles to reorder; long-press and release shows "เอาออกจากหน้าแรก".
- A button "ล็อกตำแหน่ง" / "ล็อกตำแหน่งอยู่" blocks both reorder and removal.
- `BookmarkEntity` has no order field: keep the tile order and the lock state in preferences and include both in backup.
- Empty state: only the "Add URL" tile.
- Incognito Home: keep the current bookmark behaviour. If it is unclear, ask me.

---

## Phase 5: Tabs (panels 7-9)

### 5.1 Top strip groups open as a second row (`ui/components/TabStripBar.kt`)
- Tapping a group chip no longer widens the strip. A second row (52dp, surface2, 2dp accent line underneath) slides down under the strip with that group's tabs; if the strip is at the bottom it opens above.
- Tap the chip again to fold it. Only one group row at a time. Chevron on the chip shows the state.
- Tapping a tab in the row selects it and keeps the row open. More than four tabs: the row scrolls sideways.
- Keep the chip's "⋯" menu and every gesture that works on those tabs today.

### 5.2 Tabs panel: drop a tab onto a tab (`ui/components/TabsSidePanelOverlay.kt`)
- Hovering over the middle of another card shows "ปล่อยเพื่อรวมกลุ่ม"; releasing creates the group at once with a default name (no dialog). Dropping onto a group adds the tab to it (`TabGroupManager.addTabToGroup`).
- Dropping near the top or bottom edge of a card still reorders as it does now.
- Keep the existing bubble and dock targets. Normal and incognito tabs never share a group.

### 5.3 Delete zone becomes side bars (`ui/components/DropDockOverlay.kt`)
- Today `resolveDropDockZone` returns CLOSE for the whole screen. Change it: CLOSE only inside a side bar. Releasing anywhere else cancels. The other pads keep priority over the bars.
- Bars: dashed error colour, rounded on the inner side, trash icon and "ลบ", fill stronger while hovered.
- Custom Design (`CustomDesignScreen`): section "โซนลบแท็บ" with side "ซ้าย / สองข้าง / ขวา" (default สองข้าง) and width "แคบ / กลาง / กว้าง" = 48 / 68 / 96dp (default กลาง). Save in preferences and backup.
- Update the call in `MainActivity.kt`, the overlay drawing, and `app/src/test/java/com/example/DropDockUnitTest.kt`.

---

## Phase 6: Settings HUD (panels 4-5)
Replace the current settings sheet layout. Reuse the existing section composables (General, Appearance, Privacy, Manga, Data) and settings search. No setting may be lost.
- App icon core (72dp) at the bottom right: centre 46dp from the right, 40dp from the bottom.
- Six hexagon nodes (80x88dp), centre offsets from the core in dp: ทั่วไป(-144,-25), หน้าตา(-100,-107), ส่วนตัว(-15,-145), มังงะ(-241,-74), ข้อมูล(-175,-181), ค้นหา(-65,-243). On narrow screens scale the offsets so every node stays on screen.
- Behind them: rings of radius 72/146/252/330dp, two rotating slowly in opposite directions (70s and 46s), and lines from the core to each node. Nodes appear with a 40ms stagger.
- Header "OVERSEER // CONTROL" and "ตั้งค่าเบราว์เซอร์", then three rows with live values: ad block (tap to toggle), search engine, display mode.
- Tapping a node opens its panel (from 56dp top to 88dp above the bottom) with a short scan line; "กลับ" button at the bottom left. System back: panel to HUD to page.
- Tapping the core closes the HUD. Every control at least 48dp.

---

## Phase 7: First run, incognito, backup

### 7.1 Preparing screen (panel 6)
After the folder is chosen in `InitialSetupScreen`, show "กำลังเตรียมแอปให้พร้อม" with "ทำครั้งแรกครั้งเดียว ครั้งต่อไปเข้าแอปได้เลย", a four-segment bar and steps:
1. ตรวจโฟลเดอร์ที่เลือก
2. เปิดเครื่องมือแสดงผลเว็บ
3. ติดตั้งตัวช่วยภายในแอป
4. ติดตั้งตัวบล็อกโฆษณา

Each step advances only when the real work completes. No timer-driven fake progress. End with "พร้อมใช้งาน ✓". After 30s without completion offer "ลองอีกครั้ง" and "ข้ามไปก่อน". Show it once (again only if a step never succeeded).

### 7.2 Incognito indicator (panels 11-12)
- After the mode-switch transition, a centre banner for 2.2s: "โหมดไม่ระบุตัวตน" / "ไม่บันทึกประวัติการเข้าชม", or on leaving "กลับสู่โหมดปกติ" / "ประวัติจะถูกบันทึกตามเดิม". It takes no touches.
- While in incognito, a permanent "ไม่ระบุตัวตน" pill in the address bar.

### 7.3 Backup progress (panel 13)
The overlay in `ui/components/BackupAnimations.kt` has fixed delays, so even a few KB takes several seconds.
- Keep the backup animation but cut its fixed phases to at most 600ms in total, and finish as soon as the work is done.
- Show a progress card (twin-rail style): percentage, current stage and elapsed seconds, using the real percentages and stages from `BackupService.performBackup`, including SMB upload, verify and Max Cap. Translate stage text to Thai.
- Bug: after 15s the overlay finishes as if the backup succeeded (10s with reduced motion). Remove that. Success or failure is shown only when the real result arrives; long backups can be continued in the background and followed in Process Center.
- Measure and report the time each stage takes for a small backup, so we know whether anything besides the animation is slow.

---

## Final report
List per item: done / not done / not verified, files changed, and how I can check it on the phone.

Start with **Phase 1 only**.
