# Overseer Extension UI Contributions (API v1)

This document describes the first supported native host UI contribution surface.

## What it does

A signed XPI may include a root-level `overseer.json` file. Overseer reads this file during local XPI validation and can use the declarations to add or replace supported actions in the Manga Save scan screen.

This is a host UI declaration layered on top of a normal WebExtension. It does not extend Firefox's standard `manifest.json` schema and does not grant additional browser or native privileges.

## Manifest example

Include this file beside `manifest.json` inside the signed XPI:

```json
{
  "apiVersion": 1,
  "contributions": [
    {
      "id": "auto-translate",
      "surface": "manga.save.actions",
      "mode": "add",
      "title": "Auto Translate"
    },
    {
      "id": "custom-scan",
      "surface": "manga.save.actions",
      "mode": "replace",
      "target": "quick_scan",
      "title": "Translate-aware Scan"
    }
  ]
}
```

Current rules:

- `apiVersion` must be `1`.
- At most 64 contributions and 128 KB for the whole file.
- Each ID is stable within its owning Extension. Runtime IDs are namespaced as `extension:<extension-id>:<contribution-id>`.
- The only currently implemented host surface is `manga.save.actions`.
- `mode: "add"` adds an Extension action to the Manga Save screen.
- `mode: "replace"` replaces exactly one supported built-in action slot.
- Supported replacement targets: `quick_scan`, `whole_page_scan`, `read_now`, and `proceed_to_form`.
- An Extension action is enabled only when its owning Extension is installed, enabled, and exposes a live WebExtension toolbar action.
- If more than one Extension attempts to replace the same slot, the built-in action remains. The competing Extension actions appear separately as choices; installation order never determines a winner.

## Runtime behavior and current limitations

In API v1, selecting any contribution invokes that Extension's existing WebExtension toolbar action / popup. A normal WebExtension exposes one browser-action entry point, so multiple contribution buttons declared by the same Extension currently open that same popup; the contribution ID is not yet delivered as a distinct command payload. Use separate Extensions when independent action entry points are required.

The current API does **not** pass the selected manga page bytes, local file paths, or native application objects to the Extension.

GeckoView's native messaging bridge is restricted to privileged/built-in Extension configurations. Do not work around this by installing user-provided XPIs as privileged built-in extensions or by exposing arbitrary Kotlin methods.

Therefore, API v1 can add/replace the host button and open the owning Extension's existing UI, but it is not yet a secure image-processing pipeline. Features such as Auto Translate that need selected page bytes require a separately designed, consent-based, capability-scoped data API in a future version.

The contribution metadata is read from validated local XPI imports and from the HTTPS AMO download flow before handing the archive to GeckoView. The normal GeckoView installation and Mozilla signature enforcement remain authoritative; the metadata parser does not bypass signature checks.

## Lifecycle

- Disabling/uninstalling an Extension removes its actions from the active Manga Save UI.
- Contribution ownership is always tied to the Gecko Extension ID.
- An Extension cannot overwrite another Extension's contribution by reusing the same local ID.
- Keep built-in actions available if a declaration is malformed, unsupported, denied, or conflicting.
- Changes to host surfaces, supported replacement slots, data capabilities, or UI primitives require a Browser APK update. Adding or updating an Extension that uses an already shipped API v1 surface does not require an APK rebuild.
