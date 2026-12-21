# Integration Engine IE-1.2 — Gemini function proposals

## Request and continuation protocol

The existing `GeminiClient` GenerateContent endpoint now sends the implemented action declarations derived from `ActionRegistry.androidIntentDefaults()` and uses `toolConfig.functionCallingConfig.mode = AUTO`. The configured `gemini-3.8-flash` model lists function calling as supported. The implementation uses GenerateContent REST `functionDeclarations`, model `functionCall` parts, and a user `functionResponse` part. The complete model `content` object is returned in the next request, retaining each part and any opaque `thoughtSignature` metadata. No function-call prose parser is used.

Gemini's GenerateContent function-call request omits the existing JSON MIME constraint; the prompt still asks the final grounded response to use the app's validated JSON schema. Malformed final output is handled by the existing strict `GroundedAnswer` parser. Request bytes, calls per turn, and function-result bytes are bounded. A second model-proposed action after a continuation is refused and must be reviewed as a new proposal; the app does not automatically execute a tool loop.

## Proposal lifecycle

Gemini calls are untrusted proposals. ScreenAgent rejects unknown/unavailable actions, hidden application-only fields, missing/unknown arguments, and invalid values through the action registry and validator. The user sees the normalized proposal in the Android review UI, can cancel, and must affirm the exact normalized request. Edits produce a new validated request; confirmation is minted only after that review and is one-use. Queued proposals are reviewed and dispatched sequentially. Cancelling the active chat request prevents a pending handoff from executing.

`HANDED_OFF` is reported as an app handoff only. Opening an email app does not mean the message was sent; no email is sent by ScreenAgent.

## Email fields and attachments

Gemini's `email.compose` declaration includes To, CC, BCC, subject, body, `attachment_requested`, and an informational `attachment_hint`. The app-only `document_ids` field is hidden from the model schema and model responses containing it are rejected. When an attachment is requested, the user selects documents through the existing picker; the app resolves those IDs through `DocumentRepository`, shows names/sizes in the final review, stages files through the existing FileProvider flow, and hands off to an Android email compose app. No document is selected or attached automatically.

## Verification

Unit tests cover registry-only declarations, available/planned filtering, AUTO request shape, native function-call parsing, call IDs, preservation of thought signatures and other returned part metadata, exact GenerateContent continuation request structure, hidden document ID rejection, and safe action-continuation citation behavior. Existing IE-0/IE-1, RAG, memory, share, and document tests remain in the full suite.

Manual RMX3771 checks still require a person to review and confirm the action: ask for a résumé-based email draft, edit fields, manually select the résumé, confirm opening the email app, and inspect its fields/attachment without sending. Also ask an ordinary RAG question and inspect its citation. Do not use automated taps or shell-launched external actions for those confirmations.

## Limits

- Gemini may choose not to call a function in AUTO mode, or may propose an invalid call; invalid proposals fail closed.
- A follow-on tool proposal from the continuation is not automatically executed. It is reported as an error requiring a fresh user request/review.
- Android chooser/compose behavior depends on installed apps and what fields each receiving app honors.
