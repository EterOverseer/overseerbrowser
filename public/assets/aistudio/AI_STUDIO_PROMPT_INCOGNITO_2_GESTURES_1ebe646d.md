# TrueSeekr: Incognito Mode, PART 2 of 3 (Swipe Active, black hole, move tabs)

Part 1 (incognito profile) must already be done and working. If it is not in the code, stop and tell me.

## Read this first (rules for the AI)
- Repository `main` (last reviewed commit `da9d136`). **Read the files named here before writing code.** If the code differs from this description, follow the code and tell me what differs. Do not invent classes, APIs or files that you have not checked.
- Do **only** this part. Do not start other parts, refactor unrelated code, rename things, or remove features.
- Do not use placeholders, TODOs, mock data or fake progress.
- Do not add a new browser engine, extension manager, Process Center or scheduler.
- Never weaken file-deletion safety. Never put cookies, passwords or tokens in backups.
- All new text goes in string resources (Thai and default). Colors come from the theme.
- Run the build and tests. In your report list: files changed, what passed, what failed, what you did NOT verify on a device. Never say something works if you did not run it.

## A. New action
Add `BrowserActionId.INCOGNITO` ("incognito", ghost icon, label "โหมดเงา") to `BrowserActionRegistry`. It toggles the mode and is allowed for tap, long press, swipe up and the menu.

## B. Swipe Active (bottom navbar only)
- "Swipe up" is a third gesture per bottom bar button, like long press. Add `swipeUpActions` to `BrowserCustomLayoutConfig`, with encode/decode, sanitize, reset to default and backup.
- Default: **Home -> INCOGNITO**, every other button -> NONE. Existing saved layouts without this field get the default. A user who cleared Home must stay cleared (store "home:none" explicitly). Existing tap, long press and display modes must not change.
- **The Media button can never have a swipe-up action** (swipe up expands the player). Keep the current media gestures unchanged.
- Gesture: finger moves up more than 40dp, mostly vertical -> armed. Release while armed runs the action; moving back down cancels. Once it moves past touch slop, cancel the long-press timer. If long press already fired, ignore swipe. A normal tap must still be instant.
- Feedback: the target action icon floats up following the finger, grows and gets a glow when armed, with one haptic tick (respect the existing haptic setting). Buttons with a swipe action show a tiny bar at the top.
- TalkBack: expose the swipe action as a custom accessibility action.

## C. Mode switch transition: black hole
Every mode switch (swipe, bubble, menu) uses this:
1. Take a snapshot with the existing `captureSnapshotBitmap` (GeckoView cannot be scaled or rotated directly). If it is null or takes more than 150ms, use a plain background of the theme color.
2. Full screen overlay: black background with a spinning accretion disc (sweep gradient, accent + white + blue) and a black core.
3. ~600ms: the old screen (snapshot plus bars) shrinks to 0, rotates about 420 degrees, becomes round, brightens.
4. Switch the mode underneath while hidden.
5. ~650ms: the new screen spins out of the hole with a small overshoot.
- Ignore input during the ~1.3s. Recycle bitmaps. No animation keeps running afterwards. Rapid repeat must not start a second transition.
- If menu animation is disabled or system animations are off: a simple short crossfade.

## D. All-tabs panel: third bubble
Next to "จัดกลุ่ม" and "แท็บใหม่" add a third bubble, "โหมดเงา" (in incognito: "กลับปกติ"), in a contrasting fill, appearing with the same staggered spring. It closes the panel, then runs transition C. If the side panel with bubbles does not exist in the code, add the button to the current tabs sheet and tell me. Remove the temporary row from Part 1.

## E. Move a tab between modes by dragging to Home
Works from the top tab strip and from tab cards in the tabs panel.
- While dragging a tab out of the strip, a dashed spinning ring appears over the Home button (bottom center if Home is not on the navbar). Icon: ghost in normal mode, home in incognito.
- Over the ring: it grows and fills. Release there = `moveTabToMode`.
- Release elsewhere outside the strip = close the tab as it does today (keep undo). Release inside the strip = reorder as today. If drag-to-close does not exist yet, add it: more than 36dp below the strip closes.
- Suck-in animation on release over the ring (~560ms): the chip stretches toward the ring, spins about 720 degrees while shrinking to 0, then the ring pulses with a glow. Move the tab after the animation ends. A cancelled gesture moves nothing.
- Moving the active tab selects a neighbour. Moving the last tab creates a home tab. Stay in the current mode.
- Do not capture stale tab objects in `pointerInput` (use `rememberUpdatedState`); this caused a drag bug before.

## Tests and phone checklist
Unit tests: layout decode of old strings, defaults, cleared Home, media swipe blocked, moving tabs.
Phone: swipe up Home both ways; tap and long press still work on all 6 buttons; media swipe up/down unchanged; drag to ring moves; drag elsewhere closes; reorder still works.
