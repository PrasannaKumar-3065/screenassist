# Automation Edition — AE-2 bounded screen observation

AE-2 adds explicitly requested, local accessibility-tree inspection to the separate Automation Edition. It does not add clicks, typing, scrolling, gesture dispatch, screenshots, Gemini requests, or any other device action. The standard edition ID remains `p.agent(.debug)` and its source manifest/configuration does not register the AccessibilityService.

## Capability and consent boundary

Only `app/src/automation/res/xml/screen_agent_accessibility_service.xml` changes the service capability. It enables window-content retrieval and `flagRetrieveInteractiveWindows`; it listens only for window state, window list, content, and scroll events. Event callbacks retain no event text, package, node, or payload. They only invalidate a prior in-memory observation and cancel a pending inspection. Every tree read requires an explicitly started session and a tap on **Inspect current screen**. Enabling the service alone does not start a session. Android Settings remains the only way to enable/disable the service. Enablement detection requires Android's global accessibility switch and the exact service component in `Settings.Secure`, with `AccessibilityManager` as an OEM fallback; the RMX3771 connected run exposed an OEM mismatch in the previous API-list-only check.

Users can list excluded Android package names in Automation Settings before starting a session. If the active package is excluded, its tree is not traversed and the UI reports access denied. For other windows the service reads only root package metadata to apply the exclusion before traversing content. Exclusions and session IDs are process-memory-only.

## Pipeline and snapshot

`ScreenAgentAccessibilityService` is the only Android-node boundary. It runs requests on one lifecycle-bound executor, obtains active and eligible interactive-window roots, and wraps them in `AccessibilityNodeMapper.NodeAccessor`. The mapper converts nodes into application-owned `ScreenNode` records. The service releases retrieved Android nodes when mapping completes. `ScreenInspector` assembles an immutable `ScreenSnapshot` and `ScreenWindow` list. Snapshots exist only in process memory; no database, file, cache, network, Gemini, log, or document/memory API receives them.

Snapshots include an unpredictable snapshot ID, capture time, current session ID and screen generation, active package/window, screen dimensions, per-window bounds and root node ID, snapshot-local node IDs, parent/child IDs, safe labels, class/package, state flags, bounds, node/depth counts, truncation reasons, outcome status and redaction count. No live Android node references are present in the model. A screen-change event increments the screen generation, cancels an in-flight request, drops the current snapshot and causes the UI to require a fresh explicit inspection. Stop, service interruption/disconnection, and Clear Snapshot also invalidate the snapshot. Content/scroll events caused by the inspector's own status/tree rendering are ignored so the result does not immediately invalidate itself; in-app navigation clears the snapshot directly, while window transitions and events from other apps still invalidate it.

## Limits and redaction

Defaults are centralized in `NodeTraversalLimits.DEFAULT`:

| Limit | Default |
|---|---:|
| Nodes across snapshot | 300 |
| Tree depth | 30 |
| Text or description per node | 300 characters each |
| Aggregate text and descriptions | 24 KiB UTF-8 |
| Interactive windows | 5 |
| Children visited per node | 50 |
| Inspection duration | 2 seconds |

Truncation is explicit and names the reached limits. The traversal is iterative, checks cancellation/deadline at each node, and a separate watchdog bounds the inspection request to 2 seconds. It skips null children, detects repeated node identities, releases Android node objects after mapping, and treats stale-node exceptions as partial output. Invalid/negative/off-screen bounds are clamped where screen dimensions are available. The traversal does not report unavailable content as an empty screen. Android framework/Binder calls can be non-interruptible; if one stalls, the UI request times out and the worker is interrupted, but Android may delay worker recovery until that call returns.

Password and editable values are never read into DTOs. Password-like, OTP/authentication/security-code labels and card-number-like values are conservatively omitted and marked redacted. Sensitive content detection is heuristic; it cannot identify every sensitive UI. The service reports generic access/content-unavailable failures when Android withholds a root. Accessibility APIs do not provide a reliable general-purpose `FLAG_SECURE` signal for every app, so AE-2 cannot always distinguish protected content from apps that simply expose no semantic nodes. `PROTECTED_CONTENT` remains a modeled status for a future reliable signal; no screenshot fallback is used.

## Inspector UI and compatibility

The Automation Edition has an explicit Screen Inspector page. It shows package/window, status, counts, truncation/redaction, and expandable/collapsible accessible hierarchy. The UI offers **Inspect current screen** and **Clear Snapshot**. It does not refresh automatically; changes instead mark the previous view stale. Standard ScreenAgent has no Screen Inspector entry point.

No automated app interaction was used for compatibility checks. Synthetic fixtures exercise normal trees, empty/unavailable roots, depth/node/text caps, UTF-8 aggregate bounds, repeated/stale/null references, sensitive fields, package exclusions, immutable snapshots, and multiple windows. App-specific accessibility output remains dependent on each app and Android/OEM behavior. WebViews, canvas/custom-rendered interfaces, virtual nodes, dialogs/popups, keyboards and secure/protected screens can expose partial or no labels. AE-2 does not infer missing controls.

The original AE-0 audit was not present as a repository file when this milestone began; AE-1 architecture and the supplied AE-2 prompt were used as the in-tree baseline. Android/OEM manual validation on RMX3771 remains a separate step because accessibility-service enablement requires the device owner to grant it in Android Settings. No settings state is changed by this implementation or its tests.
