# ScreenAgent Automation AE-2.1

## Session lifecycle finding

The session controller is process scoped; `MainActivity` has no `onPause()` or `onStop()` path that stops a session. The actual stop path was service loss: `ScreenAgentAccessibilityService.onUnbind()`/`onDestroy()` detach the service and publish disconnected, and `AutomationSessionController.onServiceStatus()` invalidates an active session on disconnect. Reconnection leaves a stopped/disconnected session inactive until the user presses Start again. Earlier builds did not register Android's Accessibility Button, so a system button press had no ScreenAgent callback to open a panel; the observed connection loss must be distinguished from the button press itself on the device.

## Button and quick panel

Automation service metadata requests `flagRequestAccessibilityButton`; the service also registers an `AccessibilityButtonController` callback after connection, reports availability, and unregisters it on disconnect. A press opens a compact service-owned `TYPE_ACCESSIBILITY_OVERLAY`. The overlay requests no `SYSTEM_ALERT_WINDOW` permission. It has Inspect, Pause/Resume, Stop and Close controls, outside-tap and Back dismissal, and bounded scrolling for result details.

The panel is a user interface only. It has no accessibility node actions, gestures, screenshots, Gemini requests or persistent storage. Pause preserves the active session but prevents inspection. Stop invalidates the session and clears its snapshot.

## Foreground inspection

The button callback records the foreground application window before the panel appears. Inspection dismisses the panel first, then selects a current active/focused `TYPE_APPLICATION` window, preferring the previously observed package/window identity when it remains foreground. The observer's own package, accessibility overlays, input method and excluded packages are not selected for external-app requests. A request with no eligible target yields `NO_ACTIVE_WINDOW`. The normal in-Activity inspector can still inspect ScreenAgent itself.

Results remain in process memory and appear in the overlay with app label (or package fallback), package, status, node/redaction counts, truncation and a scrollable hierarchy. Existing AE-2 limits and redaction remain in force. Window changes invalidate the live snapshot; the visible quick-panel result can be dismissed or replaced by another inspection.

## Accessibility shortcut fallback

The Accessibility Button is the primary trigger. If Android reports it unavailable, check the device's Settings → Accessibility → Accessibility shortcut / Accessibility button page and select ScreenAgent Automation if offered. OEM names and availability vary. ScreenAgent does not intercept volume keys or request ordinary overlay permission.

## Device verification still required

Verify actual button availability and use on RMX3771 / Android 15, including YouTube, Gmail and Maps foreground identity, panel dismissal, session persistence, and explicit Stop. Android consent must be granted manually. Do not use ADB to grant or bypass service access, and do not interact with controls inside the observed apps.
