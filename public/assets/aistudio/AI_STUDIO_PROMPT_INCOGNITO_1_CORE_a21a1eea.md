# TrueSeekr: Incognito Mode, PART 1 of 3 (profile, data, safety)

## Read this first (rules for the AI)
- Repository `main` (last reviewed commit `da9d136`). **Read the files named here before writing code.** If the code differs from this description, follow the code and tell me what differs. Do not invent classes, APIs or files that you have not checked.
- Do **only** this part. Do not start other parts, refactor unrelated code, rename things, or remove features.
- Do not use placeholders, TODOs, mock data or fake progress.
- Do not add a new browser engine, extension manager, Process Center or scheduler.
- Never weaken file-deletion safety. Never put cookies, passwords or tokens in backups.
- All new text goes in string resources (Thai and default). Colors come from the theme.
- Run the build and tests. In your report list: files changed, what passed, what failed, what you did NOT verify on a device. Never say something works if you did not run it.

## Goal
A second browsing space called "โหมดเงา" (Incognito). It behaves like a separate profile:
- Its own cookies, logins and site storage.
- Its tabs and logins **stay** after leaving the mode and after restarting the app.
- **No browsing history** is recorded.
- Extensions (including uBlock Origin) work in it.
- No fingerprint or PIN lock.

## Engine (`browser/engine/GeckoBrowserEngine.kt`, `BrowserEngine.kt`)
- Do **not** use `usePrivateMode(true)` for this. Private mode is memory-only. Keep `usePrivateMode(false)` and set `GeckoSessionSettings.Builder().contextId("trueseekr_incognito")` for incognito tabs only. Put the id in one constant.
- `contextId` can only be set when a session is created. Add the flag to `BrowserEngineSettings`, set it in `getOrCreateSession` from the tab, and make sure `applySettings` (desktop mode toggle) keeps it.
- Popups and new windows opened from an incognito tab (`onNewSession` / `onOpenNewTabRequested`, and extension `onNewTab`) must create **incognito** tabs.

## Database
- Add `isIncognito: Boolean = false` to `TabEntity` and `TabGroupEntity` (each group belongs to one mode).
- Room version 8 -> 9 with an explicit `MIGRATION_8_9` (`ALTER TABLE ... ADD COLUMN isIncognito INTEGER NOT NULL DEFAULT 0` for `tabs` and `tab_groups`), registered in `addMigrations`.
- **Important:** `BrowserDatabase` uses `fallbackToDestructiveMigration`. A wrong or missing migration silently deletes user data. Add a migration test proving tabs, bookmarks and history survive 8 -> 9. Check `equals`/`hashCode` of `TabEntity` too.

## State and tab logic (`ui/BrowserViewModel.kt`)
- Persist the active tab id separately per mode. The app always **starts in normal mode**.
- The UI shows only tabs and groups of the current mode (strip, tab sheet/panel, counts, long-press lists).
- **Danger:** `closeTab`, `saveTabWorkspace`, `TabGroupManager.normalize`, group operations, "close all" and reorder work on tab lists and delete groups that are not in the list. They must never delete or move tabs/groups of the other mode. Audit every caller and add tests.
- Closing the last tab of a mode creates a new home tab in that same mode.
- `openNewTab` creates a tab in the current mode. Links coming from other apps open in **normal** mode (switch to it).
- Switching mode does not close sessions of the other mode.
- Add one function `moveTabToMode(tabId, toIncognito)`: close its session, drop `savedStateBlob` (so no state crosses profiles), set the flag, clear `groupId`, and let it reload by URL in the new profile.
- The hidden media tab keeps its own mode and keeps playing across mode switches.

## What incognito tabs must NOT write
- `recordHistory`, recent pages, `RecentlyClosedTabsStore`, search/URL suggestions.
- Any log that stores a URL or title (media event log, process activity log). Do not log incognito URLs.
- Backup export (`BrowserDataBackupCodec`, `BrowserBackupZipCodec`, `WorkspaceDataManager`): exclude incognito tabs and groups. Import with REPLACE must not delete them.
Bookmarks added by the user and downloaded files are normal and shared.

## Temporary way to test (Part 2 replaces it)
Add a row "โหมดเงา / กลับโหมดปกติ" at the top of the existing tabs sheet. Use a clearly different accent (warm amber, about #E9A866, warm dark surfaces) while incognito is active, by overriding the color scheme in one place.

## Verify, and report honestly
Check that downloads and manga capture started from an incognito tab use the incognito cookies. If they cannot, do not fake it: tell me.

## My phone checklist (write it in your report too)
1. Log in to a site in normal mode; open it in incognito: logged out.
2. Log in inside incognito, close the app, reopen, enter incognito: tabs and login still there.
3. Visit pages in incognito: nothing new in History.
4. uBlock still blocks ads in incognito.
5. Old normal tabs, groups and bookmarks are all still there after updating.
