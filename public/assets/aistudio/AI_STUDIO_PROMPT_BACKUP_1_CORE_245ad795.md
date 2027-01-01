# TASK (Part 1 of 2): Backup and Restore that really works

Part 2 adds the new backup screen, scheduling and animations. Do NOT build those now.

## Rules
- Never put passwords, tokens, cookies or site storage into a backup. Keep `SensitiveBackupGuard`.
- Never delete or modify manga files. Never delete the user's existing `2seekr-gecko` folder.
- Keep `WorkspaceDataManager` and the workspace feature working in this part. It is removed in Part 2.
- Use the existing Process Center (`ProcessJobType.EXPORT` / `IMPORT`). Do not create another one.
- No Room schema change.

## What is broken now (verify first)
- `MainActivity` handles `LaunchBackupExportPicker` and `LaunchBackupImportPicker` with `-> Unit`, so nothing opens.
- No button in the UI calls `requestExportBackup()` / `requestImportBackup()`.
- `ImportBackupConfirmDialog` exists; make sure it is actually shown.

## 1. One backup service
Move the export/import logic out of `BrowserViewModel` into a `BackupService` that does not depend on the ViewModel (Part 2 runs it from a background worker). Reuse `BrowserBackupZipCodec`, `exportBackupSnapshot()` and `applyBackupSnapshot()`.

## 2. Backup folder `2seekr-backup`
- Create it inside the root folder chosen at first setup (same level as MangaFolder). Store its URI as a device-local setting, not included in backups.
- Existing users: derive the root from the current workspace or manga folder URI (see `legacyRootTreeUriFromMangaFolder`). If that fails or permission is missing, ask the user to pick the root folder.
- It holds only backup zips, named `2seekr-backup-yyyyMMdd-HHmmss-manual.zip`.
- Write to a temporary file, verify it decodes with matching checksums, then rename. A failed backup must not leave a half file or delete anything.

## 3. Complete the backup content
Already included: settings, tabs, groups, bookmarks and folders, history, site settings, block rules, ad filter lists, manga presets/tags/reading progress, directories.
Add, as new optional fields in `data/app-data.json` (bump the version; old files must still import):
- **Extensions**: id, name, version, source, enabled. No extension storage.
- **Downloads list**: fileName, url, mimeType, createdAt. Records only.
- **Process history**: finished jobs and activity logs, limited by `process_center_log_retention_days`. Unfinished jobs are not restored.
Keep within the codec's per-entry size limit; trim oldest logs first.

Restore rules:
- Extensions are never installed silently. After restore show "Extensions to reinstall" with an Install button each; normal permission approval applies.
- Not included, and say so in the confirm dialog: Incognito tabs, tab back/forward history, website logins, manga files.

## 4. UI for this part (temporary, simple)
In Settings > Data: **Backup now**, **Restore from file** (system file picker, accepts `.zip` and the old `workspace.json`), and a list of files in `2seekr-backup`.
Restore always shows a confirm dialog with counts and two choices: **Replace** or **Merge** (existing `ImportMode`).

On `InitialSetupScreen` add a "Restore from backup" button that works before anything else is configured. After restore, re-ask folder access only where Android permission is missing.

## 5. Android automatic backup
The manifest currently lets Android upload almost all app data, which includes the browser profile. Set `android:allowBackup="false"` and exclude all data in `data_extraction_rules.xml` cloud backup.

## Done when
- [ ] Backup now creates a zip in `2seekr-backup`
- [ ] Clear app data → setup screen → Restore from backup → tabs, groups, bookmarks, history, theme and navbar layout come back
- [ ] An old `workspace.json` can be restored
- [ ] A corrupted file is rejected and nothing changes
- [ ] Both jobs appear in Process Center history
- [ ] `./gradlew testDebugUnitTest` passes (add round-trip tests for the new fields and for an old-version file)

Report changed files and anything here that did not match the code.
