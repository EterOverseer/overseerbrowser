# Overseer Browser — Development Rules

These rules apply to every developer and coding agent working in this repository. Read this file before changing browser UI, navigation, Custom Layout, manga capture/save, downloads, media, WebExtensions, or extension-related permissions.

## 1. Product direction: extensible host UI

Overseer must support **multiple independently installed Extensions contributing features and UI to the Browser itself**. An Extension is not limited to opening its own toolbar popup.

Examples of intended extension contribution points include:

- Browser navigation bar and overflow menu.
- Custom Layout action pickers and button gesture assignments.
- Manga Save screen actions and options (for example, an Auto Translate action beside the existing full-screen/page scan choices).
- Page actions, context menus, and Settings sections.
- Future host workflows that explicitly expose a versioned Extension surface.

Do not implement this as a one-off integration for Auto Translate or any other single Extension. Design the host contract for many Extensions installed at the same time, including Extensions added in the future.

## 2. Important current-state distinction

The existing app already has a GeckoView WebExtensions foundation: installation/management, permission prompts, extension toolbar actions, and popup handling.

However, **a Gecko WebExtension toolbar action is not the same thing as a native Overseer UI contribution**. The current browser action registry and Custom Layout logic are primarily app-defined Kotlin actions. Do not assume that installing an ordinary .xpi can currently inject a new native Compose button or add controls to the Manga Save screen.

Before claiming a feature is dynamically extensible, verify that the required host surface, contribution registration, renderer, action dispatcher, permissions, and lifecycle handling actually exist.

The first implementation of a generic host surface/API requires an APK update. Once that stable surface and its renderer are shipped, compatible Extensions should be installable/updated/removed without rebuilding the APK. Adding a new native capability, a new host surface, a new UI primitive, or changing the host-side API still requires an APK update.

## 3. Required architecture for UI contributions

When implementing Extension-contributed UI, use a **versioned, declarative contribution contract** rather than hardcoding Extension-specific Kotlin branches.

Each contribution must declare at least:

- Owning Extension ID and a stable contribution ID.
- Contribution API/schema version.
- Target surface ID.
- Contribution type (for example: action button, menu item, toggle, settings section, or supported panel).
- Localized title/description and icon reference or supported icon identifier.
- Required capabilities/permissions.
- Optional ordering hint and supported interaction modes.
- Compatibility requirements where needed.

Use namespaced runtime IDs such as **extension:<extension-id>:<contribution-id>**. Never use a bare contribution ID as a global key. Validate IDs and reject duplicates within the same Extension. Two different Extensions may use the same local contribution ID without colliding.

Define stable host surface identifiers (examples: **browser.navbar**, **browser.menu**, **browser.custom_layout**, **manga.save.actions**, **manga.save.options**, **browser.settings.sections**). Treat these as examples until the corresponding surface is implemented and documented. Do not advertise an unsupported surface as available.

Use a small, documented set of host-rendered UI primitives for common controls. For richer Extension-specific interfaces, use an isolated, sandboxed Extension page/view with explicit host messaging. Do not attempt to load arbitrary Kotlin/Compose classes, execute Extension code inside the app process, or grant arbitrary native method access.

## 4. Multiple-Extension and conflict rules

Always design and test for zero, one, and many Extensions.

- Do not store a single global activeExtension, extensionAction, or contribution slot where a collection keyed by Extension and contribution is required.
- Keep contribution ownership explicit. One Extension must not overwrite, unregister, or impersonate another Extension's contributions.
- Allow multiple Extensions to contribute to the same surface. Render each valid contribution independently, subject to the surface's documented capacity and overflow behavior.
- Preserve built-in actions. An Extension must not silently replace, hide, intercept, or change the meaning of a built-in action.
- Built-in action replacement/gesture remapping is allowed only through an explicit user-controlled Custom Layout choice and only where the host API permits it.
- Define deterministic ordering. Apply the user's saved order first; use a stable documented tie-breaker for new contributions. Do not rely on HashMap iteration order.
- Enforce button/item limits through a documented overflow UI. Do not silently discard an Extension action because the built-in layout reached its limit.
- If two Extensions offer similar capabilities (for example, two translation providers), expose both as separate choices. Let the user choose one or configure an explicit pipeline. Never silently run competing providers or let the last-installed Extension win.
- Validate contributions independently. A malformed or incompatible Extension must not prevent other Extensions or the built-in Browser UI from loading.

## 5. Workflow hooks and data contracts

A UI contribution is only the entry point. Any Extension that participates in a host workflow must use a documented, versioned message/API contract.

For Manga Save, keep existing built-in scan options working. An Extension may add a choice such as Auto Translate, but it must not replace the built-in full-screen/page scan paths or alter saving behavior unless the user explicitly chooses that Extension action.

Workflow APIs must define:

- Input/output types and supported formats.
- Whether the Extension receives a copy, read-only handle, or mutable result.
- Ordering and whether multiple Extensions may run in sequence.
- Cancellation, timeout, progress, and error behavior.
- Whether the output is preview-only or may be written to the user's library.
- Storage ownership and cleanup of temporary files.

Use stable IDs and typed messages, not fragile UI text matching, screen scraping, or direct access to private app objects. Do not pass arbitrary filesystem paths or unrestricted native objects to Extensions.

For image processing, specify exactly whether the Extension receives the original image, a working copy, or a page stream; preserve the original until the user-approved result is safely saved. Network transfer or cloud processing must be disclosed and permissioned.

## 6. Security and permissions

- Keep user-installed Extensions at normal WebExtension privilege. Never install user content through a privileged built-in-extension path.
- Never bypass GeckoView signature enforcement or the existing install/permission prompt flow.
- Native bridge calls must be capability-based, allowlisted, validated, and scoped to the calling Extension ID.
- Require explicit user approval for sensitive capabilities (for example: read captured manga pages, transform captured images, write to the manga library, or access browser/tab data).
- Do not give an Extension broad native access just because it declares a UI button.
- Validate every message, payload size, origin/owner, API version, and requested capability on the host side.
- Do not send page contents, images, history, or other user data to a remote service without clear disclosure and the required user consent.
- Disabling or uninstalling an Extension must immediately revoke its contributions, bridge access, callbacks, and pending work.

## 7. Lifecycle, persistence, and compatibility

- Contributions are available only while the owning Extension is installed, enabled, compatible, and authorized.
- Refresh the contribution registry after install, update, enable, disable, uninstall, and browser startup.
- On disable/uninstall, close Extension-owned panels/popups, cancel in-flight work, unregister UI contributions, and release icons, sessions, listeners, and temporary resources.
- Store Custom Layout references using stable namespaced IDs. Handle temporarily unavailable/disabled Extensions without corrupting unrelated layout settings. On uninstall, clean up or visibly mark orphaned references according to the documented migration policy.
- Version the Extension UI API independently from the Browser version. Check declared API compatibility and capabilities at runtime; fail closed for unsupported required capabilities.
- Keep contribution schema changes backward compatible where possible. Provide migrations and tests before removing or changing a published contract.
- A Marketplace catalog or website is a distribution layer, not a source of runtime privileges. Marketplace metadata must not bypass normal installation, signature, compatibility, or permission validation.

## 8. Developer conflict warning — required before UI changes

Before changing any of the following, inspect the Extension Manager, contribution registry/API, affected host surface, and existing tests:

- BrowserActionRegistry, Custom Layout, navbar, menu, gesture routing, or action dispatch.
- Manga capture/scan/save screens, manga image pipeline, or library writes.
- Download, media, page-action, settings, or context-menu UI.
- WebExtension installation, update, disable/uninstall, popup, or native bridge code.

Ask and answer these questions in the implementation/PR description:

1. Does this change add, remove, rename, or change the behavior of a host Extension surface or API?
2. Can multiple Extensions use this feature simultaneously without ID, state, ordering, or UI collisions?
3. Does it preserve existing built-in actions and behavior when no Extension is installed?
4. Are permissions, ownership, cancellation, disable/uninstall cleanup, and API compatibility handled?
5. Does this require an APK update, or is it using an already-shipped compatible Extension API?
6. What tests prove that one Extension cannot break another or the built-in Browser?

Do not add Extension-specific checks such as checking whether extensionId equals "auto-translate" to core Browser UI. Add or extend a generic, documented surface and capability instead.

## 9. Minimum test matrix

For every change to the contribution system, cover as applicable:

- No Extensions installed: built-in UI and workflows remain unchanged.
- One Extension contributes a control to one surface.
- Multiple Extensions contribute to the same and different surfaces.
- Duplicate local contribution IDs from different Extension IDs.
- Invalid schema, unsupported API version, missing capability, and denied permission.
- Extension disabled, uninstalled, updated, or failing during a workflow.
- App restart and Custom Layout persistence with Extension actions.
- Overflow, ordering, and user removal/reordering of Extension controls.
- Two Extensions providing the same type of workflow capability.
- Cancellation, timeout, malformed output, and large payload handling.
- Existing WebExtension toolbar actions and popups continue to work.

Add unit, integration, or Robolectric tests at the layer where the behavior lives. Do not rely only on a successful APK compile.

## 10. Definition of done

An Extension UI feature is not complete merely because its popup opens. It is complete when the host surface discovers and renders its contribution dynamically, dispatches it to the correct owning Extension, enforces permissions, supports multiple Extensions, cleans up lifecycle state, persists user layout safely, and passes the relevant tests.

When documentation or implementation status is uncertain, inspect the actual code and tests. Do not describe a planned contribution API as already implemented.
