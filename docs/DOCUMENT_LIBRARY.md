# Direction B document library

## Scope

The Documents screen imports user-selected TXT, Markdown and text-based PDF through `ACTION_OPEN_DOCUMENT`. The selected stream is copied into app-private storage and is never sent to Gemini or another service. The original display name is metadata only; UUIDs identify documents and their private files. SHA-256 detects same-content imports.

Users can inspect metadata and extraction status, re-index from the private original, delete one document, or confirm deletion of the whole library. Database rows track pending deletion so startup can finish filesystem cleanup after an interrupted delete. Text is stored separately from originals and in its own database table for later indexing.

## Storage and schema

`DocumentDatabase` uses Android's `SQLiteOpenHelper` and the platform SQLite engine, avoiding an added ORM. The `documents` table stores the stable ID, display name, canonical MIME type, byte size, import time, extraction status, page count, internal storage reference, extraction error and content hash. `document_text` stores extracted text separately by document ID. Original and text copies reside below `filesDir/documents/` in `originals/` and `text/`; incomplete imports are staged under `staging/` and removed at startup.

IDs are generated UUIDs, never filenames. Internal paths are generated from IDs and validated before access. Duplicate filenames are retained independently. Duplicate content is detected by hash and the UI offers replace-name or skip.

## Limits and extraction

- Maximum original stream: 20 MiB, checked while copying (provider-reported size is not trusted).
- Maximum extracted text: 1,000,000 characters.
- Maximum PDF page count: 300.
- TXT/Markdown: strict UTF-8 decoding; newline variants are normalized. Markdown markers/headings are retained.
- PDF: page-level text extraction with `[Page N]` markers and a persisted page count. A PDF with pages but no embedded text is retained as `NEEDS_OCR` with a clear deferred-OCR explanation. Malformed PDFs are retained as `FAILED` with an extraction error.

Scanned PDF OCR, indexing, embeddings, semantic search, RAG, document-derived Gemini requests and personal memory are out of scope for this milestone.

## PDF dependency decision

The implementation uses `androidx.pdf:pdf-core:1.0.0-beta01` and `androidx.pdf:pdf-document-service:1.0.0-beta01`. AndroidX PDF provides per-page PDF text content and a sandboxed document service; the latter is included because the core artifact supplies the PDF APIs and the service artifact provides their implementation. The API release is beta, so upstream API changes remain a maintenance risk. AndroidX's official release notes record `1.0.0-beta01` on August 26, 2026 and list ongoing PDF API changes. The library is published under Apache License 2.0. The selected artifacts require Android SDK Platform 36 extension 19 at compile time; minSdk remains 30. We rejected PDFBox Android 2.0.27.0 because its upstream release was materially older and the AndroidX API met this narrow use case without a separate parser stack.

Added dependency reasons:

| Dependency | Reason | License |
| --- | --- | --- |
| `androidx.pdf:pdf-core:1.0.0-beta01` | Android-compatible PDF document and page-text APIs | Apache-2.0 |
| `androidx.pdf:pdf-document-service:1.0.0-beta01` | Sandboxed PDF document implementation needed by pdf-core | Apache-2.0 |
| `junit:junit:4.13.2` (test only) | Existing minimal JVM unit test framework | EPL-1.0 / GPL-2.0 with Classpath Exception |

The PDF dependency adds AndroidX/Kotlin runtime transitive artifacts and the isolated `PdfDocumentServiceImpl`; no OCR or PDF viewer artifacts are included. The built debug APK is about 14.8 MiB. AndroidX PDF also contributes a few library-initialization components to the merged manifest; the PDF service is non-exported and isolated. No document-processing library is used for TXT/Markdown.

## Verification

Run on Windows with the Android Studio JBR 25 and SDK installed:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat --no-daemon :app:assembleDebug :app:testDebugUnitTest :app:connectedDebugAndroidTest
```

Unit tests exercise type/MIME checks, UTF-8 and Markdown extraction, empty/corrupt text, and extraction-size limits. On-device instrumentation tests exercise TXT/Markdown/PDF extraction, restart persistence, page count/provenance, OCR status, duplicate content and names, unsupported/empty/oversized inputs, corrupt PDFs, individual deletion, delete-all, and activity launch. Fixtures live under `app/src/androidTest/assets/document-fixtures/`.

## Remaining review items

- AndroidX PDF is beta and should be pinned until an upgrade is tested.
- OCR for scanned PDFs is intentionally absent.
- App-private files survive normal restarts/reboots, but Android app-data clearing or uninstall removes them; no export/backup migration is implemented.
- Review the full privacy notice, data-retention controls and applicable store policies before release. Removing AccessibilityService does not establish Play compliance.
