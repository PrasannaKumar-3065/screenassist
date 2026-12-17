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

## Milestone 1 scope and current limitations

- The manifest retains only `INTERNET`, needed for the explicit Gemini chat request.
- API keys entered in Settings are encrypted with an Android Keystore AES/GCM key.
- Gemini is the only implemented `LlmClient`; the abstraction is ready for later providers.
- The chat retrieves relevant passages from the local SQLite BM25 index and sends only selected excerpts to Gemini. It validates returned chunk citations and resolves displayed source metadata locally; it does not upload the whole library. Conversation history is not persisted.
- Personal memory is stored separately in SQLite and is saved only through the explicit **Remember this** review/confirmation action. Users can inspect, edit, delete one item, or clear all. A conservative sensitive-content warning requires a separate confirmation; detection is heuristic and cannot identify every sensitive fact.
- The chat can include at most 3 relevant approved memories within a 1,800-character memory budget. The per-conversation **Use relevant saved memories** checkbox is enforced by the request builder. Only selected memories may be sent with a request; the memory database is never appended wholesale.
- Documents are imported through Android's Storage Access Framework and copied to app-private storage. Each uses a UUID, SHA-256 content hash and SQLite metadata row; extracted text is stored separately for later indexing. Same-content imports prompt the user to skip or replace the displayed name.
- Import limits: 20 MiB per original, 300 PDF pages and 1,000,000 extracted characters. Invalid UTF-8 text is rejected. Image-only/scanned PDFs are retained with a `NEEDS_OCR` status; OCR is deferred.
- Documents can be inspected, re-indexed, individually deleted or deleted together after confirmation. Deletion records a pending state so a later launch can retry filesystem cleanup after interruption.
- Shared Context is a navigation placeholder. Memory and document retrieval use local lexical matching; embeddings, vector databases, multiple AI providers, and MCP remain deferred.
- No AccessibilityService, accessibility overlay, screen capture, autonomous app control, microphone, or foreground service is included in the Direction B module.
- Removing those components does not by itself establish Google Play compliance. Review privacy/data disclosures, cloud processing, deletion behavior, all declarations and current store requirements before distribution.

Milestone 2's design, dependency/license decision, schema and test inventory are documented in [`docs/DOCUMENT_LIBRARY.md`](docs/DOCUMENT_LIBRARY.md).

The original source tree, `build.sh`, accessibility configuration, and local `ScreenAgent.apk` are preserved outside the Gradle module. They remain available as legacy reference; the APK remains ignored by Git. The legacy app's installed data is untouched. The product roadmap is in [`docs/PRODUCT_AND_ENGINEERING_PLAN.md`](docs/PRODUCT_AND_ENGINEERING_PLAN.md).

Milestone 4 memory schema, consent, retrieval limits and privacy behavior are documented in [`docs/PERSONAL_MEMORY.md`](docs/PERSONAL_MEMORY.md).
