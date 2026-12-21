# Automation Engine AE-4

AE-4 adds a process-memory task controller for bounded navigation tasks in the Automation edition. It is separate from `AutomationSessionController`; that controller still owns explicit session start, service readiness, pause state and session generation.

## Task orchestration

`AutomationTaskController` owns task state, one sequential Gemini tool-call loop, task cancellation, pause/resume checks, operation/deadline budgets and safe activity events. The worker accepts only the six registered navigation tools: `device.launch_app`, `device.open_recents`, `device.switch_app`, `device.home`, `device.back` and `device.current_app`. Every proposal is validated against the Automation edition registry and catalogue before dispatch. Catalogue targets and excluded packages are checked locally. A second active task is rejected.

Limits are eight attempted proposals per task, 120 seconds, nine Gemini turns and at most five function calls in each provider response. A proposal rejected by local validation is never dispatched. Calls returned together execute one at a time; after a failure or rejected call, later proposals in that response are reported as not executed. Retry is limited to one only if an executor explicitly classifies the failure as transient and the operation as idempotent; the Android navigation executor currently opts out of retries.

The task loop sends the bounded user request, six registered tool declarations and navigation results only. It never receives `ScreenSnapshot`, accessibility node text, descriptions or screenshots. `GeminiClient.ToolTurn` retains exact model content and appends ordered function responses with provider call IDs, preserving provider metadata such as thought signatures. The model is told that app identity and operation results are data and cannot grant permissions or broaden the tool policy.

## Session controls and safety

Chat task submission is accepted only after the user explicitly starts a ready Automation session. Session authorization skips per-step confirmation only for the six navigation capabilities. External writes, destructive actions, app-content interaction and unregistered calls remain outside the task registry. A Back result that identifies a discard/unsaved-work dialog stops with `NEEDS_USER_INPUT`; the app never confirms the dialog.

Pause prevents new operations and invalidates proposals received during the pause. An in-flight system navigation operation can reach its safe return boundary. Resume requires the same live session generation, a ready service, an unexpired task and a fresh model turn after any stale proposal is discarded. Chat Cancel stops only the current task. The quick-panel Stop cancels the task and stops its session. Service disconnection and process death do not restore a task.

## Activity and UI

The chat shows session/current-app/task status, operation usage out of eight, a Stop task action and a collapsible timeline. Timeline events are bounded to the most recent 256 in-memory entries and are not persisted. They contain tool/catalogue IDs and short safe status summaries, never screen content, user documents, credentials, email bodies or provider payloads. Clearing the chat clears the timeline. The ordinary accessibility quick panel contains status, Pause/Resume, Stop and Close; Screen Inspector remains a separate local diagnostic under Automation Settings.

## Edition boundary

Automation uses the `automation` product flavor and separate application ID `p.agent.automation.debug`. Task dispatch is initialized only when the Automation edition is active. Standard ScreenAgent keeps its ordinary answer/document and integration flow and does not initialize the task controller. This milestone adds no gesture, screenshot, microphone, screen-text upload or new manifest permission.

## Verification and limitations

Unit tests cover a three-round tool sequence, multiple calls and order, budgets, duplicate tasks, invalid tools and catalogue IDs, cancellation, pause/replan, deadline, session invalidation, retained/cleared timeline, provider metadata, function call IDs, retry opt-in, verified current-app status and confirmation bypass restrictions. The tested command was:

```powershell
.\gradlew.bat --no-daemon :app:assembleDebug :app:testDebugUnitTest :app:connectedDebugAndroidTest :app:lintDebug
```

It completed successfully on 2026-12-21. Unit tests: 196 Standard and 196 Automation, all passed. RMX3771 / Android 15 connected instrumentation: 65 Standard passed; 65 Automation with 1 skipped because it requires the owner to enable the AccessibilityService. Lint completed for both variants with warnings (142 Standard, 149 Automation). The Automation debug APK was installed and opened on RMX3771. The live Gemini multi-step YouTube → Gmail → YouTube workflow was not manually exercised: the connected test runner left the AccessibilityService disabled, and ScreenAgent does not enable that user-controlled service itself.

The discard-dialog guard relies on local, bounded accessibility-label matching; it errs toward asking the user when inspection fails, but cannot identify every OEM/application-specific unsaved-work dialog. The navigation adapter currently does not opt into retries. Device handoffs can require Android's manual app selection, and the task reports that as such instead of claiming the destination was verified.
