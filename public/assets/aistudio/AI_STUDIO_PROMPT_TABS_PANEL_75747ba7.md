# Task: top tabs without close buttons, blank start page, side tab panel (TrueSeekr GeckoBrowser)

Checked against commit `da9d136`. The user approved this from a mockup. **Do not change the media player.** Keep GeckoView and the Room schema. UI strings go through string resources; colours come from the theme.

## 1. Top tab strip: close by dragging out
- Remove the × button from every chip, including tabs inside groups. Keep the current chip width limits, so the title gets the freed space.
- Long press lifts the chip (haptic). Then:
  - drag more than about 36dp below the strip and release: **close the tab**. While past that line, the dragged chip turns error-coloured and reads "✕ ปล่อยเพื่อปิด". No drop box or overlay.
  - release on the Media button: move to the Media Player, as now. This wins over closing.
  - drag sideways inside the strip: reorder, as now.
  - drag back up into the strip: nothing closes.
- If the strip is at the bottom of the screen, the closing direction is upward, away from the strip.
- After closing, show "ปิด “<title>” แล้ว" with **เลิกทำ**. Undo restores URL, title, position, group and active state.
- Group chips keep their current behaviour.
- TalkBack: add a "ปิดแท็บ" custom action on each chip.

## 2. Blank start page
- In `StartPage.kt`, remove the bookmarks section (and folders) from the start page. Keep the logo, name and tagline.
- Do not delete bookmark data. Bookmarks stay available from the menu, the bookmark button, and backup.

## 3. Tabs button: side panel with two bubbles
Replace `TabsBottomSheet` with an overlay. **Keep every function it has today**: select, close, new tab, organize mode (also when opened from the menu), group expand/rename/ungroup/close, the exit-group confirmation, "play in Media Player", and dragging a tab to the player.

Layout
- A panel about 62% wide on the right, between the status bar and the navbar, 24dp corners, header "แท็บ N". Each card shows title and host, and keeps its own ×. The active card has a `primary` border.
- On the opposite side, centred vertically: two round bubbles (76dp), **จัดกลุ่ม** and **แท็บใหม่**.
- The navbar stays visible and usable. The Tabs button shows as selected.
- Setting "ตำแหน่งแถบแท็บ: ขวา / ซ้าย" (default ขวา). Left mirrors everything. Register the preference in `BackupSettingsRegistry`.

Background blur
- The page behind is blurred and slightly dimmed (about 40% black). `RenderEffect` does not blur a SurfaceView-backed GeckoView: take a snapshot with `capturePixels()` and blur that bitmap. Below API 31, or if the capture fails, use a 65% dim without blur. Do not reload or re-attach the web view.

Animation
- In: the panel slides from its side with a light spring (about 380ms), cards follow 50ms apart, bubbles pop one after the other, blur fades in.
- Out: the reverse, about 260ms. It must play when closing by tap outside, System Back, the Tabs button or choosing a tab.
- Reduced motion: fade only.

Gestures
- Long press a card and drag: **reorder** (this did not work before; make it work, with auto-scroll at the edges and saved order).
- Drop a card on จัดกลุ่ม: start a group with it (ask for the name as today).
- Drop a card on the navbar Media button: move to the Media Player.
- Tap จัดกลุ่ม: selection mode. Tap cards to select; the bubbles become "✓ รวม (n)" and "✕ ยกเลิก".
- Tap แท็บใหม่: new tab and close the panel.

## Done when (test on a device and report each item; say plainly what you could not test)
1. Drag a chip down to close, then undo. Drag to Media and reorder still work, with no accidental closes in 10 sideways drags.
2. The start page shows no bookmarks; the menu still lists them.
3. The panel opens and closes smoothly with blur, on both sides.
4. Reorder cards, restart the app: the order is kept.
5. Every old tab-sheet function still works.
