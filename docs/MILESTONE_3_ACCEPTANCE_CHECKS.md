# Milestone 3 acceptance checks — 2026-12-17

This report records the verification performed after the incremental index cleanup and citation-row layout correction.

## Build and automated tests

Command (PowerShell, Android Studio JBR and installed Android SDK):

```powershell
.\gradlew.bat --no-daemon --rerun-tasks :app:assembleDebug :app:testDebugUnitTest :app:connectedDebugAndroidTest
```

Final fresh run: `BUILD SUCCESSFUL in 38s`, 67 actionable tasks (67 executed). Unit tests: 19 passed, 0 failed, 0 errors. Connected instrumentation: 14 passed on `RMX3771 - 15`, 0 skipped, 0 failed. The command included `--rerun-tasks` because an initial final-check invocation reported unit tests `UP-TO-DATE`; this run executed both suites. Gradle result files:

- `app/build/test-results/testDebugUnitTest/TEST-p.ai.GeminiHttpFixtureTest.xml` — three HTTP fixture tests passed.
- `app/build/outputs/androidTest-results/connected/debug/TEST-RMX3771 - 15-_app-.xml` — 14 connected tests passed, including `deterministicTwentyQuestionRetrievalEvaluation` and `mockGroundedWorkflowIncludesCitationRejectsMissingAndDeletedEvidence`.

The evaluation test asserts Recall@5 = 1.00 and MRR = 1.00 across 20 CSV cases after importing and indexing a clean corpus. See [RAG_EVALUATION_RESULTS.md](RAG_EVALUATION_RESULTS.md) for the scope and synthetic-corpus limitation.

## Gemini HTTP behavior

- **Read timeout — passed:** `actualHttpReadTimeoutIsEnforced` used a local loopback HTTP `ServerSocket` fixture which accepted the real `GeminiClient` request but withheld the response. The client raised `SocketTimeoutException`; final-run test duration was 0.269 seconds with a 250 ms configured read timeout, bounded by a 2 second assertion.
- **In-flight cancellation — passed:** `cancellationAbortsAnInFlightLoopbackRequest` waited until the loopback fixture received the request, cancelled its token, and required the client future to finish within 2 seconds. Observed test duration was 0.004 seconds.
- **Connect timeout — unverified at the TCP layer:** `GeminiClient` calls `setConnectTimeout(connectTimeoutMs)` on the real `HttpURLConnection` before `getOutputStream()` causes connection establishment. The existing deterministic fixture verifies the client passes the 150 ms setting and that a blocked connect boundary ends with `SocketTimeoutException` (0.152 seconds), but its `HttpURLConnection` is a fixture, not the platform socket implementation. A local `ServerSocket` that is merely slow to `accept()` does not stall the TCP handshake: the OS completes loopback connect and queues it. Inducing a TCP connect timeout would require a dropped SYN/firewall rule or a deliberately saturated connection backlog, which is platform-specific and likely flaky. No test was added that misrepresents those fixtures as an actual TCP timeout. The OS-level timeout remains unverified; Java's `URLConnection` contract says an established-connection timeout should raise `SocketTimeoutException`, while noting that implementations may ignore it ([Java SE `URLConnection` documentation](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/net/URLConnection.html)).

## RMX3771 manual workflow

Device `Q8BQCEOZGIIJ85XK` reported online as RMX3771 / Android 15 and unlocked (`mScreenOn=true`, `mDreamingLockscreen=false`). The installed debug build had application ID `p.agent.debug`, version `0.1.0`, target SDK 36. The user confirmed a test Gemini key was already saved through the app's secure-key flow. The key was not read, copied, printed, or logged. The live UI workflow ran against that installed build.

- **Import and index — passed:** Imported `screenagent-m3-live.txt` through Android's Storage Access Framework. The Documents screen showed `screenagent-m3-live.txt · READY`. An app-private SQLite snapshot contained 1 document, 1 chunk, and 17 postings.
- **Supported question and answer — passed:** Asked “What is the project archive access code”. The UI displayed “The project archive access code is ORBIT-7319.”
- **Citation detail and document navigation — passed:** The chat displayed `SOURCE: SCREENAGENT-M3-LIVE.TXT`. Opening it showed the source name and the excerpt containing the answer. Opening **Document details** showed the locally stored name, MIME type, size, READY status, page count, import time, and content hash. The text fixture had no page provenance, so its citation showed “Section unavailable”.
- **Unsupported question — passed:** Asked “What is the users favorite comet”. The UI displayed “I couldn't find enough information in your documents.”
- **Delete and stale-index cleanup — passed:** Deleted the supporting document from the Documents row and confirmed deletion. The app-private database then contained 0 `documents`, 0 `document_text`, 0 `chunks`, 0 `postings`, 0 `index_state`, and 0 orphan postings. The original and extracted-text directories were empty.
- **Repeat original question after deletion — passed:** Asked the exact supported question again. The UI showed `Searched: 0 indexed document(s).` and “I couldn't find enough information in your documents.”

## Short repeatable device procedure

1. Connect and unlock RMX3771; check it with `adb devices -l`.
2. In ScreenAgent **Settings**, save a test Gemini key through the existing secure-key input. Never place the key in command arguments, logs, screenshots, or test fixtures.
3. Create a small TXT file with one unique fact and import it from **Documents → Import document**. Confirm READY.
4. Ask a question whose answer is in the fixture. Confirm the answer, open its source button, and check the displayed document name and excerpt; open **Document details**.
5. Ask a question with no matching content and confirm the insufficient-evidence message.
6. Delete the test document. Verify no document remains, then repeat the original question and confirm it returns insufficient evidence.

The synthetic device fixture, app record, and index were deleted after the workflow. The API key was not inspected or logged. After the final connected test run, package `p.agent.debug` was no longer installed and its app-private encrypted settings and backup were absent. I reinstalled the tested APK successfully; the key must be entered again through Settings before another live Gemini request. The database had no user documents at that point. No application source code was changed for this final test run.
