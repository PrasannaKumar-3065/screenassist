# Known limitations and beta risks

- BYOK credentials are encrypted with Android Keystore-backed AES-GCM, but a client-side app cannot make a user-supplied key impossible to inspect on a compromised or controlled device.
- Document text, chunks, memories, and SQLite indexes are in app-private storage but are not separately encrypted at rest.
- Local retrieval is lexical BM25, not semantic search. Grounded citation IDs are validated against supplied passages, but semantic truth of every model-generated claim is not mechanically proven.
- Scanned PDFs require OCR, which is not implemented. PDF parsing has page/text/file bounds and uses AndroidX PDF's sandboxed loader; parser behavior should be exercised with adversarial PDFs before a broad beta.
- Imported documents remain until deleted. Google Gemini may retain/process user-submitted request content under Google's applicable terms; ScreenAgent cannot retract cloud submissions.
- App-controlled clear-all removes local records and cache but is not a forensic secure erase of flash storage and cannot erase provider-side copies.
- Chat history is not persisted and cannot currently be exported. Documents/memories also have no app-level export workflow.
- Temporary shared files are normally deleted immediately; abandoned share files are cleaned on launch with a 24-hour age limit and 50 MiB cache cap.
- Automatic network retries are disabled. Users can manually retry after reviewing an error; this avoids duplicate request charges and repeated transfer.
- Full TalkBack, font-scale, contrast, and OEM accessibility/usability checks still require manual device coverage.
- Privacy-policy owner fields, provider terms, support contact, and jurisdiction-specific disclosures require owner and qualified legal review. No legal or store compliance approval is claimed.
- Release signing identity and signing-key continuity must be finalized before any public release; this repository does not contain a production signing key.
