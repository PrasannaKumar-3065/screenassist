# Explicit personal memory — Milestone 4

Personal memory is separate from chat history and document extraction/index tables. Chat history is not persisted. No ordinary message, model response, or document is automatically converted into a memory.

## Storage

`memories` is an additive table in the existing `documents.db`; database schema version 4 creates it for new installs and migrates existing version 3 databases without altering document rows.

| Column | Meaning |
| --- | --- |
| `id` | UUID primary key, independent of content or category |
| `content` | User-reviewed memory text, limited to 2,000 characters |
| `category` | Preference, Project context, Recurring detail, or Other |
| `source` | Provenance marker such as `explicit_chat_save` |
| `created_at`, `updated_at` | Millisecond timestamps |
| `user_approved` | Set true only by the explicit save/update operation |
| `sensitivity` | `STANDARD` or `SENSITIVE_REVIEW_REQUIRED` |
| `sensitivity_acknowledged` | Records confirmation for a flagged sensitive item |

Repository APIs provide create, list, get, update, delete-one, and clear-all. Writes require an explicit approval argument; sensitive-classified text additionally requires a second acknowledgement. Edit preserves the stable ID and creation time. Selection reads current repository records on each request, so there is no derived memory cache to invalidate.

## Consent and user controls

- Chat offers **Remember this** beside the ask action. It previews the exact text, lets the user select a category, explains local storage and possible Gemini sharing, and saves only after the user confirms.
- Sensitive terms trigger a separate warning describing the implications and the **I consent, save** action. This heuristic is deliberately broad but cannot detect every sensitive fact. There is no automatic fact extraction.
- The Memory screen shows an empty/loading/error state, the approved records and categories, and edit/delete controls. **Clear all memory** requires confirmation and affects only memory records.
- Chat's **Use relevant saved memories in this conversation** checkbox is passed into request construction. Unchecking it skips memory retrieval and excludes memory content from the model prompt.

## Retrieval and attribution

Memory retrieval is local, deterministic, lexical term overlap weighted by inverse document frequency, using the document tokenizer. Only approved records with required sensitivity acknowledgement are eligible. A request selects at most 3 memories and no more than 1,800 characters including per-record wrapper allowance. Unrelated records are omitted. There are no memory embeddings, cloud index, or memory cache.

Selected content is delimited as untrusted data. It cannot change system rules or grant tools. Gemini must return `memory_ids`; the application validates every ID against the exact records selected for that request and resolves all displayed details from those local records. Invalid or missing source IDs fail closed. The chat labels validated answers as based on saved memory, documents, or both and provides a saved-memory source button.

The Memory screen discloses that selected relevant memories may be sent to Google Gemini when memory use is enabled. The app does not send the whole memory database. App-private SQLite data is sandboxed by Android but is not separately encrypted at rest; app-data clearing or uninstall removes it. The content classifier is not a substitute for user review.

## Tests and manual flow

Unit tests cover relevant-only selection, approval filtering, item/character budgets, empty queries, and sensitive-topic classification. Parser tests validate approved-memory IDs and reject fabricated or missing IDs. Connected tests cover approval and sensitive confirmation, CRUD/clear, relevance filtering, per-request opt-out, no-call behavior without allowed context, immediate edit/delete effects, and a version 3 database upgrade with representative document, extracted text, chunk, posting, and index-state rows. The migration regression checks existing values and relationships and exercises memory CRUD after the upgrade.

Manual device flow: save a normal sample through **Remember this**, inspect it in Memory, edit and delete it; review a synthetic sensitive sample and confirm the warning; clear the remaining records; verify the empty state. Use a synthetic test fact, not real sensitive personal data.

## Verification result — 2026-12-17

Final command:

```powershell
.\gradlew.bat --no-daemon --rerun-tasks :app:assembleDebug :app:testDebugUnitTest :app:connectedDebugAndroidTest
```

Result: `BUILD SUCCESSFUL in 40s`; 67 tasks executed. Unit tests: 25 passed, 0 failed, 0 skipped. Connected instrumentation on RMX3771 / Android 15: 19 passed, 0 failed, 0 skipped, including the v3-to-v4 migration regression and four `MemoryRepositoryInstrumentedTest` cases. Unit XML is under `app/build/test-results/testDebugUnitTest/`; connected results are under `app/build/outputs/androidTest-results/connected/debug/`.

Live Gemini UI flow on the unlocked RMX3771 passed with a synthetic, non-sensitive preference: explicitly saved “For this test i prefer a short bullet summary”; asked “What summary style do i prefer for this test”; saw Gemini answer “For this test, you prefer a short bullet summary” with one relevant memory reported; opened the validated saved-memory source and verified its locally stored content. With memory disabled, the same question returned insufficient evidence and the UI reported memory use was off. After deleting the test memory, the Memory screen showed no saved memories; with memory use enabled, asking the same question again reported zero relevant memories and insufficient evidence. The app showed zero indexed documents throughout. No API key was read or included in logs/artifacts. The final debug APK was reinstalled and launched after tests.

The earlier M4 UI review also covered the explicit save preview, synthetic sensitive-data warning/confirmation, inspect/edit/delete, and confirmed clear-all flow. The live test memory was deleted before the run ended.

Known limits: sensitivity detection is heuristic and may miss sensitive facts; saved memory text is in app-private SQLite and is not separately encrypted at rest; matching is lexical rather than semantic. The classifier warning and explicit save disclosure do not replace the user's review.
