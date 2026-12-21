# ScreenAgent B privacy policy draft — NOT FOR PUBLICATION

**Owner action required:** replace every bracketed field, confirm the live code and provider terms, and obtain qualified privacy/legal review before publishing or distributing to external beta users.

- Service owner/legal entity: **[OWNER TO SUPPLY]**
- Public privacy policy URL: **[OWNER TO SUPPLY]**
- Privacy contact: **[OWNER TO SUPPLY A MONITORED EMAIL OR OTHER CONTACT]**
- Postal/registered address, if legally required: **[OWNER TO SUPPLY AFTER LEGAL REVIEW]**
- Effective date and jurisdictional contact details: **[OWNER TO SUPPLY AFTER LEGAL REVIEW]**

This draft does not assert a company identity, address, support channel, legal basis, or regulatory compliance.

## Information ScreenAgent handles

ScreenAgent can store documents that a user imports, extracted document text, a local search index, and personal memories that the user explicitly saves. These records are stored in app-private SQLite and files on the device. The database is not separately encrypted at rest. The Gemini API key is encrypted using Android Keystore-backed AES-GCM; this reduces exposure of the stored key but cannot protect a client-side key from a compromised device or determined client inspection.

Chat history is currently held in the visible activity session and is not persisted as a conversation database. Shared content is temporary; staged share files are deleted after processing and abandoned share cache files are pruned on app launch (24-hour age limit and 50 MiB cap). Imported documents and saved memories remain until the user deletes them or clears app data.

## Cloud processing

When a user submits a chat request, ScreenAgent sends the question and locally retrieved document excerpts to Google Gemini over HTTPS. Relevant explicitly saved memories may also be sent if the user has enabled memory use for that conversation. The full document library is not attached to each request. A shared image is sent as image bytes only after the user reviews the share and confirms sending it. The Gemini API key is sent to Google in the request authentication header.

Google receives submitted content and processes it under the user's Google/Gemini API account and the applicable Google terms and data-processing policies. ScreenAgent does not control Google's retention or processing. **[OWNER TO REVIEW CURRENT GOOGLE GEMINI API DATA TERMS AND DISCLOSE THE APPLICABLE TERMS HERE.]**

## User controls

Users can delete individual documents, delete all documents, inspect/edit/delete saved memories, clear all memories, clear the saved API key, clear the visible conversation, or use **Clear all ScreenAgent data** to clear the app's documents, extracted text, index, memories, key, cache and saved settings. Clearing local data cannot retract content already sent to Google Gemini. Android may reclaim app-private data when the app is uninstalled; users should use in-app deletion controls before uninstalling if they want to see an explicit completion result.

The app does not currently provide a reliable export of documents, memories, and settings. Export is a beta limitation.

## Diagnostics and security

The current app does not include analytics or crash-reporting SDKs. Production app source contains no logging calls for document contents, shared text/images, memories, credentials or tokens. Network requests use HTTPS, bounded connection/read timeouts, response limits and cancellation. No client-side BYOK design can fully protect a secret on a device controlled by the user or compromised by another party.

## Children's data, legal requests, and other notices

**[OWNER AND COUNSEL TO SUPPLY REQUIRED AGE, CHILDREN'S DATA, LEGAL REQUEST, CROSS-BORDER PROCESSING, RETENTION, AND DATA-SUBJECT-RIGHTS LANGUAGE FOR THE TARGET MARKETS.]**

This engineering draft is not legal advice and must not be presented as a completed privacy policy or a claim of DPDP, GDPR, Google Play, or other legal compliance.
