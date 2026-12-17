# ScreenAgent — Direction B Product & Engineering Plan

**Document status:** Product/engineering proposal  
**Prepared:** 17 December 2026  
**Source reviewed:** `ScreenAgent-source.zip`  
**Current product direction:** Direction B — Personal Context Agent  
**Deferred direction:** Direction C — Extensible agent with MCP, multiple providers and advanced device/tool control

---

## 1. Executive decision

Build ScreenAgent as a **personal-context assistant** first. Its core value should be that it can understand information the user intentionally gives it—documents, screenshots, shared text, and explicitly saved personal context—and use that information to provide accurate answers, summaries, drafts, and guided next steps.

Do not make universal autonomous control of arbitrary Android apps the first release goal. The present implementation uses an AI model to plan and execute AccessibilityService actions. Google's current Play policy says that Accessibility API use which lets an app autonomously initiate, plan, and execute actions or decisions is prohibited, except for verified accessibility tools where that autonomous behavior serves the app's core disability-support purpose. Google also explicitly says that a general voice assistant that merely helps people with motor impairments is not enough to qualify as an accessibility tool.

The recommended product split is:

1. **ScreenAgent B — Personal Context Assistant:** the first product to build. It imports the user's documents, indexes them, retrieves relevant passages, supports explicit personal memory, accepts user-shared screen/context content, and returns answers and drafts. It does not autonomously operate arbitrary third-party apps through AccessibilityService.
2. **ScreenAgent C — Extensible Agent:** a later expansion after B is reliable. It adds multiple model providers, MCP, app/tool integrations, developer-defined workflows, and a carefully governed action system. Its distribution and permitted Android control capabilities must be decided separately; adding MCP does not create an exemption from store policies.
3. **A genuine accessibility product is a separate product decision:** pursue only after research with people with specific disabilities and only if disability support is truly the primary purpose. Do not market a general-purpose assistant as an accessibility tool merely to obtain an exception.

**Release strategy:** use GitHub Releases or a controlled website for an early beta; prepare a policy-compatible B build for Google Play; evaluate Samsung Galaxy Store; consider F-Droid only if the code, dependencies, build process, and network-service model meet its requirements.

---

## 2. Product definition

### 2.1 Product statement

> ScreenAgent is a personal-context assistant that helps users understand and use their own information. It can answer questions from selected documents, understand content deliberately shared from other apps, remember facts the user explicitly chooses to save, and prepare useful drafts and next steps.

### 2.2 Main user promise

The user should not have to repeatedly explain the same context or manually search through a pile of documents. They should be able to ask a question and receive an answer grounded in the information they have provided—with references to the source documents and a clear explanation when the information is missing.

### 2.3 Initial target users

Start with users who regularly work with personal documents and information:

- Students working with notes, textbooks, assignments, and PDFs.
- Freelancers and professionals handling proposals, forms, invoices, and reference documents.
- People managing multiple personal documents and needing help finding, comparing, or drafting information.
- Users who want to share text or a screenshot from another app and ask for contextual help.

These are initial hypotheses, not validated market segments. Interview prospective users before committing to the final positioning.

### 2.4 What B must do

| Capability | B release requirement | Notes |
|---|---|---|
| Document import | Yes | Start with PDF, TXT and Markdown; add OCR/image extraction after the text pipeline is stable. |
| Document search | Yes | Search local index and retrieve only relevant passages. |
| Grounded Q&A | Yes | Answers should cite filename and page/section where available. |
| Summarization | Yes | Summaries should preserve source references. |
| Personal memory | Yes, explicit only | User chooses what to remember, inspect, edit and delete. |
| Share-in context | Yes | Receive selected text, links, PDFs and user-selected images/screenshots through Android intents. |
| Drafting | Yes | Create emails, replies, form text, plans and checklists for user review. |
| Screen awareness | Yes, user initiated | User shares screen text or a screenshot; no silent or continuous observation. |
| Voice input | Optional, user initiated | Push-to-talk/dictation can be added without always-on microphone monitoring. |
| General autonomous cross-app control | No | Do not include in the Play-oriented B build. |
| MCP / multiple model providers | Later | Direction C. |

### 2.5 What B should not promise

- It does not automatically understand every app on the phone.
- It does not continuously watch the screen.
- It does not silently read private content from other applications.
- It does not submit forms, make purchases, send messages, delete information, or change settings autonomously.
- It does not claim that a model answer is correct merely because it sounds confident.
- It is not a replacement for a professional adviser, a secure password manager, or a dedicated screen reader.

---

## 3. Google Play and accessibility policy decision

### 3.1 Why the current agent loop is a Play Store risk

Google's official AccessibilityService guidance states:

- Accessibility API actions must have a narrow and clearly understood purpose.
- Autonomous initiation, planning and execution of actions or decisions using Accessibility API is prohibited for ordinary apps.
- Deterministic, rule-based automation following a static, human-defined script is treated differently.
- Verified accessibility tools may use autonomous functionality when that functionality serves their core purpose of assisting people with disabilities.
- An app must have disability support as its primary purpose to declare itself an accessibility tool. A general voice assistant that happens to help people with motor impairments does not qualify.

The current ScreenAgent source asks Gemini to generate a sequence of phone actions and then performs those actions. That is the exact architectural pattern that makes the Play policy a material risk. A disclosure screen or a privacy-policy paragraph does not override the prohibition on autonomous AccessibilityService action planning/execution.

Official policy:  
https://support.google.com/googleplay/android-developer/answer/10964491

### 3.2 Recommended B build boundary

For the Play-oriented B build:

- Remove the AccessibilityService declaration and its service metadata from the application manifest.
- Do not request accessibility permissions to read other apps or dispatch arbitrary gestures.
- Do not use an accessibility overlay as the product's primary UI.
- Use the Android Sharesheet/`ACTION_SEND` and other user-initiated intents to receive information the user chooses to share.
- Use Storage Access Framework pickers for document import.
- Use explicit user-triggered screenshot sharing if visual context is needed.
- Return answers, drafted text, checklists, and user-confirmed links/actions.
- Where a supported public app API or documented Android intent exists, integrate narrowly and keep the action user initiated and clearly described.

This is a conservative product boundary, not a guarantee of Google Play approval. Re-check all Play policies and complete the relevant declarations before submission.

### 3.3 If an accessibility edition is pursued

Do not use a generic “accessibility friendly” label. First choose a real problem and primary user group, for example:

- Motor impairments: an alternative voice/switch input experience that materially reduces the motor interaction required to operate the device.
- Low vision: screen-reading and spoken contextual guidance designed around actual low-vision workflows; do not claim to replace Android's screen reader without the necessary quality and testing.
- Cognitive or learning disabilities: simplified, guided workflows that address a documented barrier.

Then:

1. Interview people in the chosen user group and relevant accessibility specialists.
2. Observe real workflows and identify barriers the product can specifically remove.
3. Build and test the accessibility features with those users.
4. Make disability assistance the real primary product purpose and make this obvious in the app's listing and onboarding.
5. Complete Google's accessibility declaration and provide the demonstration video requested by Play Console.
6. Keep the product compliant with other policies, including User Data, Malware, Device and Network Abuse, and Deceptive Behavior.

A genuine accessibility product can still be useful to other people, but its product purpose and marketing must remain truthful.

---

## 4. Audit of the uploaded ScreenAgent source

The following findings are based on the files in `ScreenAgent-source.zip`.

### 4.1 Existing application structure

| File | Current responsibility |
|---|---|
| `AndroidManifest.xml` | Declares the app, microphone/internet/foreground-service permissions, activity and AccessibilityService. |
| `res/xml/a.xml` | AccessibilityService configuration: gestures, window content, screenshots and key-event filtering. |
| `src/p/Main.java` | Basic activity UI, settings, document picker, chat, overlay controls and task entry. |
| `src/p/Agent.java` | Floating bubble, wake phrase/dictation, screenshot capture, Gemini action loop and Android gesture/text execution. |
| `src/p/Ai.java` | Gemini HTTP request, document file loading, conversation logging and request construction. |
| `build.sh` | Manual Java/Dex/APK build and signing process. |

### 4.2 Implemented capabilities

- Basic Android activity with chat input and output.
- User-configured Gemini API key and model name.
- PDF, image and text file selection through Android's document picker.
- Local app-private copy of uploaded documents.
- Document bytes sent to Gemini with prompts.
- Screenshot capture through AccessibilityService.
- Floating bubble and status overlay.
- SpeechRecognizer-based voice input and a wake-phrase pattern.
- Double volume-down key activation.
- JSON-driven taps, long presses, swipes, typing, copy/paste, back and home actions.
- A Stop state that increments a run identifier and prevents later steps from continuing when the loop checks it.
- Basic chat history stored in `chat.txt`.

### 4.3 Important gaps and risks

| Area | Current state | Required change |
|---|---|---|
| Android target | `targetSdkVersion="34"` | Upgrade to API 36 for a new Google Play submission under the current target API policy. |
| Build system | Hand-written `javac`/Dex/`aapt`/`zipalign` script | Move to a standard Android Gradle project with reproducible debug/release builds. |
| Application identity | Package `p.agent` | Choose a permanent reverse-domain application ID before public release. |
| Accessibility | Service can retrieve content, capture screenshots and perform gestures | Remove from B's Play-oriented build. Revisit only for a separate, legitimate product purpose. |
| RAG | All documents are attached to every AI request | Add text extraction, chunking, indexing, retrieval and relevant-context selection. |
| Document limits | Files read fully into memory and sent with requests | Add file-size/page limits, extraction limits, error handling and request budgeting. |
| Memory | Chat log tail only; no structured personal memory | Add explicit, inspectable memory records separate from chat history. |
| Provenance | No structured citation mapping | Return filename and page/section for every retrieved passage. |
| API secret | Gemini key stored in ordinary SharedPreferences | Encrypt secrets at rest with Android Keystore-backed encryption; never log them. |
| Data minimisation | All imported documents are sent on each `Ai.ask()` call | Send only selected/retrieved excerpts needed for the current question. |
| Deletion | “Delete all” for docs; no full memory/index lifecycle | Delete the source file, extracted text, chunks, index records and caches together. |
| Screen privacy | Current screenshot is uploaded to Gemini during each action-loop turn | For B, accept screen context only through a user-initiated share/import action. |
| Task safety | Safety relies heavily on a prompt telling the model not to perform sensitive actions | Remove autonomous device actions from B; use explicit user review for drafts and external intents. |
| UI-tree understanding | Accessibility event callback is empty; no full UI-tree traversal is implemented | Do not assume a semantic accessibility-tree reader already exists. It is not currently part of B. |
| Action reliability | Fixed 1.5-second sleeps; gesture completion callbacks are not awaited | Not needed for B. Revisit state-driven execution only in a later agent build. |
| Cache management | Screenshot files are written to cache without an explicit cleanup policy | Remove screen capture from B; add bounded cache cleanup for any future image imports. |
| Voice | Continuous/repeated SpeechRecognizer listening and microphone foreground-service behavior | Start with user-initiated dictation; remove always-on listening from B. |
| Privacy/legal | No privacy policy, data-use disclosure or documented retention process in the ZIP | Add privacy documentation, consent flows, support contact and deletion controls before external beta. |
| Release signing | Build script creates a development keystore with a hard-coded password | Create a private release-signing process; keep keys and credentials out of Git. |

### 4.4 Specific implementation observations

- `Ai.ask()` iterates through every file in the app's `docs` folder and adds each file to the Gemini request. This is not retrieval-augmented generation. It is repeated bulk attachment.
- `Ai.history()` returns only the last 6,000 characters, but task execution does not use that chat history as its personal-context memory.
- `Agent.loop()` has a maximum of 15 turns, waits a fixed 1.5 seconds, sends a screenshot and asks Gemini for JSON actions.
- The model prompt includes a useful warning that screen/document content is untrusted and should not be treated as instructions. Keep this principle, but do not treat a prompt as a complete security boundary.
- `dispatchGesture()` is called without a completion callback. The loop uses timed sleeps rather than confirming the UI action finished and produced the expected state.
- The upload code copies selected file content into app-private storage, but does not establish a comprehensive file-size, extraction, retention or deletion policy.
- The current user interface is a functional prototype, not a production user experience. It has buttons for Settings, Upload, Files, Overlay on/off, Chat and Do on phone.

---

## 5. Target architecture for Direction B

Keep the first implementation simple, local-first, and modular. Do not introduce MCP or a multi-provider abstraction project yet. However, keep the model-calling code behind one small interface so it can be extended later without rewriting the application.

### 5.1 High-level architecture

```text
Android UI
  ├── Chat screen
  ├── Document library
  ├── Memory manager
  ├── Shared-content inbox
  └── Settings / privacy controls

Android entry points
  ├── ACTION_OPEN_DOCUMENT (user picks files)
  ├── ACTION_SEND / Sharesheet (user shares text, links, files)
  └── Optional user-triggered voice dictation

Application / domain layer
  ├── ConversationUseCase
  ├── ImportDocumentUseCase
  ├── RetrieveContextUseCase
  ├── SaveMemoryUseCase
  ├── DeleteDocumentUseCase
  └── DraftResponseUseCase

Context engine
  ├── File type detection
  ├── Text extraction
  ├── Normalisation
  ├── Chunking
  ├── Local indexing (FTS/BM25 first)
  ├── Retrieval and ranking
  └── Citation mapping

Data layer
  ├── Original documents
  ├── Extracted text and document metadata
  ├── Chunks and search index
  ├── Explicit user memories
  ├── Conversations
  └── User settings / encrypted secrets

Model layer
  └── GeminiClient (only provider in B v1)
```

### 5.2 Suggested module boundaries

Use a conventional Android Gradle project. Java can be retained initially to reduce migration risk; Kotlin is also a reasonable choice for new Android code. Do not rewrite everything into another language solely for style.

Suggested logical packages:

```text
app/
  ui/
    chat/
    documents/
    memory/
    settings/
    share/
  domain/
    model/
    usecase/
    retrieval/
  data/
    database/
    documents/
    repository/
    security/
  ai/
    GeminiClient
    PromptBuilder
    ResponseParser
```

Use clear interfaces between UI, domain, persistence and model calls. The UI must not build raw Gemini HTTP requests or access database tables directly.

### 5.3 State management

Represent long-running work explicitly. Suggested states:

```text
IDLE
IMPORTING
EXTRACTING
INDEXING
RETRIEVING
GENERATING
AWAITING_USER_REVIEW
COMPLETED
FAILED
CANCELLED
```

Show understandable progress, allow cancellation, and preserve enough state to recover gracefully from process death or a network failure.

---

## 6. Document ingestion and local knowledge base

This is the foundation of Direction B.

### 6.1 First supported formats

Start with:

1. Plain text (`.txt`).
2. Markdown (`.md`).
3. Text-based PDF.

Add DOCX and image OCR only after the first three work reliably. Scanned PDFs need an OCR path and should be labelled as such in the UI.

### 6.2 Import flow

```text
User chooses a file
      ↓
Read file metadata and size
      ↓
Validate format and limits
      ↓
Copy into app-private document storage
      ↓
Extract text and page/section metadata
      ↓
Normalise text
      ↓
Split into chunks
      ↓
Save document + chunks
      ↓
Index chunks for retrieval
      ↓
Show “Ready” or a useful extraction error
```

### 6.3 Chunking

Use structure-aware chunking rather than splitting every fixed number of characters.

Initial starting values to evaluate:

- Around 400–700 tokens per chunk.
- Around 50–100 tokens of overlap.
- Prefer paragraph, heading and page boundaries.
- Keep source filename, page number, heading, chunk index and extraction status as metadata.

These are starting parameters for experiments, not universal constants. Measure retrieval quality on real user documents and adjust them.

### 6.4 Local indexing before embeddings

For the first RAG milestone, start with Android SQLite full-text search (FTS5 where available) or another reliable local lexical index. This avoids making mobile embedding inference the first blocker.

Retrieval sequence:

1. Normalise the user's query.
2. Search the local full-text index.
3. Rank candidate chunks using relevance and source metadata.
4. Remove duplicate or near-duplicate passages.
5. Select a small number of useful chunks within a model token budget.
6. Pass only these excerpts to Gemini.
7. Require source references in the response.

After lexical retrieval is validated, add embeddings and hybrid search if tests show that they improve recall for paraphrases and semantic questions.

### 6.5 Do not send every document on every request

The current implementation sends all stored files to Gemini each time. Replace that design.

The model request should contain only:

- The user's current question.
- Relevant retrieved excerpts.
- Required source metadata.
- A short conversation context window where useful.
- The minimum memory entries explicitly selected as relevant.

Do not transmit an entire document library just because the user asks a question about one PDF.

### 6.6 Answer provenance

For document-derived answers, return citations such as:

```text
The warranty period is two years from the purchase date.

Sources:
- invoice.pdf, page 1
- warranty_terms.pdf, section “Coverage”
```

The model must not invent page numbers or file references. The application should attach citation IDs to retrieved chunks and validate the model's cited IDs before rendering the references.

When there is no adequate source, the assistant should say that the available documents do not contain the answer.

---

## 7. Explicit personal memory

A personal-context assistant should not silently build a hidden profile of the user.

### 7.1 Memory design

Use a separate memory store rather than treating conversation history as memory.

Suggested fields:

| Field | Purpose |
|---|---|
| `id` | Stable memory identifier |
| `content` | The saved fact or preference |
| `category` | Preference, project context, recurring detail, etc. |
| `source` | User message or document reference that produced it |
| `created_at` | Creation timestamp |
| `updated_at` | Last update timestamp |
| `user_approved` | Whether the user explicitly approved saving it |
| `sensitivity` | Classification for conservative handling |

### 7.2 User experience

Provide explicit controls:

- “Remember this” to save a fact.
- “Do not remember this” to keep a conversation ephemeral.
- A Memory screen where the user can inspect, edit and delete saved entries.
- “Clear all memory” with a clear confirmation.
- A per-conversation option to prevent memory use.

Do not automatically save sensitive personal information. Ask before saving anything that the user has not clearly requested to retain.

### 7.3 Retrieval

Retrieve only memories relevant to the current question. Do not append the entire memory database to every prompt.

Keep memories distinct from document facts. The assistant should be able to tell the user whether an answer came from a saved preference, a document, or general model knowledge.

---

## 8. User-shared screen and app context

Direction B can still feel contextual without continuous screen surveillance or arbitrary AccessibilityService control.

### 8.1 First approach: Android Sharesheet

Make ScreenAgent a share target. A user can select text, a link, an image, or a document in another app and choose **Share → ScreenAgent**.

The app receives only the content that the source app shares. This gives the user a clear action and keeps the scope narrow.

### 8.2 Screenshot context

For a screenshot-based question:

1. The user takes or selects a screenshot using Android's normal UI.
2. The user shares or imports it into ScreenAgent.
3. ScreenAgent explains that the selected image will be sent to the configured AI service if cloud analysis is enabled.
4. The user submits the question.
5. The assistant answers and does not attempt to operate the source app.

Avoid silent, continuous capture in B.

If a future version uses Android MediaProjection, Android 14+ requires user consent for each capture session and proper lifecycle handling. Official Android guidance:  
https://developer.android.com/about/versions/14/behavior-changes-14#media_projection

### 8.3 Floating interface

Do not make the current AccessibilityService overlay a dependency for B. Start with:

- A normal activity.
- A share target.
- An optional notification/shortcut to open the assistant.
- An optional user-visible bubble only after checking the relevant Android permission and Google Play policies for overlays.

---

## 9. Model integration for B

### 9.1 One provider initially

Keep Gemini as the only provider for the first implementation. Avoid building provider selection, MCP or plugin systems before the knowledge pipeline works.

Create a small internal interface such as:

```java
interface LlmClient {
    ModelResponse generate(ModelRequest request) throws ModelException;
}
```

Implement only `GeminiClient` in B v1. This keeps the call boundary clean without turning the first release into a multi-provider framework.

### 9.2 API key handling

For an early BYOK beta:

- Never hard-code a shared API key into the APK.
- Never commit keys to Git.
- Encrypt any locally stored user key using Android Keystore-backed encryption.
- Keep secrets out of logs, crash reports and analytics.
- Explain that the user's selected excerpts are sent to the configured model provider.

Android Keystore protects key material and encrypted local secrets at rest; it does not make a client-side BYOK design impossible to inspect on a compromised device. For a commercial service, evaluate a backend that issues scoped credentials or proxies model calls, and document exactly what the backend can access.

### 9.3 Prompt and response structure

Separate the system instructions from the retrieved user content. Treat documents, screenshots and shared app content as untrusted data. A document may contain text that looks like an instruction; it must not be allowed to alter the assistant's safety rules or trigger an action.

Use structured response types, for example:

```json
{
  "kind": "answer",
  "answer": "...",
  "citations": [
    { "chunk_id": "...", "document_id": "..." }
  ],
  "confidence_note": "..."
}
```

Other B response kinds can include `summary`, `draft`, `checklist` and `missing_information`. Validate the schema before displaying the response.

### 9.4 Network reliability

Implement:

- Connection and response timeouts.
- Bounded retry with backoff for retryable failures.
- Clear handling of quota and authentication failures.
- Cancellation when the user leaves or cancels a request.
- Token and payload-size budgets.
- A useful offline error state.
- No infinite retry loops.

---

## 10. Privacy and security requirements

ScreenAgent may handle highly personal information. Documents and screen context can contain account details, private messages, addresses, financial information, identity documents and other sensitive material.

### 10.1 Data minimisation

- Store imported files in app-private storage.
- Do not upload an entire library on every request.
- Send only the passages or images required for the user's current request.
- Do not use screen capture or microphone access in the background by default.
- Do not retain raw screenshots longer than the feature needs.
- Do not collect analytics that are unnecessary to operate the product.

### 10.2 User controls

Provide:

- Per-file deletion.
- Clear conversation history.
- Clear saved memory.
- Clear all imported document data and its index.
- Disconnect/clear the configured model credential.
- A clear explanation of cloud processing and the provider receiving data.
- A support contact and privacy policy.

Deletion must be end-to-end: remove original file, extracted text, chunks, search index entries, derived embeddings, cached copies and any app-controlled server copy if one exists.

### 10.3 Prompt injection and unsafe content

- Treat imported content as data, not instructions.
- Do not let retrieved passages change tool permissions.
- Use a strict response schema.
- Do not expose API credentials in model prompts.
- Keep B free of autonomous external action tools.
- In future C, enforce permissions in application code; do not rely on the model's promise to behave.

### 10.4 Indian privacy context

India notified the Digital Personal Data Protection Rules, 2025, with an 18-month phased compliance timeline. The Government's summary highlights consent, purpose limitation, data minimisation, storage limitation, security safeguards, accountability, and clear consent notices. ScreenAgent should adopt those principles from the beginning and obtain legal advice before commercial release; this plan is an engineering/product guide, not a legal opinion.

Official Government summary:  
https://www.pib.gov.in/PressReleasePage.aspx?PRID=2190014

---

## 11. Recommended implementation roadmap

Build one milestone at a time. Do not start MCP or provider switching while document retrieval is still unreliable.

### Milestone 0 — Product and distribution boundary

**Goal:** agree what B is and is not.

Tasks:

- Adopt the product statement in Section 2.
- Confirm that B is a personal-context assistant, not a general autonomous phone controller.
- Decide initial document types and user personas.
- Write short privacy and data-flow diagrams.
- Interview a small group of likely users and collect their real document questions.

**Exit criteria:** a written product scope, an example-task test set and a documented Play-oriented feature boundary.

### Milestone 1 — Android foundation and project structure

**Goal:** make the prototype maintainable and releasable.

Tasks:

- Migrate from `build.sh` to a conventional Android Gradle build.
- Choose permanent application ID, app name and versioning scheme.
- Upgrade `targetSdkVersion` to 36 for a new Play submission.
- Retain or deliberately choose a minimum SDK after checking the intended device audience.
- Remove AccessibilityService and its metadata from the B manifest.
- Remove background microphone/foreground-service behavior unless a clearly user-initiated feature needs it.
- Create packages for UI, domain, data, retrieval and AI.
- Add a real release-signing process; keep signing keys out of the repository.

**Exit criteria:** reproducible debug and release builds, no unnecessary special permissions, clean app launch and navigation.

### Milestone 2 — Document library

**Goal:** import, manage and delete documents reliably.

Tasks:

- Support PDF, TXT and Markdown first.
- Validate extension/MIME type and file size.
- Store document metadata in a database.
- Extract text and page/heading information.
- Show import progress and extraction errors.
- Add individual delete and re-index controls.
- Add full-library deletion.

**Exit criteria:** import, close and reopen the app; documents remain available; delete a document and confirm its data is actually removed.

### Milestone 3 — Local search and RAG

**Goal:** answer questions using only relevant document passages.

Tasks:

- Add structure-aware chunking and metadata.
- Create a local FTS/BM25 index.
- Retrieve relevant chunks and limit context size.
- Add prompt builder and structured model response parser.
- Add validated citations to filename and page/section.
- Add “not found in your documents” behavior.
- Build a test set of questions whose answers are known from imported documents.

**Exit criteria:** answers cite the correct source; irrelevant files are not sent; missing facts are not invented; retrieval passes the agreed evaluation set.

### Milestone 4 — Personal memory

**Goal:** create transparent, user-controlled memory.

Tasks:

- Implement structured memory storage.
- Add explicit save, edit, inspect and delete controls.
- Retrieve only relevant memory items.
- Keep memories separate from document chunks and chat history.
- Add a per-chat “do not use memory” mode.

**Exit criteria:** a user can identify exactly what is saved and remove it completely.

### Milestone 5 — Shared context

**Goal:** make ScreenAgent useful while the user is working in another app.

Tasks:

- Add `ACTION_SEND` support for text and links.
- Add shared-document receiving where supported.
- Add user-selected screenshot/image import.
- Show what content was received before sending it to Gemini.
- Keep the assistant in analysis/drafting mode; do not perform arbitrary device actions.

**Exit criteria:** user can share text or an image from another app, ask a question and receive a contextual response.

### Milestone 6 — Drafting and guided workflows

**Goal:** turn answers into useful outputs.

Tasks:

- Add draft email/message/form text.
- Add checklists and step-by-step guides.
- Add copy-to-clipboard with user action.
- Add opening a link only after an explicit user tap.
- Keep the final send/submit/purchase/delete action in the originating app and under user control.

**Exit criteria:** drafts are editable, sources remain visible and no external action runs without the user's explicit step.

### Milestone 7 — Reliability, privacy and beta

**Goal:** prepare a small external beta.

Tasks:

- Add database migration tests.
- Add import/retrieval/model failure tests.
- Add request cancellation and retry behavior.
- Add privacy policy, terms, support contact and data-flow disclosure.
- Add settings to export/delete user data where appropriate.
- Review every permission and remove unused declarations.
- Test on multiple Android versions and OEMs.
- Collect opt-in feedback without logging document content.

**Exit criteria:** no known critical data-loss/security bugs, tested deletion, stable document retrieval and a clear explanation of cloud processing.

### Milestone 8 — Store submission decision

**Goal:** decide whether the current B release is suitable for Google Play.

Tasks:

- Re-read the current AccessibilityService, User Data, Data Safety and target API policies.
- Confirm the manifest contains no unnecessary AccessibilityService.
- Complete accurate Data Safety and privacy declarations.
- Prepare store screenshots and a truthful listing.
- Build and test the release AAB targeting API 36 or newer as required at submission time.
- Start with internal testing, then closed testing, then staged production rollout.

**Exit criteria:** store submission package and declarations reviewed against the actual code and data flows. Approval is not guaranteed.

---

## 12. Testing and acceptance checklist

### Document and retrieval tests

- [ ] Import a small TXT file.
- [ ] Import a multi-page text PDF.
- [ ] Import a Markdown document with headings.
- [ ] Reject unsupported or oversized files with a clear message.
- [ ] Reopen the app and confirm the library persists.
- [ ] Ask a factual question and verify the citation points to the correct page/section.
- [ ] Ask a question whose answer is absent and verify the app says it cannot find the answer.
- [ ] Ask a question about one file and verify unrelated files are not attached to the model request.
- [ ] Delete a file and verify its extracted text and index entries are deleted too.

### Memory tests

- [ ] Save a memory only after explicit user action.
- [ ] Inspect and edit a saved memory.
- [ ] Delete one memory.
- [ ] Clear all memory.
- [ ] Verify that deleted memory is not retrieved again.
- [ ] Verify that a chat with memory disabled does not receive memory context.

### Shared-context tests

- [ ] Share selected text into ScreenAgent.
- [ ] Share a URL into ScreenAgent.
- [ ] Share a user-selected image or screenshot.
- [ ] Verify the user sees what is about to be sent to the model.
- [ ] Verify ScreenAgent does not silently read or act inside the source app.

### Privacy and security tests

- [ ] No API key in source code or logs.
- [ ] No full document contents in Logcat or crash reports.
- [ ] No background screen capture.
- [ ] No always-on microphone in B.
- [ ] Clear history, documents and memory independently.
- [ ] Confirm all app-controlled caches are removed by the relevant delete action.
- [ ] Verify TLS/HTTPS for every network request.
- [ ] Verify retrieved document text cannot change system instructions or invoke tools.

### Device tests

Test at least one physical device on each supported Android API band chosen for release. Given the current target API requirement, include Android 16/API 36 in the release test matrix. Also test common OEM behavior for file pickers, background restrictions, font scaling, keyboard appearance, and share targets.

---

## 13. Distribution strategy

### 13.1 GitHub Releases — first beta

Best for early technical testers and controlled distribution.

Prepare:

- Signed APK built from a tagged source release.
- Release notes and known limitations.
- SHA-256 checksum.
- Privacy policy and data-flow explanation.
- Minimum Android version and permissions list.
- Upgrade instructions that preserve app data and use the same signing certificate.
- A process to revoke/replace a compromised release key if needed.

Do not use the development keystore generated by the current `build.sh` as the long-term production signing identity.

### 13.2 Own website — direct distribution

Useful when the product has a stable audience. Provide HTTPS downloads, version history, checksums, signing-certificate information, changelog, privacy policy and support contact.

Android developer verification is expanding. As of the current Android documentation, verification protections began rolling out on September 30, 2026 in Brazil, Indonesia, Singapore and Thailand, with broader global rollout planned in 2027. Developers distributing outside Google Play should prepare to register their developer identity and package names where the rules apply.

Official Android developer verification guide:  
https://developer.android.com/developer-verification/guides

### 13.3 Google Play — main B distribution target

Google Play offers the broadest mainstream discovery path, but submit only the version whose behavior and declarations match policy.

Current target API requirement: starting August 31, 2026, new apps and updates must target Android 16/API 36 or higher. Check this page again immediately before submission because it can change:

https://support.google.com/googleplay/android-developer/answer/11926878

### 13.4 Samsung Galaxy Store

A possible additional Android channel. Samsung requires Seller Portal registration and commercial seller status to distribute apps. It also asks publishers to provide app and seller details, privacy policy URL and support information.

Official guide:  
https://developer.samsung.com/galaxy-store/prepare.html

### 13.5 F-Droid

Consider only if the project is genuinely open source and the complete dependency/build setup complies with F-Droid's inclusion rules. F-Droid's main repository expects FLOSS applications, source-based/reproducible builds and restrictions on proprietary tracking and dependencies. A cloud AI service dependency may need to be declared and assessed; acceptance is not guaranteed.

Official policy:  
https://f-droid.org/en/docs/Inclusion_Policy/

### 13.6 Recommended order

1. GitHub private beta for a small group.
2. Fix reliability and privacy issues.
3. Submit B to Google Play only after a policy review.
4. Publish through the website as a parallel release channel.
5. Evaluate Samsung Galaxy Store.
6. Consider F-Droid after open-source and dependency decisions are final.

---

## 14. Direction C — explicitly deferred

Do not implement these in the first B milestone. Keep the architecture ready for them but finish the personal-context foundation first.

### Planned C capabilities

- Multiple model providers: Gemini, OpenAI-compatible APIs, other hosted providers and possible local models.
- Provider settings, per-provider capabilities and cost controls.
- MCP client support and carefully selected MCP servers.
- Tool catalog and permissions.
- Reusable workflows/skills.
- App-specific integrations and documented Android intents.
- Advanced task planning, execution and state verification where legally and distribution-policy appropriate.
- Developer mode, audit log and tool diagnostics.

### Future C safety architecture

Every future tool should declare:

- Name and purpose.
- Read/write/execute capability.
- Data it can access.
- Whether it changes external state.
- Whether confirmation is required.
- Allowed app/domain scope.
- Timeout and cancellation behavior.

The application—not the model—must enforce these permissions. High-impact actions require user confirmation. The model should never be allowed to grant itself new permissions.

**Important:** MCP is a protocol for exposing tools; it does not exempt an app from Android, Google Play, privacy or distribution policies. If C includes general autonomous AccessibilityService control, that needs a separate distribution and compliance decision. Do not assume a direct APK or a different store makes all platform constraints disappear.

---

## 15. Key product decisions to keep fixed for now

| Decision | Recommendation |
|---|---|
| First product | Direction B — Personal Context Agent |
| First model provider | Gemini only |
| Primary context source | User-selected documents |
| Secondary context source | Text, URLs and images explicitly shared by the user |
| Retrieval | Local FTS/BM25 first; embeddings/hybrid search after evaluation |
| Memory | Explicit user-approved memory only |
| Screen capture | User initiated; no continuous observation |
| Device automation | Out of scope for B Play-oriented build |
| Voice | Optional tap-to-dictate; no always-on hotword initially |
| Storage | Local-first, app-private storage and database |
| Cloud data | Only relevant retrieved excerpts and user-submitted context |
| Distribution | Private beta first; Play-oriented B after policy and privacy review |
| Direction C | Start after B passes quality and reliability criteria |

---

## 16. Definition of “B is mastered”

Direction C should not begin just because the chat interface works. B is ready for expansion when:

1. Document import and deletion are reliable.
2. Retrieval returns relevant passages rather than the entire library.
3. Document-derived answers cite verifiable sources.
4. The assistant handles missing information honestly.
5. Explicit memory is inspectable and deletable.
6. User-shared context works across common Android apps.
7. API credentials, documents and logs are handled safely.
8. Request cancellation, failures and offline conditions are handled cleanly.
9. A repeatable evaluation set demonstrates useful retrieval and answer quality.
10. A small beta group can use the app without developer assistance for ordinary tasks.

Only then should we expand into providers, MCP and advanced agent capabilities.

---

## 17. Official references

1. Google Play — Use of the AccessibilityService API:  
   https://support.google.com/googleplay/android-developer/answer/10964491
2. Google Play — Target API level requirements:  
   https://support.google.com/googleplay/android-developer/answer/11926878
3. Android — Developer verification:  
   https://developer.android.com/developer-verification/guides
4. Android — Android 14 behavior changes and MediaProjection consent:  
   https://developer.android.com/about/versions/14/behavior-changes-14
5. Samsung — Galaxy Store developer preparation:  
   https://developer.samsung.com/galaxy-store/prepare.html
6. F-Droid — Inclusion policy:  
   https://f-droid.org/en/docs/Inclusion_Policy/
7. Government of India / PIB — DPDP Rules 2025 summary:  
   https://www.pib.gov.in/PressReleasePage.aspx?PRID=2190014

Policies, platform requirements and distribution conditions can change. Re-check official sources before each public release.
