# ScreenAgent B data flow

```mermaid
flowchart LR
  User -->|SAF import| App
  User -->|Share intent / explicit memory save| App
  App -->|Original files + extracted text| PrivateFiles[App-private files]
  App -->|Metadata + chunks + postings + memories| SQLite[(App-private SQLite)]
  App -->|Question + top retrieved excerpts| Consent{First-request disclosure accepted?}
  Memory[(Approved memories)] -->|Only relevant, if enabled| Consent
  Consent -->|HTTPS request after user submit| Gemini[Google Gemini API]
  User -->|Review and confirm image analysis| App
  App -->|Image bytes only after confirmation| Gemini
  Gemini -->|Structured response| App
  App -->|Validate citation IDs locally| User
  User -->|Delete / clear controls| App
  App -->|Remove local originals, text, index, memories, key and cache| Deleted[Local data cleared]
```

## Boundaries

- Imported originals, extracted text, local BM25 index, and explicit memory stay on-device unless a user submits a request that selects relevant excerpts/memories.
- User-shared images remain temporary and are included in a Gemini request only after review and explicit confirmation.
- Shared URLs are not fetched/scraped automatically.
- The API key is encrypted locally with Android Keystore-backed AES-GCM and sent in the HTTPS Gemini request header.
- ScreenAgent has no analytics/crash-reporting SDK and no accessibility-driven app-control path in the B module.
- Local deletion cannot undo a previous request sent to Google; provider retention is controlled by Google and the applicable API terms.
