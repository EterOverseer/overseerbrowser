# TASK (Part 2 of 2): Backup screen, Schedule Backup and animations

Run only after Part 1 works on a real device (restore verified).

## Rules
- Reuse `BackupService` from Part 1 and the existing Process Center. Do not build a new process list or job queue.
- Use theme colors only (`colorScheme`), must look right on AMOLED black.
- Honor `LocalReducedMotion`: no animations, simple fades.

## 0. Remove the old workspace
Remove `WorkspaceDataManager`, its auto-save (on change and every 30s), fresh-install auto-restore, settings rows, strings and tests that depend on it. Do not delete any folder on the device. Keep importing `workspace.json` through Restore from file.

## 1. New screen "สำรองข้อมูล" (Settings > Data)
Top to bottom:
1. **Vault card**: newest backup files as a stack of cards, each slightly smaller and dimmer than the one above, up to 5 visible; empty slots are dashed. The oldest card that the next run will delete is labelled "ลบรอบหน้า". Below: next run text and an on/off switch.
2. **1 · ทุก**: segmented วัน / สัปดาห์ / เดือน with a sliding pill. สัปดาห์ opens weekday chips; เดือน opens day 1–31 chips (if the month is shorter, use its last day).
3. **2 · เวลา** (00:00–23:59, two snapping wheels with haptic tick) beside **3 · Max Cap** (− number +). **Max Cap minimum 3**, default 3, maximum 10. Pressing − at 3 shows "Max Cap ต่ำสุดคือ 3".
4. **4 · Storage**: chips **Local** (selected) and **SMB** (greyed out, disabled, no form, no function).
5. **Backup Managements** button and a **Storage Management** row.

**Backup Managements** (bottom sheet): file list (date, size, auto/manual), tap to select. Bottom right: **Backup** and **Restore**. Restore must be held **2 seconds** with a fill progress (release early cancels), then a confirm dialog: Replace / Merge / Cancel. Offer an accessibility action that opens the same dialog.

**Storage Management** (bottom sheet): Local with a lock icon (cannot be removed or edited), SMB greyed out, and + / − / Edit buttons all disabled.

## 2. Schedule
- Add `androidx.work:work-runtime-ktx`. WorkManager is only the trigger; the job itself runs through `BackupService` and appears in Process Center and its history (success or failure with reason).
- Time may drift. No exact-alarm permission. If a run was missed, run once when the app next opens. Never run twice for one period.
- Reschedule after reboot, settings change and restore.
- Add schedule settings to `BackupSettingsRegistry`.
- Scheduled file names end with `-auto.zip`.
- **Max Cap counts all backup files (auto + manual).** Delete the oldest only after the new file is verified. Delete only files matching the app's name pattern.
- Missing folder permission: record a failed job and ask the user to re-pick the folder.
- Scheduled runs show no full-screen animation.

## 3. Animation: manual Backup (~3.5s)
Capture the screen with `PixelCopy` and draw it in an overlay above everything.
1. Screen shrinks into a card (750ms)
2. Card squashes down into a folder labelled `2seekr-backup`, folder front covers it, folder does a jelly bounce
3. Folder stretches and flies up into a three-unit server rack; its lights blink while the file is written
4. Rack squashes into a thin bright line in the middle of the screen and disappears
5. The sheet reopens, the new card drops into the stack, cards over Max Cap dissolve (blur, slide away)
The animation must not block or delay the real backup. If it takes longer, keep the lights blinking. On failure skip to an error message, never show success.

## 4. Animation: Restore — the app melts (~2.5s)
The **app itself** turns into liquid; do not drop a separate shape on top.
1. Capture the whole window as a bitmap. Ripple/wobble it for 0.35s.
2. Draw it as about 30 vertical strips. Strips fall with staggered delays (neighbours similar), accelerate, stretch up to 1.55x, rounded bottom ends. A small accent-color liquid wave rises at the bottom edge, then drains.
3. Behind: plain background while the restore is applied.
4. The **new** app (restored theme and data) launches up from below, stretched tall, overshoots, and settles with a jelly bounce (900ms), light haptic.
Start melting only after the file is validated. If applying fails, bounce back the old screen with an error. Release all bitmaps. Block input during the animation.

## Done when
- [ ] Set a time a few minutes ahead with the app closed: a zip appears (some delay is fine) and the job is in history
- [ ] With Max Cap 3, the fourth backup removes only the oldest
- [ ] Max Cap cannot go below 3; SMB cannot be tapped
- [ ] Holding Restore less than 2s does nothing
- [ ] Both animations are smooth and never leave a stuck overlay (also test Back and screen rotation)
- [ ] Nothing writes to `2seekr-gecko` anymore
- [ ] `./gradlew testDebugUnitTest` passes

Report changed files and anything here that did not match the code.
