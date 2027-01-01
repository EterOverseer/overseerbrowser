# TrueSeekr: Incognito Mode, PART 3 of 3 (icon-only Custom Layout editor)

Parts 1 and 2 must already be done. If `swipeUpActions` does not exist, stop and tell me.

## Read this first (rules for the AI)
- Repository `main` (last reviewed commit `da9d136`). **Read the files named here before writing code.** If the code differs from this description, follow the code and tell me what differs. Do not invent classes, APIs or files that you have not checked.
- Do **only** this part. Do not start other parts, refactor unrelated code, rename things, or remove features.
- Do not use placeholders, TODOs, mock data or fake progress.
- Do not add a new browser engine, extension manager, Process Center or scheduler.
- Never weaken file-deletion safety. Never put cookies, passwords or tokens in backups.
- All new text goes in string resources (Thai and default). Colors come from the theme.
- Run the build and tests. In your report list: files changed, what passed, what failed, what you did NOT verify on a device. Never say something works if you did not run it.

## Goal
In `ui/components/LayoutCustomizationScreens.kt`, redesign **only the bottom bar buttons section** so the three gestures are visible at once, using icons only.

## Layout
- Three rows of 6 aligned columns: **ปัดขึ้น** (top), **แตะ** (middle, larger, looks like the navbar), **กดค้าง** (bottom). Fits a 360dp wide phone without horizontal scrolling; touch targets at least 48dp high.
- Below: a palette grid of all available action icons.
- Empty slots have a dashed border. The swipe-up slot above the Media button shows a lock and explains why when tapped.

## Interaction
- No names under icons. While dragging, a floating chip above the finger shows the action name. The target slot highlights.
- Drag from palette to slot: assign. Drag slot to slot in the same row: swap. Drag a slot out: clear it.
- Alternative without dragging: tap an icon (its name appears), then tap a slot.
- "แตะ" row: it defines which buttons are on the bar (max 6, no duplicate buttons). Swapping two buttons moves their swipe and long-press assignments with them. Removing a button removes its two assignments. An empty column accepts nothing above or below.
- Swipe and long-press rows: any supported action, duplicates allowed.
- Every slot has a content description ("ปัดขึ้น ช่อง 3: โหมดเงา").

## Must keep
- Saving, reset to default, restrictions (locked or unsupported actions), and backup use the existing manager. Add new logic to `BrowserCustomLayoutManager`, not inside composables.
- Every setting on the current screen stays reachable (bar heights, haptic, hold progress indicator, per-button display mode, different tap action). Put per-button options in a small sheet opened from the tap slot (an "options" affordance that does not conflict with tap-to-assign).
- The menu items section stays as it is.

## Phone checklist
Assign, swap and clear in all three rows; leave the screen and reopen (kept); the navbar behaves as shown; reset to default; all old settings still present.
