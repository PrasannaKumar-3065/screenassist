# Automation Engine AE-5

AE-5 adds `screen.inspect` to Automation task tool calls only. The Standard flavor continues to use `androidIntentDefaults()` and has no `screen.inspect` declaration or AccessibilityService registration. The Automation flavor adds the read-only tool through `ActionRegistry.automationTaskDefaults()`; no click, type, scroll, gesture, or screen-capture capability is registered.

## One-request data flow

1. A user starts a bounded Automation task from Chat. Gemini may request `screen.inspect` as a tool call.
2. The task controller reads the current foreground package from the Automation service. It rejects the app itself and session-excluded packages.
3. If this task has not approved that package, a blocking chat dialog identifies the application and explains the exact text/description disclosure to Google Gemini. Consent is per task and package. Denial returns a `DENIED` tool result without obtaining a snapshot.
4. The service performs one fresh active application-window inspection on its bounded inspector worker. The result is returned only through the callback; it is not published to the diagnostic snapshot store.
5. `ScreenObservation` checks session and screen generation, package identity and freshness, rejects sensitive/oversized observations, strips editable values, redacts email/phone patterns, and serializes a stable JSON DTO. Only that DTO is returned under the matching Gemini function call ID.
6. Gemini continues the existing bounded multi-turn loop. The user can stop the task at any time; cancellation dismisses a pending consent dialog and cancels the Gemini request.

Payload fields: `status`, `package_name`, optional `application_label`, `truncated`, and (only for `OBSERVED`) `nodes`. Each node includes local `id`, `parent_id`, `children`, `class_name`, `text`, `content_description`, and read-only `clickable`, `scrollable`, `enabled`, and `focused` metadata. Bounds, action lists, Android objects, screenshots and non-active windows are omitted. Limits are at most 300 nodes, depth 30, 300 characters per field, 50 children per node, 24 KiB serialized payload, and a 2-second service inspection watchdog. Freshness is limited to 2.5 seconds.

## Privacy and limits

Editable and password values are omitted by the existing mapper and serializer. Labels/patterns for credentials, OTPs, payment-card/account data and long credential-like tokens block the whole observation. Email and likely phone numbers are redacted. Service/session exclusions are honored. Raw observations are not logged, persisted, added to timeline events, or sent to the Standard edition. The task timeline contains only consent/status events and package metadata; while a request is in flight, Chat displays that an approved observation is being sent to Google Gemini.

These checks are heuristic. They do not guarantee that all personal data is detected or removed; users should deny observation on a screen they do not want to share. A screen observation is untrusted context and cannot grant new capabilities. Navigation remains limited to the pre-existing six tools.

## Verification

Run both flavors with:

```powershell
.\gradlew.bat --no-daemon :app:assembleDebug :app:testDebugUnitTest :app:connectedDebugAndroidTest :app:lintDebug
```

Verification on RMX3771 / Android 15, 2026-12-21: `:app:assembleDebug`, `:app:testDebugUnitTest`, `:app:connectedDebugAndroidTest`, and `:app:lintDebug` completed successfully. Unit results: 204 Standard and 204 Automation, zero failures. Connected results: Standard 65 tests, zero failures/skips; Automation 65 tests, zero failures and one skipped service-dependent test. The skipped test requires the owner to enable the AccessibilityService. The latest Automation debug APK was installed and launched on RMX3771. Manual AE-5 Gemini consent/observation was not completed because Android reported the service disabled (`accessibility_enabled=0`) after the connected-test runner; the app cannot enable this user-controlled service. Automated tests do not prove live Gemini consent or observation behavior.
