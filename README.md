# ScreenAgent B

Direction B is a personal-context assistant. The current Java-only Android Gradle app provides a basic Gemini chat/settings flow and a private local document library for TXT, Markdown and text-based PDF. It does not contain the legacy AccessibilityService or phone-control loop.

## Toolchain

- JDK 25 to run Gradle. Android Studio's bundled JBR 25 is used by default; Java 27 is installed but is not selected for this pinned Gradle version.
- Gradle wrapper 9.3.1.
- Android Gradle Plugin 9.1.1.
- Android SDK Platform 36 and Build Tools 36.0.0.
- Java source/target compatibility 17; no Kotlin plugin or Kotlin app source.

AGP 9.1.1 requires Gradle 9.3.1, supports API 37 and below, and uses Build Tools 36.0.0 by default. Gradle 9.3.1 supports running on JDK 25. The project compiles against API 36 as requested. The Java 27 installation is not used by the wrapper.

## Build and test (PowerShell)

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:connectedDebugAndroidTest
```

Install the debug build on a connected device:

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

The debug application ID is `p.agent.debug`, allowing it to coexist with the legacy `p.agent` app. The release application ID remains `p.agent` provisionally; it is not a finalized public identity. No release signing configuration or production key is included. The local legacy APK has a `CN=dev` certificate, but the matching private signing key was not found in the checked locations. Do not uninstall the legacy app: the debug application has a separate private data directory and does not automatically migrate its data.

## Current Direction B behavior and limitations

- The manifest retains only `INTERNET`, needed for the explicit Gemini chat request.
- API keys entered in Settings are encrypted with an Android Keystore AES/GCM key. This protects the stored value at rest, not against a compromised device or determined client inspection.
- Gemini is the only implemented `LlmClient`; the abstraction is ready for later providers.
- The chat retrieves relevant passages from the local SQLite BM25 index and sends only selected excerpts to Gemini. It validates returned chunk citations and resolves displayed source metadata locally; it does not upload the whole library. Conversation history is not persisted.
- Personal memory is stored separately in SQLite and is saved only through the explicit **Remember this** review/confirmation action. Users can inspect, edit, delete one item, or clear all. A conservative sensitive-content warning requires a separate confirmation; detection is heuristic and cannot identify every sensitive fact.
- The chat can include at most 3 relevant approved memories within a 1,800-character memory budget. The per-conversation **Use relevant saved memories** checkbox is enforced by the request builder. Only selected memories may be sent with a request; the memory database is never appended wholesale.
- IE-1 adds explicit, reviewed Android handoffs for email composition, Maps directions, HTTPS browser opening, the dialer, reviewed text sharing, selected document sharing, and opening a document in another app. ScreenAgent does not send emails or place calls. Selected document attachments are staged under a FileProvider cache-only path and expire after 24 hours; see [`docs/INTEGRATION_ENGINE_IE1.md`](docs/INTEGRATION_ENGINE_IE1.md).
- IE-1.1 parses reviewed email headers into editable fields, uses direct Android default resolution for attachment-free email and dialer handoffs, accepts named-place/street destinations and adds Maps place search. See [`docs/INTEGRATION_ENGINE_IE1_1.md`](docs/INTEGRATION_ENGINE_IE1_1.md).
- Documents are imported through Android's Storage Access Framework and copied to app-private storage. Each uses a UUID, SHA-256 content hash and SQLite metadata row; extracted text is stored separately for later indexing. Same-content imports prompt the user to skip or replace the displayed name.
- Import limits: 20 MiB per original, 300 PDF pages and 1,000,000 extracted characters. Invalid UTF-8 text is rejected. Image-only/scanned PDFs are retained with a `NEEDS_OCR` status; OCR is deferred.
- Documents can be inspected, re-indexed, individually deleted or deleted together after confirmation. Deletion records a pending state so a later launch can retry filesystem cleanup after interruption.
- Shared Context receives user-shared text, supported files, and images through Android share intents. Shared items are reviewed before they can be submitted to Gemini; images require an explicit confirmation. The app does not scrape shared URLs.
- Chat supports answer, summary, comparison (with explicit source selection), draft, form, checklist, and guide workflows. Generated output is editable; copying is user initiated. Source details remain separate from the copied message body.
- The first chat request shows a cloud-processing disclosure naming Google Gemini. Later requests are still explicitly submitted by the user. Image submissions show their own review/confirmation.
- Temporary share files are deleted after processing and abandoned files are pruned on startup (24-hour limit and 50 MiB cap). Imported documents and memories persist until deletion.
- Chat history is in-memory only. Clear conversation, document deletion, memory deletion, credential removal, and a confirmed clear-all control are available. Clear-all is not a forensic erase and cannot retract content already sent to Gemini.
- Local retrieval uses lexical BM25, not semantic search. Scanned PDF OCR and app-level data export are not implemented. SQLite documents, extracted text, memory and index data are not separately encrypted at rest.
- Automatic network retries are disabled; retry is user initiated to avoid duplicate requests/charges.
- Multiple instrumentation tests run against isolated temporary data directories. UI accessibility and OEM behavior still need manual testing with TalkBack, larger font scales and additional devices.
- No AccessibilityService, accessibility overlay, screen capture, autonomous app control, microphone, or foreground service is included in the Direction B module.
- Removing those components does not by itself establish Google Play compliance. Review privacy/data disclosures, cloud processing, deletion behavior, all declarations and current store requirements before distribution.

Milestone 7 hardening artifacts are in [`docs/PRIVACY_POLICY_DRAFT.md`](docs/PRIVACY_POLICY_DRAFT.md), [`docs/BETA_TEST_CHECKLIST.md`](docs/BETA_TEST_CHECKLIST.md), [`docs/BETA_FEEDBACK_TEMPLATE.md`](docs/BETA_FEEDBACK_TEMPLATE.md), [`docs/KNOWN_LIMITATIONS.md`](docs/KNOWN_LIMITATIONS.md), and [`docs/DATA_FLOW.md`](docs/DATA_FLOW.md). The privacy draft is not publishable until the owner fills marked fields and obtains qualified review.

Milestone 2's design, dependency/license decision, schema and test inventory are documented in [`docs/DOCUMENT_LIBRARY.md`](docs/DOCUMENT_LIBRARY.md).

The original source tree, `build.sh`, accessibility configuration, and local `ScreenAgent.apk` are preserved outside the Gradle module. They remain available as legacy reference; the APK remains ignored by Git. The legacy app's installed data is untouched. The product roadmap is in [`docs/PRODUCT_AND_ENGINEERING_PLAN.md`](docs/PRODUCT_AND_ENGINEERING_PLAN.md).

Milestone 4 memory schema, consent, retrieval limits and privacy behavior are documented in [`docs/PERSONAL_MEMORY.md`](docs/PERSONAL_MEMORY.md).

IE-0 provides the action contracts and policy/coordinator foundation. IE-1 activates only the Android intent adapters listed above; Gmail/Calendar APIs remain planned. See [`docs/INTEGRATION_ENGINE_IE0.md`](docs/INTEGRATION_ENGINE_IE0.md) and [`docs/INTEGRATION_ENGINE_IE1.md`](docs/INTEGRATION_ENGINE_IE1.md).
