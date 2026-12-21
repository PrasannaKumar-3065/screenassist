# ScreenAgent Automation Engine AE-3.1 — UX and Orchestration Audit

**Scope:** audit and architecture proposal only. No source, manifest, Gradle, dependency, or test files were changed for this audit. The working tree already contained extensive uncommitted work before this task; it was preserved.

## Executive finding

The Automation Edition does not currently provide the requested natural-language automation loop. It can route a chat request to Gemini and receive registered function proposals. However, `MainActivity` then presents a separate confirmation dialog for each proposal. It executes the reviewed proposal, sends the result to Gemini once through `RagService.resumeAction`, and renders the continuation. It does not automatically inspect the target app or run another tool cycle from that continuation. Screen inspection is a separate manual UI action and its snapshot is not sent to Gemini. The current implementation is therefore a collection of explicit handoffs and local inspection/navigation operations, not an AI-driven multi-step workflow.

## 1. Frontend inventory

There is no navigation drawer or overflow menu in `MainActivity`; the interface is built programmatically in one activity. The common header/navigation remains visible across destinations.

| Screen/region | Visible controls and purpose | UX classification |
|---|---|---|
| Common header | **Start session** calls `startAutomationSession`; **Stop session** invalidates the process session and clears the current snapshot. Status text reports service/session state. | Keep. Explicit start and always-reachable stop are user controls. Make status compact in the proposed chat layout. |
| Common navigation | **Chat, Documents, Memory, Shared, Integrations, Settings** switch destinations. | Keep, but reduce visual weight in Automation Edition so chat is primary. Shared is conditional on pending shared input. |
| Automation Edition shortcuts | **Automation Settings**, **Screen Inspector**. | Settings remains a diagnostic/configuration route. Inspector should be labelled and housed as a diagnostics route, not promoted alongside normal chat workflow. |
| Chat conversation | Conversation text and answer/citation/memory source controls. | Keep. Add a bounded activity timeline/status to the conversation instead of separate operation dashboards. |
| Chat workflow/input | Output-type spinner (**Answer, Summarize documents, Compare documents, Draft email or reply, Draft form response, Create checklist, Step-by-step guide**); **Choose comparison documents** and visible selection summary; message text input; **Use relevant saved memories** checkbox; **Ask Gemini**; **Remember this**; **Cancel request**; **Clear conversation**. | Keep output workflow selection and input. Route automation requests through the same chat. Keep memory opt-in and explicit memory save. Cancel remains user control. Comparison selector is relevant only to document work. |
| Chat handoff shortcuts | **Open web address**, **Open directions**, **Search places in Maps**, **Open phone dialer**, each followed by input/review dialogs. | These are redundant when the user can ask in chat; retain as optional explicit shortcuts only if they continue to help. They are not the automation engine’s normal operation buttons. |
| Automation Settings | Package identity/status; service disclosure; excluded-package multiline input; **Open Accessibility Settings**, **Open ScreenAgent app settings**, **Open Screen Inspector**; explanatory text. | Keep service permission and exclusion controls in settings. Exclusion text is a configuration input, not a recurring task control. Remove or update stale wording that says the service does not control apps if future approved implementation adds bounded interaction. |
| Screen Inspector | Local-only disclosure; **Inspect current screen**, **Clear Snapshot**; app/window/node summary and node hierarchy. | Diagnostic/developer feature. Keep out of the main workflow; inspection is currently manual-only. Do not show the entire tree by default to ordinary users. |
| Accessibility quick-action panel | Current app and session/inspection state; **Inspect current app**; **Back**, **Home**, **Recent apps**, **Current app**; pinned **Pause/Resume**, **Stop**, **Close**; after inspection, **Show/Hide hierarchy**, **Inspect again**. | Keep Pause/Resume, Stop, Close, and perhaps compact current-app status. Move normal navigation and inspect buttons to AI tools after the orchestration/policy phase is implemented. Keep detailed hierarchy behind diagnostics. |
| Per-action confirmation dialog | Action title/preview, **Cancel**, and **Open/Continue**. A progress dialog follows confirmation. | Current confirmation is required for every action, including low-risk navigation. Keep for consequential actions and first/exceptional permissions. Replace repeated low-risk prompts with session-scoped policy after explicit task start. |
| Email proposal review | Recipient/CC/BCC, subject, editable body, selected attachment names/sizes and remove controls; **Cancel**, **Select Attachments**, **Open Email App**; optional continue without attachment confirmation. | Keep as a user-confirmed consequential handoff. It must stay separate from automatic low-risk navigation. Opening an email app does not mean the email was sent. |
| Documents | **Import document**, **Share selected documents**, **Delete all documents**; per-document detail, **Re-index**, **Delete**, and detail-dialog **Open document/Share document/Close**. | Keep as document-management controls. Not automation controls. |
| Memory | **Clear all memory**; each memory’s content/metadata and **Edit/Delete**; explicit save/review dialogs. | Keep. Memory remains explicitly user-controlled and separate from workflow state. |
| Shared content review | Question input; **Analyze with Gemini** then explicit confirmation; **Cancel and delete shared content**. | Keep review-before-cloud-transfer boundary. Not an automation tool. |
| Integrations | **Refresh availability** plus read-only application/capability cards and status. | Diagnostic/reference page; merge capability status into chat help or keep under a secondary tools/settings area. |
| Settings | Masked API-key input, model input, **Save settings**, **Clear API key**, **About, privacy and data processing**, **Clear all ScreenAgent data** with confirmation. | Keep security/privacy controls. Key input is not part of normal automation. |

There are also dialog-only controls for comparison selection, document deletion/import duplicate handling, memory editing/consent, URL/phone/directions/places input, email recipient and attachments. They support user-owned data or consequential handoffs, not routine AI operation.

## 2. Current chat-to-tool trace

Observed implementation path:

1. Chat `sendMessage()` reads text and workflow settings, requires the saved API key and first-request cloud disclosure, creates a `CancellationToken`, and runs work on the activity executor.
2. It builds a request-specific `ActionRegistry` from discovered available actions and calls `RagService.ask(...)` (or the document-comparison/email variant).
3. `RagService` indexes READY documents locally, selects relevant memories/passages, calls `GeminiClient.generateWithFunctions`, validates function names/arguments through `GeminiClient.validateFunctionCall` and `ActionRegistry`, then stores validated proposals in `PendingAction`.
4. The Automation Edition adds navigation actions to the available catalogue only in the automation flavor/session path. The six device actions are launch app, open Recents, switch app, Home, Back, and current app.
5. `MainActivity.showGeminiProposals()` displays a dialog for each proposal. The positive-button path creates a confirmation token and invokes `IntegrationCoordinator`; the negative/cancel path returns a cancelled result.
6. `AutomationNavigationAdapter` maps the validated action to a typed `NavigationRequest`; the service-side `NavigationController` requires an active session, serializes requests, validates catalogue IDs, checks service/session generation and verifies foreground transition for navigation.
7. `MainActivity` recursively advances through proposals already returned in one Gemini turn, then `RagService.resumeAction()` sends those function results with the preserved model turn back to Gemini **once**. The result is parsed/rendered as a final answer.

### Direct answers

| Question | Finding |
|---|---|
| Can Gemini invoke navigation tools from chat? | **Yes, conditionally.** Registered device navigation tools are available in the Automation Edition request registry; validated proposals reach the coordinator. Each one currently requires a separate user confirmation dialog. A user-started session is also required at execution time. |
| Can Gemini invoke screen inspection automatically? | **No.** There is no inspection tool in `ActionRegistry`, no `ScreenInspector` adapter in the integration list, and no snapshot is passed into `RagService`. Inspector and quick-panel inspection are manual. |
| Can it perform multiple sequential operations? | **Only partially.** It can execute multiple proposals returned together, sequentially, but asks separately for each. After results, it makes one Gemini continuation call. A tool call returned by that continuation is not routed back through another execution/continuation cycle. There is no general loop. |
| Does each low-risk operation require separate confirmation? | **Yes.** `MainActivity.requestIntegration()` displays a confirmation dialog for all Gemini proposals, including navigation. Registry capability metadata also marks the current device actions confirmation-required. |
| Can the controller continue after a tool result? | **It can resume the Gemini conversation once.** The `PendingAction` and function results are supplied to `continueAfterFunction`; arbitrary repeated tool-result rounds are not implemented. |
| Can a workflow survive activity changes? | **Not reliably.** Ordinary destination changes do not themselves cancel the executor, but the UI transcript is in-memory and rebuilt on navigation. `onDestroy()` cancels the active request and shuts down the activity executor. There is no retained workflow controller/state model. |
| How are cancellation and Stop propagated? | Chat **Cancel request** cancels the token; it is connected to the navigation cancellation callback while a device navigation confirmation/execution is pending. Session Stop invalidates the session generation; navigation then fails validation. Stop does not currently provide a unified cancellation/result event for a complete Gemini multi-step task because no such task loop exists. Activity destruction cancels the token. |
| Is there a meaningful execution log? | **No.** The user sees the initial prompt, a “Searching local documents…” status, final answer, action dialogs, progress dialog and result Toast. There is no persistent or structured timeline distinguishing proposal, started operation, verified outcome, failure, cancellation and handoff. |

## 3. Capability classification

Classification reflects actual current registration and behavior, not the presence of a possible Android API.

| Operation | Class | Current status / authorization boundary |
|---|---|---|
| Launch application | A — AI-executable tool | Catalog ID only, active user-started Automation session, current explicit per-action dialog. App launch is verified by foreground package transition. |
| Open Recents | A — AI-executable tool | Active session plus dialog. Opens system Recents; no task selection is assumed. |
| Switch application | A — AI-executable tool | Active session plus dialog; uses exact Recent Apps task card when uniquely identifiable, otherwise leaves task selection to user. |
| Back | A — AI-executable tool | Active session plus dialog; global Back and transition verification. Could discard user state in an app, so future policy should classify by context and require confirmation when consequences are unclear. |
| Home | A — AI-executable tool | Active session plus dialog; system Home action with transition verification. |
| Current app | A — AI-executable tool | Active session plus dialog; returns fresh foreground package/catalog identity only. Does not inspect app content. |
| Inspect current screen | D — Diagnostic/developer-only feature | Available through manual Screen Inspector/quick panel only; local bounded inspection, redaction, no network path. Not a Gemini tool. |
| Find element | E — Unsupported operation | No selector/action tool. Tree inspection exists but is diagnostic output only. |
| Tap element | E — Unsupported operation | No node `ACTION_CLICK` execution; service config disables gesture capability. Recent Apps exact-card selection is a narrowly scoped exception in the navigation adapter, not a general tap tool. |
| Set text | E — Unsupported operation | No `ACTION_SET_TEXT`, typing or clipboard injection implementation. Editable field values are omitted from observation. |
| Scroll | E — Unsupported operation | Node action names may be reported as metadata, but no scroll executor exists; gestures disabled. |
| Swipe | E — Unsupported operation | No gesture executor; service says `canPerformGestures=false`. |
| Screenshot | E — Unsupported operation | No MediaProjection or screenshot API/permission; service says `canTakeScreenshot=false`. |
| Pause/Resume | B — User-controlled session control | Quick-panel control currently pauses/resumes screen inspection state. It does not suspend navigation actions or a whole workflow; clarify that boundary in future design. |
| Stop | B — User-controlled session control | Persistent app bar and panel stop the session and invalidate navigation generation. Must stay readily available. |
| Send message | C — User-confirmed consequential action | No `send_message` implementation. WhatsApp prepare-message creates an explicit draft handoff; user must review/send in WhatsApp. `gmail.send_message` is only a planned registry definition, not an executable adapter. |
| Submit form | C — User-confirmed consequential action | No general form tool. Future implementation should stop at prepared values and require user review/submit in target app. |
| Delete content | E — Unsupported operation | No external deletion tool; destructive policy rejects it. ScreenAgent’s own document/memory deletion is separately user-confirmed in their management screens. |
| Purchase/payment | E — Unsupported operation | No registered executable action. Must remain out of autonomous scope. |
| Answer phone call | C — User-confirmed consequential action | No call detection or answer tool. Do not infer permission from the existing `phone.dial` handoff (which opens the dialer only). |
| Change audio output | C — User-confirmed consequential action | No call/audio-route tool. A route selection changes device call behavior and should be an explicit user action even if later supported. |

For C operations, natural-language instructions alone are not authorization. A future proposal should show target, recipient/content/amount or other consequential parameters and require explicit confirmation immediately before the external action. Credentials and OTPs should never be extracted or entered by a general automation tool.

## 4. Missing orchestration connections

1. `ScreenInspector` is not exposed as a capability and snapshots do not enter the Gemini request/continuation.
2. Gemini receives no structured observation after navigation except a status string from the navigation adapter. The service verifies package/window transitions, not the target app’s semantic screen state.
3. There is no repeated Gemini → tools → observation → Gemini loop; there is one tool turn and at most one continuation.
4. Every proposal triggers a separate confirmation dialog, including low-risk navigation in a session explicitly started by the user.
5. The current `PendingAction` is only an in-memory provider-turn container; there is no durable task/workflow controller, operation budget, deadline, event log or process restoration.
6. Cancellation is split between request token, navigation manager and session generation. There is no single task cancellation state covering provider I/O, pending confirmation, operation queue and tool result delivery.
7. Chat has no current-app state, compact execution timeline, or active-task control distinct from the global session Stop button.
8. There is no distinction in the UI between “requested”, “tool invoked”, “Android accepted”, “target app verified”, and “external action completed”. Current navigation does verify foreground transitions; generic handoffs report `HANDED_OFF`, but no unified log makes that distinction visible over the task lifecycle.
9. Screen snapshots are local-only today. Sending any future observation to Gemini would be a new sensitive-data flow and needs explicit disclosure, per-session opt-in, bounded/redacted content and destination clarity before implementation.

## 5. Proposed bounded execution model

```text
Chat task + explicit active session
          |
Gemini proposes one next tool call
          |
Validate schema, capability, app allowlist, session and policy
          |
Classify: low-risk navigation/observation OR consequential action
          |
Execute one permitted operation (no per-step prompt for approved low-risk scope)
          |
Verify result and create bounded/redacted observation if enabled
          |
Append an execution event; return result/observation to Gemini
          |
Repeat until final answer, clarification, failure, budget/deadline, or Stop
```

Suggested conservative initial limits for a future implementation (to be reviewed before coding):

| Control | Proposed initial bound |
|---|---|
| Tool operations | 8 total per user task, including failed calls. No nested/background task. |
| Wall-clock duration | 120 seconds from first tool execution; expire pending proposals when exceeded. |
| Observation | At most one fresh observation per completed operation; cap serialized observation to 12,000 characters / 4,000 nodes. Redact password/editable values and sensitive patterns; never include own app or excluded packages. |
| Retry | One retry for a transient tool/provider failure, only if the tool is idempotent and the screen generation is still current. No retry for cancellation or consequential actions. |
| Stale snapshot | Invalidate on relevant window/content event; never execute an element operation against a stale generation. Ask Gemini to inspect again or ask the user when ambiguity remains. |
| App allowlist | ApplicationCatalog IDs and explicitly supported packages only; exclude list from session start is enforced before observation and action. No package/class string supplied by Gemini is trusted. |
| Ambiguous targets | Do not act. Explain the ambiguity and ask the user to select or clarify. |
| Cancellation | One task token cancels Gemini HTTP, pending calls and service operations; clear task state and emit a cancelled event. |
| Process death | Cancel task and discard uncommitted proposals; do not resume external actions after restart. Retain only user-visible, non-sensitive task status if product approves persistence. |
| Stop | Persistent Stop invalidates the session and task generation, cancels in-flight request/operation, clears volatile observation, and visibly records stopped. |
| Consequential actions | Keep outside autonomous loop or require a fresh, explicit per-action user confirmation after showing exact details. Never let model or screen text satisfy confirmation. |

The first implementation should keep screen observations opt-in and separate from navigation. Before any observation is sent to Gemini, show which app and categories of content may be sent, and provide session-scoped opt-out. Untrusted screen text must be delimited as data and cannot change the tool policy.

## 6. Frontend redesign proposal

### Main chat

- Keep the conversation and natural-language input as the primary view.
- Put a compact status row above the transcript: session state, service state, current app identity, and **Stop task** while a task is active.
- Render a collapsible activity timeline in the transcript: “Proposed”, “Validated”, “Opened YouTube”, “Verified foreground: YouTube”, “Observed screen (not sent)” or “Failed: …”. Each row must reflect actual evidence, not model claims.
- Keep output workflow and explicit document/memory controls available but visually secondary to the input.
- Show only a user confirmation card when policy classifies a proposal as consequential or when ambiguity/data sharing requires user input. Low-risk operations within the started session should not create one prompt per step.
- Keep the session start/stop control easy to find. Starting the session should not silently start a task or screen reading.

### Minimal accessibility quick-action panel

- Current session/service state.
- Pause/Resume task or observation (semantics to be defined separately from session Stop).
- Stop.
- Close.
- Remove Back/Home/Recent Apps/Current app/Inspect from the ordinary panel. They are AI capabilities or diagnostic controls, not the regular task UI.

### Diagnostic screen

- Keep `Screen Inspector` reachable from Automation Settings or a diagnostic entry.
- Preserve explicit Inspect and Clear Snapshot controls, disclosure, limits and redaction.
- Collapse the full hierarchy by default; indicate partial/incomplete results. Do not stream or persist it.

### Reuse

- Reuse `MainActivity` chat, `AutomationSessionController`, `ActionRegistry`/validator/coordinator, `NavigationController`, `ForegroundAppTracker`, `ScreenInspector`, redactor, snapshot-generation checks and the existing confirmation UI.
- Add a separate workflow controller/view-model and event model rather than turning the Activity into an automation loop. Route service operations through typed adapters. Keep diagnostics independent from model context.

## 7. Session lifecycle proposal

1. User explicitly starts a session after Android Accessibility is enabled and connected; show scoped purpose, app allowlist and whether observations may leave device.
2. Session creates a generation-bound task controller. No action begins until user submits a chat task.
3. Each task has a unique ID, cancellation token, deadline and operation budget. Each event gets a monotonically increasing sequence number.
4. Pause stops new tools and observation; in-flight operation is either cancelled safely or allowed to finish with a visible state. Resume requires the same active session and fresh observation.
5. Stop cancels provider request, pending proposal, queued/current action and observation, invalidates generation, and is available from chat and panel.
6. Service disconnect, Accessibility disabled, excluded-app transition, timeout or process death terminates the task and clears volatile observation. Never auto-resume after restart.
7. Final response records whether the task completed, stopped, needs input or only handed off. External actions remain uncompleted until the external app/user confirms them.

## 8. Phone calls and audio routing feasibility

No call/audio code or permissions were found in the repository. The app currently has only a dialer-opening handoff; it does not answer/reject calls, monitor call state, control call UI, or choose audio routes.

- **Detecting incoming calls:** a normal app should not rely on AccessibilityService scraping of the dialer. Telecom exposes `CallScreeningService` to the user-selected `ROLE_CALL_SCREENING` app for qualifying incoming calls before they are shown/ring, with a required response within five seconds. This is a call-screening/caller-ID role, not a generic “observe any call” permission and not a path to answering a call. A full in-call path is based on Telecom integration, not a generic screen observer. [Android `CallScreeningService`](https://developer.android.com/reference/android/telecom/CallScreeningService).
- **Accept/reject calls:** `InCallService` is the Android mechanism for an app acting as the in-call UI; the documented default phone app uses `RoleManager.ROLE_DIALER` and must implement both dial and in-call UI. `TelecomManager.acceptRingingCall()` is deprecated since API 29 and requires `ANSWER_PHONE_CALLS` or privileged permission. It is not a suitable general-purpose ScreenAgent tool. [Android `InCallService`](https://developer.android.com/reference/android/telecom/InCallService), [Android `TelecomManager`](https://developer.android.com/reference/android/telecom/TelecomManager).
- **Speaker/audio routing:** the default dialer can request a call endpoint change via the Telecom `InCallService` APIs. `AudioManager.setCommunicationDevice()` (API 31+) is for communication use cases and app-managed audio routing; it is not a blanket privilege to reroute the system cellular call. Endpoint availability and OEM routing behavior vary. [Android `AudioManager`](https://developer.android.com/reference/android/media/AudioManager), [Android `InCallService`](https://developer.android.com/reference/android/telecom/InCallService).
- **Return to another app / maintain task:** a phone call can interrupt or cover the task, and Android/OEM lifecycle scheduling can pause or kill app processes. Current session state is process-memory only. No telephony callback or durable task lifecycle exists. A future design should pause and require explicit resume after interruption, rather than answer calls or change routing autonomously.
- **Product decision:** calls are out of scope for the next implementation phase. Any call workflow would require a dedicated product decision, role/permission/privacy review, call UI and qualified platform/policy review. OEM behavior needs device testing.

## 9. Safety and privacy policy proposal

| Activity | Proposed rule |
|---|---|
| Normal navigation | Allowed only after session start, for allowlisted app IDs, within task budget. Record and verify foreground transition. |
| Search and reading | Open/search is a handoff; do not claim result retrieval unless content is actually observed. Reading screen text requires separate session opt-in and disclosure before sending to Google Gemini. |
| Text entry | Keep unsupported in next phase. If later approved, constrain to user-provided draft text and a specific editable field; never infer credentials/OTP. |
| Sending messages, publishing, form submission | No automatic execution. Show exact destination and content, allow user edit/review, then require explicit user confirmation in ScreenAgent or leave final send/submit to the target app user. |
| Calls | No automatic answer/reject/place, audio route or call UI operations. Manual user controls only unless a separate default-dialer product is approved. |
| Deletion | No external deletion. User must operate target app. ScreenAgent document/memory deletion remains separate and explicit. |
| Purchases/payments | Permanently out of autonomous scope. Never collect/use payment credentials. |
| Credentials/OTP | Do not read, infer, store, enter or transmit. Stop and ask the user to handle authentication directly. |
| Screen content to Gemini | Off until a separately disclosed opt-in is active. Send only bounded relevant observations; redact; identify Google as destination; no background capture or continuous logging. Treat observed content as untrusted data. |

Policy is app-authored and evaluated after model output. Prompts, retrieved documents, screen text and Gemini output cannot override allowlists, operation budgets, confirmation requirements or Stop.

## 10. Updated roadmap after AE-3.1

1. **AE-3.1 approval:** agree on capability boundaries, whether screen text may be sent to Gemini, session confirmation semantics, limits and task log retention.
2. **AE-4 — Bounded task controller:** state machine, sequential function-call loop, single task cancellation/deadline/operation budgets, structured event timeline, process-death cancellation. Keep only navigation/current-app actions; still no general node interaction.
3. **AE-5 — Opt-in observation loop:** make local ScreenInspector output available to the controller; explicit cloud disclosure/opt-in; bounded/redacted snapshot; generation/allowlist checks; user-visible observation events. No continuous capture.
4. **AE-6 — Minimal Automation UX:** chat status/timeline/Stop and simplified quick panel; make diagnostics secondary; remove repeated low-risk per-action prompts only once session/task authorization policy and tests are sound.
5. **AE-7 — Safety and device validation:** adversarial screen/document prompt-injection tests, stale/ambiguous UI tests, cancellation/process death/disconnect tests, and manual RMX/OEM validation. Revisit any element-level action separately; do not bundle tap/type/scroll into this loop.
6. **Calls/audio:** separate product/platform design only; not on this roadmap until specifically approved.

## 11. Concrete acceptance criteria for AE-4 (next implementation phase)

1. Chat is the only ordinary task-start surface: a user starts a session, types one task, and sees one task ID/status; no navigation button is required for the standard path.
2. Gemini function declarations contain only approved navigation/current-app actions in this phase. Screen observation, node selection, tap, typing, swipe and scroll are not declared yet.
3. The controller validates every proposal against the application-owned registry/catalogue, active session generation, exclusions, operation cap and deadline before execution.
4. Low-risk navigation does not show a separate confirmation for every operation after explicit session/task start; stop/session controls remain user controlled. Consequential action IDs cannot use this authorization path.
5. Gemini can receive a tool result and request another permitted navigation operation for a bounded sequence (including at least three tool rounds in a deterministic mock test). Tool-call count and duration limits terminate the loop with a readable reason.
6. Tool results distinguish app launched/opened, destination verified, manual selection required, failed, cancelled and no claim of external content action completion.
7. Stop/cancel interrupts pending Gemini I/O, queued calls and current navigation, invalidates the task generation, and produces one terminal cancelled/stopped log event. No subsequent operation starts.
8. Service disconnect, accessibility disablement, excluded-app entry, stale session and activity recreation cannot resume an old proposal. Process death results in a cancelled/expired task after relaunch.
9. A readable bounded timeline shows each actual proposal, operation, target, result and verification evidence; it does not include screen/document content, secrets or invented success.
10. Normal panel contains session status, Pause/Resume, Stop and Close; diagnostics remain available separately. Stop remains accessible while the task is running.
11. No screen text is sent to Gemini in AE-4. Any observation loop is deferred to AE-5 and requires explicit disclosure/opt-in tests.
12. Unit/integration tests cover repeated tool rounds, limits, cancellation at each boundary, duplicate calls, unknown action/arguments, excluded app, stale generation, service disconnect, handoff semantics and lifecycle recreation. Connected device validation verifies the same with the automation flavor.

## Evidence locations

- `app/src/main/java/p/MainActivity.java` — screens, session bar, inspector, chat dispatch, confirmation dialogs and one-turn proposal continuation.
- `app/src/main/java/p/ai/RagService.java` — local retrieval, first tool turn and one continuation through `resumeAction`.
- `app/src/main/java/p/ai/GeminiClient.java` — Gemini function declarations, call parsing and continuation request construction.
- `app/src/main/java/p/ai/PendingAction.java` — in-memory proposal/provider-turn state.
- `app/src/main/java/p/integrations/registry/ActionRegistry.java` — available/planned tool definitions and confirmation flags.
- `app/src/main/java/p/integrations/execution/IntegrationCoordinator.java` — validation, policy and adapter dispatch.
- `app/src/main/java/p/integrations/adapters/android/AutomationNavigationAdapter.java` — device action to typed request mapping.
- `app/src/main/java/p/automation/controller/AutomationSessionController.java` — process-local session state/generation.
- `app/src/main/java/p/automation/navigation/NavigationController.java` — session checks, serialization, cancellation and foreground verification.
- `app/src/automation/java/p/automation/service/ScreenAgentAccessibilityService.java` — lifecycle, foreground tracking, local inspection, navigation and quick-panel callbacks.
- `app/src/automation/java/p/automation/service/AccessibilityQuickActionPanel.java` — current panel controls and diagnostic hierarchy.
- `app/src/main/AndroidManifest.xml`, `app/src/automation/AndroidManifest.xml`, `app/src/automation/res/xml/screen_agent_accessibility_service.xml` — permissions/components/service capability configuration.

## Remaining risks / owner decisions

- Decide whether ScreenAgent is allowed to send any screen-derived text to Gemini, and if so what exact opt-in, redaction and retention experience is acceptable.
- Decide whether normal session-start authorization is sufficient for automatic low-risk navigation, or whether each task needs a second “Start task” confirmation.
- Confirm an operation/time budget and whether user-visible task event history persists beyond the activity/session.
- Define whether a model-initiated Back operation is acceptable without a per-action prompt in every app; Back can abandon unsaved work despite being a navigation action.
- Provide product/legal review for AccessibilityService disclosure, Google Play/platform policy, privacy policy, and any future call/telephony functionality. This audit does not claim compliance or approval.

No code was changed, no build or tests were run, and no device workflow was performed for this audit-only phase.
