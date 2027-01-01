# TrueSeekr: tab drag v2 (gates under the tab strip, labelled zones, no X)

## Rules for the AI
- Repository `main` (last reviewed `5309b19`). Read `ui/components/DropDockOverlay.kt`, the drag code in `TabStripBar.kt` and `TabsSidePanelOverlay.kt`, and its use in `MainActivity.kt` first. If the code differs from this text, follow the code and tell me.
- Change only the drag overlay. Keep the existing actions (move mode, send to Media, close with undo, reorder, cancel) and eligibility rules. Do not touch the mode transition.
- New text in string resources (Thai and default). Build, test, and report what was not verified on a device.

## Why
The pads at the bottom are too far on a 6.7" screen, the user cannot tell which area does what, and dropping on "empty" space closes the tab without saying so.

## Layout while a tab is outside the strip
1. **Cancel zone** (covers the tab strip, ~54dp): neutral dashed panel, "↑ ปล่อยตรงนี้ = ยกเลิก".
2. **Delete zone**: everything from just below the strip to the bottom of the screen (8dp margins, 22dp corners). Red dashed border, faint red fill; stronger and solid when it is the current zone. Near its bottom: trash icon, "ปล่อยตรงนี้ = ลบแท็บ", small text "แท็บจะสลายไป กดเลิกทำได้". No X icon anywhere; remove the "release to close" X text.
3. **Two round gates** floating inside the delete zone, about 40dp below the strip, ~92dp wide: left = โหมดเงา (amber ghost; "โหมดปกติ" with home icon in incognito), right = Media (theme primary, note). Spinning ring around each, label below. They replace the bottom pads.
4. The navbar fades out as today (never resize GeckoView).
- Gates win over the delete zone. Hit radius ~72dp from gate centre. Within ~140dp a gate leans slightly toward the finger; when hit it scales to 1.28, glows, one haptic tick.
- Media not allowed for this tab: gate dimmed, label "หน้านี้เล่นไม่ได้"; releasing there keeps the tab.
- Under the dragged card always show a pill naming the current result: ยกเลิก / ลบแท็บ / ไปโหมดเงา (ไปโหมดปกติ) / ไป Media / เล่นเพลงไม่ได้. The card border uses the same colour.
- Tab strip at the bottom: mirror the layout (cancel on the strip, gates above it).

## Effects
- In the delete zone the card has a dashed edge and sheds a few particles.
- Release to delete: the card breaks into many small particles that drift and fade (~700ms). Close the tab immediately; particles are only visual. Cap the particle count (~200) and stop the frame loop when done.
- Release on a gate: card squashes and is sucked in (~340ms), gate pulses, then the action runs.
- Cancel: card returns to the strip.
- Animation disabled: no particles, suck or lean.

## Phone checklist
Each zone shows the right label and does exactly that; both gates reachable with a short drag; start-page tab refused by Media; delete then undo; cancel; everything restored after a cancelled gesture; works from the tabs panel and in both modes.
