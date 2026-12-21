# ScreenAgent Automation AE-3 — Navigation

AE-3 adds explicitly confirmed navigation in the Automation edition. The standard edition does not include the Android device-navigation catalogue entry or service, and its merged manifest remains unchanged.

## Architecture

`automation.navigation` defines requests/results, a serialized controller, a catalogue-only launcher, a package/window tracker, a foreground verifier, a Recent Apps adapter, and a conservative task-card selector. The service is the only Android implementation boundary. `AutomationNavigationAdapter` exposes `device.*` actions through the existing ActionRegistry and IntegrationCoordinator. Every Gemini proposal still waits for the existing explicit review dialog; proposals alone do not execute navigation.

Application targets are `ApplicationCatalog` IDs. The launcher checks the catalogue's package candidates and a launch intent; Gemini cannot supply package names or classes. Foreground tracking records package/window identity and timestamps only. It does not read node text. Own-package and input-method events are excluded.

## Supported actions

| Action | Behavior |
|---|---|
| `device.launch_app` | Launches an installed catalogue app and reports success only after a matching foreground transition. |
| `device.open_recents` | Calls `GLOBAL_ACTION_RECENTS` and verifies a foreground/window transition. The user selects the task. |
| `device.switch_app` | Opens Recents and selects only one fresh, unique, clickable task card matched to the target catalogue app. If the hierarchy is missing, stale or ambiguous, Recents stays open and the user is asked to select manually. |
| `device.back` / `device.home` | Calls the matching AccessibilityService global action, checks its result and waits for a window transition. |
| `device.current_app` | Returns package, known catalogue ID/name, window ID, observation time and freshness. Unknown package names remain unmatched. |

Only one navigation request may execute at a time. Stop, cancellation, service interruption and disconnection invalidate pending requests. A reconnect does not start a session. Identical device navigation proposals in one Gemini response are rejected before any review or execution.

## Quick-action panel

The panel now uses a bounded height, keeps Pause/Resume, Stop and Close in a pinned bottom bar, and places the result summary and navigation controls in one scroll region. The hierarchy starts collapsed and expands only after the user taps **Show hierarchy**. It continues to use `TYPE_ACCESSIBILITY_OVERLAY`; it requests no overlay permission.

## Platform limitations

Task-card semantics differ by Android launcher and OEM. AE-3 selects a card only when the requested app can be matched unambiguously to a fresh clickable node in one window. Localization, duplicate labels, custom-rendered Recents cards and hidden task semantics lead to manual selection. `getLaunchIntentForPackage` can be unavailable even for installed applications. Foreground verification has a bounded four-second wait. No task enumeration through ActivityManager is used.

## Validation record

Unit tests use synthetic catalogue, foreground and task-card fixtures. Connected tests and RMX3771 navigation flows must be recorded separately; a successful build is not device evidence. The standard edition remains separate. AE-3 adds package visibility `<queries>` entries only to the Automation flavor and adds no permissions, gesture capability, screenshot capability or MediaProjection.

Latest worktree verification: both unit-test variants, `assembleDebug`, and `lintDebug` passed. The RMX3771 received the latest Automation debug APK and Android reported the service enabled and bound. No AE-3 navigation flow was manually verified on that build. During the aggregate connected run, Android was observed with `accessibility_enabled=0`; after the latest APK installation it reported enabled and bound again. The connected suite hung in an Espresso root-view wait after 3 of 64 Automation tests and was stopped. Do not treat this connected run as a pass.

Manual RMX3771 checklist still required: start a session in the app; use the reviewed `device.launch_app` flow to launch YouTube; verify `device.current_app`; open Recent Apps; switch to Gmail only if the card is uniquely identified (otherwise verify the manual-selection message); switch back to YouTube; use Back and Home; confirm the session remains active; inspect, expand/collapse the hierarchy in the accessibility-button panel; stop the session and confirm a later navigation proposal is rejected. Do not press controls inside YouTube or Gmail during this navigation check.
