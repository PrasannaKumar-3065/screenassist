# ScreenAgent B beta test checklist

Run with synthetic or consented, non-sensitive documents. Do not put API keys, private documents, screenshots, or personal memories in bug reports.

## Install and upgrade

- [ ] Install on a clean supported Android device; launch and open Settings/About.
- [ ] Upgrade from the prior beta and verify documents, index, memory, and encrypted API key remain readable.
- [ ] Confirm the app ID/signing lineage is the intended beta identity before distributing a release build.
- [ ] Test target API 36 and the oldest supported API on at least two OEMs.

## Documents and retrieval

- [ ] Import TXT, Markdown, and a text PDF through the system picker.
- [ ] Test empty, malformed, unsupported, duplicate, oversized, and near-limit files.
- [ ] Cancel during file copy/indexing; verify no partial document/index remains.
- [ ] Force-stop/restart during import and indexing; verify pending cleanup/retry is understandable.
- [ ] Ask a supported question and inspect source name/page; ask an unsupported question.
- [ ] Delete one document, then all documents; verify extracted text/chunks/postings are unavailable.
- [ ] Test low-storage behavior and a multi-page/large-but-allowed PDF.

## Memory, sharing, and model requests

- [ ] Explicitly save, inspect, edit, delete, and clear a synthetic memory.
- [ ] Disable memory for a conversation and verify it is omitted from the request.
- [ ] Share text, URL, PDF, one image, and multiple images; confirm review precedes network submission.
- [ ] Cancel share review; confirm no Gemini request occurs and temporary files are cleaned.
- [ ] Test offline, timeout, authentication, quota, malformed response, cancellation, and response-size errors.
- [ ] Verify first-request cloud disclosure appears and cancel prevents network use until accepted.
- [ ] Verify API key replacement and removal without exposing it in UI, logs, or reports.

## Deletion, privacy, and UI access

- [ ] Clear conversation, documents, memories, API key, and all app data independently.
- [ ] Confirm the clear-all explanation covers local scope and previously transmitted provider data.
- [ ] Inspect Logcat for synthetic canary text and credentials; neither should appear.
- [ ] Test TalkBack labels/focus order, 200% font scale, contrast, keyboard navigation, and touch targets.
- [ ] Confirm the merged release manifest contains no AccessibilityService, microphone, screen-capture, or unrelated exported component.
- [ ] Collect feedback only through the owner-approved channel and avoid uploading user content.

## Report blockers

Stop beta distribution for any reproduced data loss, unbounded resource use, secret/content logging, unexplained cloud transfer, or inaccessible core control. Record device/API, app version, steps, expected/actual result, and redacted logs.
