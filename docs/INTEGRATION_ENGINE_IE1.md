# Integration Engine IE-1 — Android intent handoffs

## Scope and status

IE-1 adds only explicit, user-confirmed Android Intent handoffs. It does not connect Gemini output to execution. The UI creates an application-owned `ActionRequest` from information the user entered or reviewed, validates it, displays the normalized values, and mints a short-lived confirmation only inside the positive button callback. The `IntegrationCoordinator` then validates and executes the exact request. A successful Android launch is reported as `HANDED_OFF`, never as sent, completed, navigated, or submitted.

The product plan currently defers general integrations to Direction C. This limited IE-1 work was separately requested and does not enable service APIs or autonomous action proposals. The IE-0 planned registry remains available; Android UI uses the separate `ActionRegistry.androidIntentDefaults()` registry.

## Available capabilities

| ID | Intent behavior |
| --- | --- |
| `email.compose` | `ACTION_SENDTO` + `mailto:` without attachments; `ACTION_SEND` / `ACTION_SEND_MULTIPLE` with explicit attachments. No sending. |
| `maps.directions` | `ACTION_VIEW` with an encoded Maps URL (`api=1`). No location permission. |
| `browser.open_url` | `ACTION_VIEW`; validated HTTPS only. |
| `phone.dial` | `ACTION_DIAL` with validated `tel:` data. No call permission and no call initiation. |
| `share.text` | `ACTION_SEND` `text/plain` in Android's chooser. |
| `share.document` | `ACTION_SEND` / `ACTION_SEND_MULTIPLE` with selected document URIs. |
| `document.open` | `ACTION_VIEW` with the selected document's validated MIME type. |

Calendar and Gmail service APIs remain `PLANNED` and have no adapter. No app package names are accepted. Implicit intents are used; there is no installed-app inventory permission or `<queries>` declaration.

## Attachment handling

Document IDs are resolved through `DocumentRepository`. Only its private original for TXT, Markdown, or PDF is copied. Paths and URIs supplied by a model are not accepted. Staged filenames are generated UUIDs; a provider query reports the original display name from private sidecar metadata. Staged files are stored under `cache/outbound_share/<batch-uuid>/`.

The AndroidX FileProvider is non-exported, grants URI permissions only, and exposes only `cache/outbound_share/`. Intents include read grants and ClipData containing every URI. There are no broad file permissions or persistent grants. Per-file size is limited to the existing 20 MiB document limit; at most five files and 100 MiB total may be staged. Temporary batches expire after 24 hours, are cleaned on app start/resume, and are evicted oldest-first if the cache budget is exceeded. They are not deleted immediately after launch because the receiver may read asynchronously. Clear-all removes the complete app cache, including staged handoffs. Expiry cleanup needs the app to run again; Android cache eviction can remove a staged item sooner under storage pressure.

## User review and errors

Email drafts use the edited text in the review field. Recipients and optional CC/BCC, subject, and body are editable; `[NEEDED: ...]` recipient placeholders are not passed. The user explicitly selects zero to five attachments. The confirmation preview displays the normalized fields and selected names/sizes, and warns that some receiving apps may ignore email extras. No attachments are selected automatically.

Documents have Open and Share actions in their details. The document library has a separate multi-select Share action. The chat screen accepts user-entered HTTPS addresses, directions destinations/origin/travel mode, and phone numbers; it does not extract and act on unverified model text. Reviewed chat output has a Share action. Each action has a review/confirmation step and a single-use coordinator execution ID. The chooser is launched on the main thread; file preparation is done on the existing worker executor.

Missing handlers, missing/deleted documents, unsafe URLs, invalid addresses/numbers, and staging failures return safe user-facing messages. Android's resolver may itself show an empty state on devices with no compatible app; ScreenAgent does not scan installed applications to predict handler availability.

## Dependencies and policy boundary

`androidx.core:core:1.13.1` is declared directly because source uses AndroidX `FileProvider`. It is Apache-2.0 licensed. It was already present transitively through the PDF dependency, so this makes an existing runtime library an explicit direct dependency rather than adding another runtime component.

The existing manifest permission set remains INTERNET only. IE-1 adds one non-exported FileProvider with a cache-only path. No AccessibilityService, call, microphone, foreground-service, screen-capture, or package-enumeration permission is introduced. This is an engineering boundary description, not a Google Play compliance claim.

## Validation status

JVM tests validate registry availability, planned service APIs, argument limits and recipient/URL/travel-mode schemas. Android instrumentation tests inspect encoded Maps URLs, browser/dial intents, email extras, multi-URI ClipData/grants, provider metadata, and temporary-file expiry/partial-failure cleanup. Current RMX3771 checks and remaining device gaps are recorded in [IE-1.1 verification](INTEGRATION_ENGINE_IE1_1.md).

IE-1.1 fixes email draft field extraction, the email editor layout, direct dialer/default-email resolution, human-readable directions and Maps place search. See [IE-1.1 verification](INTEGRATION_ENGINE_IE1_1.md) for the updated device evidence and remaining visual checks.
