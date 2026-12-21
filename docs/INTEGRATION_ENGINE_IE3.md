# Integration Engine IE-3 — Consumer app handoffs

## Scope and architecture

IE-3 adds user-confirmed Android handoffs for YouTube, Instagram, WhatsApp, and Telegram. It uses the existing native Gemini function-call flow and the IE-2 catalogue. `ActionRegistry` owns the executable schemas, validation policy, and availability; `ApplicationCatalog` records descriptive app, mechanism, argument-summary, status, and limitation metadata. Request-scoped Gemini declarations contain only actions that the registry marks available and Android currently resolves.

`ConsumerAppAdapter` constructs only app-authored HTTPS `ACTION_VIEW` destinations. `ConsumerLinkBuilder` validates hosts, path shapes, IDs, phone numbers, and message bounds before building URLs. `TextShareAdapter` and `DocumentShareAdapter` are reused for link/text and document sharing. The latter keeps the existing `OutboundAttachmentManager`, private staging, FileProvider, ClipData, and temporary read grant path. No package name, arbitrary Intent, filesystem path, internal app URI, OAuth token, or provider credential is accepted from Gemini.

All action proposals go through the existing preview, explicit confirmation, coordinator and single-use confirmation policy. Back/Cancel dismisses without dispatch. `HANDED_OFF` means Android received a handoff only; it does not mean playback, search, delivery, publishing, or sending completed. No action sends a message or publishes content automatically.

## Implemented capabilities

| App | Action IDs | Mechanism and constraints |
| --- | --- | --- |
| YouTube | `youtube.open_video`, `youtube.open_channel`, `youtube.search_videos`, `youtube.share_video` | HTTPS `ACTION_VIEW` for supplied video/channel routes and an encoded `youtube.com/results?search_query=` URL; shared video links use Android Sharesheet. Video IDs must be 11 URL-safe characters. Channel routes are limited to `/@handle`, `/channel/UC…`, `/c/...`, and `/user/...`. Search opens a search page; ScreenAgent does not fetch or claim to have retrieved video records. |
| Instagram | `instagram.open_profile`, `instagram.open_content`, `instagram.share_link` | HTTPS `ACTION_VIEW` for a profile or a user-supplied `/p/{code}/` or `/reel/{code}/` route; link sharing uses Android Sharesheet. No internal Instagram URI or feed/Reels navigation is used. A successful launch does not imply the content is public or viewable. |
| WhatsApp | `whatsapp.open_chat`, `whatsapp.prepare_message`, `whatsapp.share_text`, `whatsapp.share_document` | Official `https://wa.me/` links; international numbers are required and normalized to digits. Prepared text is URL-encoded and shown in the review UI; the user must review and press Send in WhatsApp. Text and selected documents use the existing Android Sharesheet/FileProvider flow. |
| Telegram | `telegram.open_link`, `telegram.open_chat`, `telegram.prepare_share`, `telegram.share_document` | Public username and numeric public-message paths on HTTPS `t.me`; invite hashes and private numeric IDs are rejected. Prepared link/text uses the official `https://t.me/share/url` form, which leaves destination selection and sending to Telegram/the user. Documents use the existing Android Sharesheet/FileProvider flow. |

Only actions implemented by adapters are executable. All new IE-3 actions are navigation risk and require confirmation. Resolver availability is dynamic: HTTPS destinations can fall back to a browser; WhatsApp/Telegram/Instagram/YouTube Sharesheet actions require the known consumer package to be installed and a matching Android share handler. No app is forced as the sole handler.

## Unsupported behavior

- YouTube Data API search-result retrieval, video playback status, account operations, subscriptions, likes, comments, or publishing.
- Instagram private-content access, Reels/feed navigation, scraping, messaging APIs, likes, follows, comments, posting, or Meta OAuth.
- WhatsApp sending, contact discovery, business API, account access, or message status.
- Telegram private channel IDs, invitation hashes, account/API login, sending, group administration, bots, or message status.
- Universal UI automation, accessibility control, background observation, screen capture, hidden intents, MCP, API credentials, and external writes.

## Android resolution and data handling

The manifest reuses IE-2's existing narrowly scoped `<queries>` for known consumer packages, HTTPS viewing, and text/PDF sharing; IE-3 adds no permission or package-enumeration permission. URLs are launched using implicit `ACTION_VIEW`, with no forced package, so Android may choose the installed app, a browser, or its resolver. Text and video/profile links are offered through `ACTION_SEND` and Android's Sharesheet. Documents are resolved from the private document repository, staged into the existing private cache, and shared read-only using the existing FileProvider URI grants. No document or personal memory is uploaded by these handoffs.

Package visibility may return an unknown/not-installed state; app installation and a particular URL's ability to open are not guarantees of content access. `ACTION_VIEW` may resolve to a browser fallback. App behavior can vary by account state, region, installed app version, and link association settings.

## Research references

- YouTube documents copying and sharing video and channel URLs from Android: [YouTube Help — share videos and channels](https://support.google.com/youtube/answer/57741?co=GENIE.Platform%3DAndroid&hl=en).
- WhatsApp documents the `wa.me/<international-number>` click-to-chat URL and URL-encoded prefilled text: [WhatsApp Help — click to chat](https://faq.whatsapp.com/5913398998672934/).
- Telegram documents HTTPS `t.me` public and message links, and the `t.me/share/url` form whose destination is selected by the user: [Telegram deep links](https://core.telegram.org/api/links), [Telegram sharing widget](https://core.telegram.org/widgets/share).
- Instagram provides user-facing “Copy link” sharing for profile cards and posts, with availability/privacy caveats: [Instagram Help — profile cards](https://help.instagram.com/2599848706833869), [Instagram Help — post and video links](https://help.instagram.com/372819389498306). The code supports only the canonical profile/post/Reel URL shapes; it does not depend on a private API or undocumented app URI. Instagram may change link routing or require login.

## Verification

Automated JVM tests cover URL parsing/building, encoding, wrong hosts/schemes, malformed or unsupported routes, exact registry membership, confirmation requirements, Gemini declaration filtering, and schema validation. Connected tests cover implicit intent construction/resolution when available, catalog/discovery behavior, Sharesheet payloads, and reuse of read-only FileProvider grants. Device-specific open/chooser behavior must be recorded from actual RMX3771 handoffs; test construction or Android resolver queries alone do not count as manual user-flow verification.
