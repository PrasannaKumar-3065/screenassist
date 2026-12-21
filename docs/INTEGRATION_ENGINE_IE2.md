# Integration Engine IE-2 — Application capability catalogue

## Architecture

`ApplicationCatalog` contains descriptive app metadata: stable IDs, display names, known package IDs, mechanisms, URI patterns, limitations, and references to action IDs. It does not contain schemas or executable adapters. `ActionRegistry` remains authoritative for schemas, risk, authorization scopes, confirmations, and implemented/planned state. `ActionRegistry.availableSubset()` supplies a request-scoped registry containing only registered implemented actions that Android currently resolves. Gemini declarations continue to be generated from ActionRegistry; model output cannot introduce packages, URLs, intents, or filesystem paths.

`AndroidApplicationDiscovery` checks only known packages and narrowly scoped intent signatures. It never enumerates installed apps. A package visibility/security failure returns UNKNOWN rather than a guess. Compatible handlers are left to Android's existing chooser/intent behavior.

## Initial inventory and mechanisms

The catalogue includes Android Sharing, Browser, Phone, Google Maps, Gmail, Google Calendar, Google Drive, YouTube, Instagram, WhatsApp, Telegram, Swiggy and Zomato.

| Application | Capability | Status/evidence | Authorization or limitation |
| --- | --- | --- | --- |
| Android Sharing | `share.text`, `share.document`, `document.open` | IMPLEMENTED; connected contract tests | Android chooser/viewer controls handoff; completion is unknown |
| Browser | `browser.open_url` | IMPLEMENTED; connected contract tests | HTTPS only; Android resolves compatible browsers |
| Phone | `phone.dial` | TESTED; earlier RMX3771 dialer handoff verified | Opens dialer only; never places a call |
| Google Maps | `maps.directions`, `maps.search_places` | IMPLEMENTED; connected URI/argument tests | Browser may open the Maps URL; route/results are not verified |
| Gmail | `email.compose` | TESTED; connected Gmail-compatible intent test and prior device review | Generic Android email compose, not Gmail API; compose only |
| Gmail services | `gmail.create_draft`, `gmail.search_messages`, `gmail.send_message` | PLANNED | ActionRegistry records scopes; no OAuth/API adapter |
| Google Calendar | `calendar.create_event` | PLANNED | Requires `calendar.events.write`; no event adapter |
| Google Drive | None | No app-specific action | May appear as user-selected SAF provider; no Drive API integration |
| YouTube | None | No app-specific action | Documented APIs are specific (IFrame playback/live stream), not general app control |
| Instagram | None | No app-specific action | Official APIs require eligible accounts, OAuth permissions and review |
| WhatsApp | None | No app-specific action | Official `wa.me` can open a chat with prefilled text; ScreenAgent does not send it |
| Telegram | None | No app-specific action | `t.me/share/url` opens Telegram's user destination flow; no adapter |
| Swiggy | None | No app-specific action | Builders Club API/MCP access requires onboarding; no transaction/MCP integration here |
| Zomato | None | No app-specific action | No supported public integration was verified for this implementation |

`TESTED` is reserved for capabilities with device or connected behavior evidence; compilation alone is not evidence. App installation and capability support are displayed separately.

## Discovery and manifest

The manifest adds only known package names and intent signatures for HTTPS view, dial, mailto, text share, PDF share and PDF view. It adds no runtime permission and no `QUERY_ALL_PACKAGES`. Package visibility can still yield UNKNOWN. The integration screen renders installation state, capability status, authorization requirements, mechanisms and limitations; apps without a linked action explicitly show that no app-specific ScreenAgent action is implemented.

## Integration research (reviewed 2026-12-18)

- Android documents `ACTION_VIEW`, `ACTION_DIAL`, Calendar `ACTION_INSERT` and `ACTION_SEND`; existing adapters remain narrow and user-confirmed. [Sending the user to another app](https://developer.android.com/training/basics/intents/sending), [intent filters](https://developer.android.com/guide/components/intents-filters.html).
- Android 11+ supports scoped package visibility using known packages and intent signatures. [Package visibility guidance](https://developer.android.com/training/package-visibility/declaring).
- The Storage Access Framework exposes user-selected files from installed document providers; this does not provide Drive-specific API access. [SAF documentation](https://developer.android.com/training/data-storage/shared/documents-files).
- Drive REST access requires OAuth scopes; the legacy Google Drive Android API is deprecated. [Drive authorization](https://developers.google.com/workspace/drive/api/guides/api-specific-auth), [Drive overview](https://developers.google.com/workspace/drive/api/guides/about-sdk).
- YouTube documents the IFrame Player API and a specific Mobile Live intent, not general app search/control. [YouTube Android integrations](https://developers.google.com/youtube/android).
- Instagram business/messaging APIs have account, OAuth permission and policy requirements. [Meta messaging documentation](https://developers.facebook.com/docs/messenger-platform/send-messages/).
- WhatsApp documents `wa.me` click-to-chat links with optional prefilled text. [WhatsApp click to chat](https://faq.whatsapp.com/5913398998672934/).
- Telegram documents `t.me/share/url`, which prompts a user to choose a destination. [Telegram sharing button](https://core.telegram.org/widgets/share).
- Swiggy advertises partner Builders Club API/MCP access; it is deferred here. [Swiggy Builders Club](https://mcp.swiggy.com/builders/).
- No official Zomato integration documentation was verified in this review; this is not a claim that private or partner APIs do not exist.

## Validation

Unit tests cover catalogue JSON round-trip, the initial inventory, duplicate app/capability rejection, tested-status evidence validation and filtered ActionRegistry views. Android instrumentation covers the catalogue screen, targeted discovery and absence of `QUERY_ALL_PACKAGES`. Existing intent, Gmail, Phone, Maps, confirmation and coordinator tests remain in the suite.
