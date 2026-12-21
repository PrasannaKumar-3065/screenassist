# Automation Edition — AE-1 Foundation

> AE-1 describes the original service-only milestone. Its configuration/status descriptions below are historical; bounded local inspection was added in [AE-2](AUTOMATION_AE2.md).

AE-1 adds an isolated Gradle `automation` product flavor. It only registers the Android AccessibilityService, reports its lifecycle state, and supports an explicitly started, non-executing session. It does not inspect accessibility nodes, read screen text, capture screenshots, dispatch gestures, launch apps, or call Gemini for automation.

## Variant identity and data separation

| Variant | Application ID | Install behavior |
|---|---|---|
| Standard debug | `p.agent.debug` | Existing ScreenAgent B debug identity |
| Standard release | `p.agent` | Existing ScreenAgent B release identity |
| Automation debug | `p.agent.automation.debug` | Installs alongside both standard identities |
| Automation release | `p.agent.automation` | Separate app-private files, database, preferences, and Android Keystore namespace |

No automatic data migration is performed. The application IDs must remain stable after distribution if upgrades are expected. No production signing key is generated or configured by AE-1.

Build tasks:

```powershell
.\gradlew.bat :app:assembleStandardDebug
.\gradlew.bat :app:assembleAutomationDebug
.\gradlew.bat :app:assembleStandardRelease
.\gradlew.bat :app:assembleAutomationRelease
```

## Service declaration and least capability

Only `src/automation/AndroidManifest.xml` declares `p.automation.service.ScreenAgentAccessibilityService`. The service uses `BIND_ACCESSIBILITY_SERVICE`, the standard accessibility-service intent action, `exported="true"`, and the service metadata XML. The XML requests only window-state-transition events and explicitly sets `canRetrieveWindowContent`, `canPerformGestures`, and `canTakeScreenshot` to false. It does not identify itself as an accessibility tool.

The callback records timestamps for connection changes and window transitions. It does not retain events, package names, text, node references, screenshots, or user content. The service does no network, Gemini, file, or workflow work. `onInterrupt`, `onUnbind`, and `onDestroy` invalidate a started session; reconnecting does not start a session.

## User flow and session behavior

The Automation Settings screen explains future service access, shows the application identity and service/session state, and opens Android Accessibility Settings or app details through ordinary Settings intents. Android remains responsible for enabling the service. Android 13 and later may require the user to allow restricted settings for a sideloaded app; the app provides instructions and does not bypass the restriction.

The root session bar remains visible across app screens. Start requires the service to be enabled and connected and moves the controller to `READY`; this state means only that the user started an empty session. Stop increments a generation counter and immediately invalidates the session. Service enablement alone never starts a session. Stop is an in-app control and does not depend on notification permission.

No notification permission or foreground service is added. A future persistent notification may expose an explicit Stop action while a real automation session runs, but should be implemented only with that later session runtime. The in-app Stop action remains mandatory even if notifications are denied.

## Capability extension plan

- AE-2 may add bounded node-tree retrieval: then enable `canRetrieveWindowContent`; add `FLAG_RETRIEVE_INTERACTIVE_WINDOWS` only if multiple interactive windows are needed. No screenshot or gesture capability is implied.
- A later gesture milestone may add `canPerformGestures` with one-step execution, operation limits, cancellation, and callback-based verification.
- A later visual-context milestone may add `canTakeScreenshot` only with explicit per-request disclosure/consent, local redaction, bounded images, and a policy for secure windows. Screenshot data must not enter Gemini requests by default.

Every capability addition requires its own tests, disclosure update, and merged-manifest inspection. Passwords, OTPs, credentials, finance/payment, purchases/transfers, permission/security changes, account deletion, and external send/post/publish/submit/delete operations are hard-denied by the local `AutomationPolicy` interface and cannot be enabled by model tool calls.

## Known limits and release blockers

- Service enablement and connection are different states; on process startup the UI reports disconnected until a service callback is observed.
- Last connection/window-transition timestamps are process-local and are lost when the app process restarts. They contain no target-app text.
- Android/OEM settings labels and the availability of “Allow restricted settings” can differ.
- The original `p.agent` APK certificate is known, but the matching private signing key was not found in the repository. Keep the Automation Edition on its separate ID and resolve signing before distributing upgrades.
- The current service is a foundation only. No automation controls other apps in AE-1.
