# TrueSeekr GeckoBrowser: redesign the main menu ("Orbit Menu")

Repository state: `main` (last seen commit `da9d136`). Read the current code first and extend it. Do not rewrite unrelated features.

## Scope
Redesign `BrowserMenuSheet` in `ui/components/BrowserSheets.kt` (CARD style). Keep its callers and behaviour working.

## Must keep (do not remove or weaken)
- Items come from `customLayout.menuIds` + `BrowserActionRegistry`. No hardcoded second item list.
- Every action still goes through `onExecuteAction`, including locked items (Settings).
- Ad block: global toggle, per-site toggle (with host), blocked ads and popups counts, "shield details". Reuse `AdBlockExpandedPanel` or keep all of its functions.
- Desktop mode state, bookmark quick add "+" on web pages, Save Manga enabled rule (`isWebPage || mangaJobActive`).
- `MenuStyle.LIST` stays available and keeps its current rows. It only gets the new open/close animation.
- `menuAnimationEnabled` and `menuAnimationSpeed` control ALL new animations. Disabled means no motion at all. Also respect the system "remove animations" setting.
- Back press and scrim tap close the menu. Keep existing test tags.
- Theme colors from `MaterialTheme` only (AMOLED black default). No hardcoded palette.
- All new strings in resources (Thai and default).

## Layout (CARD style), top to bottom
1. Floating panel, 8dp side margins, 30dp corners, sitting just above the bottom navigation bar, max height 620dp, content scrolls.
2. Drag handle. Swiping the handle down more than about 60dp closes the menu; the panel follows the finger.
3. Search field: filters menu items by localized label. Clears on close. No keyboard until tapped. Keep the panel above the keyboard.
4. **Manga hero card** (only if `save_manga` is in `menuIds`): wide card. When saving is possible on this page, show an accent gradient, accent border and a slow shine sweep. When a job is running, show its real progress or status. When not possible, show it dimmed with a short hint. Show an image count only if the app already has that number; never invent one, and do not start a page scan just to show it.
5. **Quick toggles** row (only for those in `menuIds`): Ad block and Desktop mode, two equal pills. When on: filled accent and corner radius morphs from 22dp to 14dp. The ad block pill shows the real blocked count; tapping it expands the ad block panel below with a spring.
6. **Tile grid**, 4 columns (3 if width is narrow or font scale is large): all remaining items. 54dp rounded-square icon (20dp corners), label below, max 2 lines, touch target at least 48dp.
7. Footer: hint text and a "จัดเรียง" button.

## Live badges (real data only)
- Process Center: number of active tasks from the existing Process Center state.
- Downloads: number of active downloads, plus a ring around the icon showing real aggregate progress. If progress is unknown, use an indeterminate ring.
- Hide badge and ring when there is nothing. Do not add a new scheduler, process center or fake progress.

## Animation
- Open: panel scales from 0.1 to 1 with a slight overshoot, using the Menu button as transform origin (fall back to bottom center if its position is unknown, e.g. opened from another action). Close is faster and without overshoot.
- Background: scrim fades in. Blur the page behind only if it can be done safely; GeckoView uses a SurfaceView that `RenderEffect` cannot blur. If a `capturePixels` snapshot helper already exists (tab side panel), reuse it, recycle the bitmap on close, and never block the menu from opening while waiting for it. Otherwise use the dim scrim only.
- Tiles fly in staggered (about 32ms apart, total under 500ms), spring from small and offset to the bottom right.
- Pressing a tile scales it to 0.9. On tap, play a short icon motion, then run the action without adding noticeable delay (action must fire immediately; motion may be cut off). Settings/History: spin. Downloads/Bookmarks: drop. Extensions: wiggle. Others: pop. Put the motion type in one mapping with "pop" as default, so new actions need no extra code.
- The Menu button (app icon) rotates 180 degrees while the menu is open and returns when closed.
- No animation loop may run while the menu is closed.

## Reorder mode
- Enter by long-pressing a grid tile or tapping "จัดเรียง". Button becomes "เสร็จ".
- Tiles jiggle. Drag a tile to a new position (tap tile then tap destination must also work, for accessibility). Tapping does not run actions in this mode.
- Persist through the existing custom layout save path, so Custom Layout settings and backup show the same order. Reorder only the grid items; keep the hero and toggle items' presence in `menuIds` intact.
- Back press leaves reorder mode first.

## Future features
- A new action added to `BrowserActionRegistry` with `supportsMenu = true` should appear automatically at the end of the grid with a "ใหม่" badge until tapped once.
- Do this with a persisted set of "known menu action ids". On first run after this update, fill it with all currently registered ids (no badges, no changes to the user's menu). Later, only ids not in the set are appended. Never re-add an item the user removed in Custom Layout.
- Store that set in DataStore and register it in `BackupSettingsRegistry`. No Room schema change.

## Tests and report
- Unit tests: new-action detection (first run, new id, removed item stays removed), reorder persistence, hidden hero/toggle when not in `menuIds`, existing menu tests still pass.
- Run build and tests. Report exactly what passed, what failed, and what was not tested on a real device.

## Manual checklist
1. Open and close (button, swipe handle, scrim, Back), on a web page and on the start page.
2. Every item opens the same screen as before.
3. Ad block panel toggles work; count matches.
4. Reorder, close app, reopen: order kept.
5. Animation off in Settings: everything appears instantly.
6. LIST style still works.
