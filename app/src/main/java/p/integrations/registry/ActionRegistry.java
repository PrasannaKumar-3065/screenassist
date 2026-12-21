package p.integrations.registry;

import p.integrations.api.ActionCapability;
import p.integrations.policy.ActionRisk;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Immutable registry of action identifiers authored by the application. */
public final class ActionRegistry {
    private final Map<String, ActionDefinition> definitions;

    private ActionRegistry(Map<String, ActionDefinition> definitions) {
        this.definitions = Collections.unmodifiableMap(new LinkedHashMap<>(definitions));
    }

    public ActionDefinition find(String actionId) { return definitions.get(actionId); }
    public Map<String, ActionDefinition> definitions() { return definitions; }

    /** Returns a request-scoped view containing only registered, implemented, currently resolvable actions. */
    public ActionRegistry availableSubset(java.util.Set<String> availableActionIds) {
        Builder subset=builder();
        for(ActionDefinition definition:definitions.values())
            if(definition.capability.availability==ActionCapability.Availability.AVAILABLE
                    &&availableActionIds.contains(definition.capability.actionId))subset.register(definition);
        return subset.build();
    }

    public static Builder builder() { return new Builder(); }

    /** The IE-0 production registry documents capabilities but enables none of them. */
    public static ActionRegistry plannedDefaults() {
        Builder b = builder();
        b.register(planned("email.compose", "Prepare a structured, user-reviewed email compose handoff. Never send email.", ActionRisk.NAVIGATION, "", true,
                fields("to", ArgumentSpec.optionalStringArray(10, ArgumentSpec.Format.EMAIL).withDescription("Recipient email addresses, or omit when not provided."),
                        "cc", ArgumentSpec.optionalStringArray(10, ArgumentSpec.Format.EMAIL).withDescription("CC email addresses, or omit when not provided."),
                        "bcc", ArgumentSpec.optionalStringArray(10, ArgumentSpec.Format.EMAIL).withDescription("BCC email addresses, or omit when not provided."),
                        "subject", optional(300).withDescription("Email subject only; do not include a Subject: prefix."),
                        "body", ArgumentSpec.requiredText(12000).withDescription("Only the message body. Do not include [DRAFT], recipient headers, subject headers, or attachment metadata."),
                        "attachment_requested", ArgumentSpec.optionalBoolean().withDescription("True only if the user requests a document attachment; ScreenAgent will then ask the user to select it."),
                        "attachment_hint", optional(300).withDescription("Requested attachment type/name as a suggestion only; never claim it is already attached."),
                        "document_ids", ArgumentSpec.internalOptionalStringArray(5, ArgumentSpec.Format.UUID))));
        b.register(planned("maps.directions", "Open directions in an approved maps destination", ActionRisk.NAVIGATION, "", true,
                fields("origin", optional(512), "destination", string(512),
                        "travel_mode", optional(32).withPattern("(?i)(driving|walking|bicycling|two-wheeler|transit)"))));
        b.register(planned("maps.search_places", "Search for places in a maps app", ActionRisk.NAVIGATION, "", true,
                fields("query", string(512), "location", optional(512))));
        b.register(planned("browser.open_url", "Open a user-approved web address", ActionRisk.NAVIGATION, "", true,
                fields("url", string(2048).withFormat(ArgumentSpec.Format.HTTPS_URL))));
        b.register(planned("phone.dial", "Open the dialer with a user-reviewed number", ActionRisk.NAVIGATION, "", true,
                fields("phone_number", string(32).withFormat(ArgumentSpec.Format.PHONE_NUMBER))));
        b.register(planned("share.text", "Prepare text for an explicit Android share", ActionRisk.NAVIGATION, "", true,
                fields("text", ArgumentSpec.requiredText(12000))));
        b.register(planned("share.document", "Prepare app-owned documents for explicit sharing", ActionRisk.NAVIGATION, "", true,
                fields("document_ids", ArgumentSpec.requiredStringArray(5, ArgumentSpec.Format.UUID))));
        b.register(planned("youtube.open_video", "Open a validated YouTube video", ActionRisk.NAVIGATION, "", true,
                fields("video_url", ArgumentSpec.optionalString(2048).withFormat(ArgumentSpec.Format.HTTPS_URL).withDescription("A supported https://youtube.com/watch, /shorts, /live, or youtu.be video link; use this OR video_id."),
                        "video_id", ArgumentSpec.optionalString(32).withPattern("[A-Za-z0-9_-]{11}").withDescription("Exactly 11 YouTube video ID characters; use this OR video_url."))));
        b.register(planned("youtube.open_channel", "Open a validated YouTube channel URL or handle", ActionRisk.NAVIGATION, "", true,
                fields("channel_url", ArgumentSpec.optionalString(2048).withFormat(ArgumentSpec.Format.HTTPS_URL).withDescription("A supplied YouTube /@handle, /channel/UC..., /c/... or /user/... URL; use this OR handle."),
                        "handle", ArgumentSpec.optionalString(100).withPattern("@?[A-Za-z0-9._-]{3,30}").withDescription("A user-provided YouTube @handle; use this OR channel_url."))));
        b.register(planned("youtube.search_videos", "Open YouTube search results for a query; ScreenAgent does not retrieve video records", ActionRisk.NAVIGATION, "", true,
                fields("query", ArgumentSpec.requiredString(300).withDescription("Search query to open on YouTube. ScreenAgent does not retrieve video records."))));
        b.register(planned("youtube.share_video", "Share a validated YouTube video link with Android Sharesheet", ActionRisk.NAVIGATION, "", true,
                fields("video_url", ArgumentSpec.optionalString(2048).withFormat(ArgumentSpec.Format.HTTPS_URL).withDescription("A supported YouTube video URL; use this OR video_id."),
                        "video_id", ArgumentSpec.optionalString(32).withPattern("[A-Za-z0-9_-]{11}").withDescription("Exactly 11 YouTube video ID characters; use this OR video_url."))));
        b.register(planned("instagram.open_profile", "Open an Instagram profile by username or validated profile URL", ActionRisk.NAVIGATION, "", true,
                fields("profile_url", ArgumentSpec.optionalString(2048).withFormat(ArgumentSpec.Format.HTTPS_URL).withDescription("A complete https://www.instagram.com/{username}/ profile URL; use this OR username."),
                        "username", ArgumentSpec.optionalString(30).withPattern("[A-Za-z0-9._]{1,30}").withDescription("An Instagram profile username without @; use this OR profile_url."))));
        b.register(planned("instagram.open_content", "Open a user-provided public Instagram post or Reel URL", ActionRisk.NAVIGATION, "", true,
                fields("url", ArgumentSpec.requiredString(2048).withFormat(ArgumentSpec.Format.HTTPS_URL).withDescription("A user-provided public Instagram post /p/{code}/ or Reel /reel/{code}/ URL."))));
        b.register(planned("instagram.share_link", "Share a validated Instagram profile, post or Reel URL", ActionRisk.NAVIGATION, "", true,
                fields("url", ArgumentSpec.requiredString(2048).withFormat(ArgumentSpec.Format.HTTPS_URL).withDescription("A user-provided Instagram profile, public post, or Reel URL to share."))));
        b.register(planned("whatsapp.open_chat", "Open a WhatsApp click-to-chat link for an international phone number", ActionRisk.NAVIGATION, "", true,
                fields("phone_number", ArgumentSpec.requiredString(32).withPattern("\\+[1-9][0-9 ()-]{5,24}").withDescription("Full international phone number beginning with +, for example +14155550123. Do not infer or invent a recipient."))));
        b.register(planned("whatsapp.prepare_message", "Prepare a message in a WhatsApp chat for the user to review and send", ActionRisk.NAVIGATION, "", true,
                fields("phone_number", ArgumentSpec.requiredString(32).withPattern("\\+[1-9][0-9 ()-]{5,24}").withDescription("Full international phone number beginning with +; do not infer or invent a recipient."),
                        "message", ArgumentSpec.requiredText(4000).withDescription("A message draft only. The user reviews and sends it in WhatsApp."))));
        b.register(planned("whatsapp.share_text", "Offer reviewed text to Android Sharesheet for WhatsApp or another app", ActionRisk.NAVIGATION, "", true,
                fields("text", ArgumentSpec.requiredText(12000).withDescription("Exact reviewed text to offer to the user-controlled Android Sharesheet."))));
        b.register(planned("whatsapp.share_document", "Offer selected app-owned documents to Android Sharesheet", ActionRisk.NAVIGATION, "", true,
                fields("document_ids", ArgumentSpec.requiredStringArray(5, ArgumentSpec.Format.UUID).withDescription("IDs of user-selected library documents only. ScreenAgent validates each ID and shows filenames before sharing."))));
        b.register(planned("telegram.open_link", "Open a validated public Telegram username or message link", ActionRisk.NAVIGATION, "", true,
                fields("url", ArgumentSpec.requiredString(2048).withFormat(ArgumentSpec.Format.HTTPS_URL).withDescription("A public t.me username or public message link. Do not invent private IDs or invite links."))));
        b.register(planned("telegram.open_chat", "Open a Telegram public username or channel", ActionRisk.NAVIGATION, "", true,
                fields("username", ArgumentSpec.requiredString(32).withPattern("[A-Za-z][A-Za-z0-9_]{4,31}").withDescription("A user-provided public Telegram username, without @. Do not invent a username."))));
        b.register(planned("telegram.prepare_share", "Prepare a URL and editable text for a user-selected Telegram destination", ActionRisk.NAVIGATION, "", true,
                fields("url", ArgumentSpec.requiredString(2048).withFormat(ArgumentSpec.Format.HTTPS_URL).withDescription("HTTPS URL to include in the Telegram share draft."),
                        "text", ArgumentSpec.optionalString(4000).withDescription("Optional editable draft text; the user chooses a destination and sends it manually."))));
        b.register(planned("telegram.share_document", "Offer selected app-owned documents to Android Sharesheet", ActionRisk.NAVIGATION, "", true,
                fields("document_ids", ArgumentSpec.requiredStringArray(5, ArgumentSpec.Format.UUID).withDescription("IDs of user-selected library documents only. ScreenAgent validates each ID and shows filenames before sharing."))));
        b.register(planned("document.open", "Open an app-owned document detail view", ActionRisk.NAVIGATION, "", true,
                fields("document_id", string(36).withFormat(ArgumentSpec.Format.UUID))));
        b.register(planned("calendar.create_event", "Prepare a calendar event for user review", ActionRisk.EXTERNAL_WRITE,
                "calendar.events.write", true, fields("title", string(300), "start", string(64), "end", string(64), "location", optional(512))));
        b.register(planned("gmail.create_draft", "Prepare an email draft using an authorized provider", ActionRisk.EXTERNAL_WRITE,
                "gmail.compose", true, fields("to", string(320), "subject", string(300), "body", string(12000))));
        b.register(planned("gmail.search_messages", "Search messages with an authorized provider", ActionRisk.EXTERNAL_READ,
                "gmail.readonly", false, fields("query", string(1000))));
        b.register(planned("gmail.send_message", "Send a user-reviewed message through an authorized provider", ActionRisk.EXTERNAL_WRITE,
                "gmail.send", true, fields("to", string(320), "subject", string(300), "body", string(12000))));
        b.register(planned("device.launch_app", "Launch an installed application by its ScreenAgent catalogue ID after explicit review", ActionRisk.NAVIGATION, "", true,
                fields("application_id", ArgumentSpec.requiredString(80).withPattern("[a-z][a-z0-9]*(?:[.-][a-z0-9]+)*").withDescription("A stable application ID from ScreenAgent ApplicationCatalog, for example youtube, google.gmail, google.maps, or instagram. Never supply a package name."))));
        b.register(planned("device.open_recents", "Open Android Recent Apps after explicit review", ActionRisk.NAVIGATION, "", true, fields()));
        b.register(planned("device.switch_app", "Switch to an existing task through Android Recent Apps using a ScreenAgent catalogue ID", ActionRisk.NAVIGATION, "", true,
                fields("application_id", ArgumentSpec.requiredString(80).withPattern("[a-z][a-z0-9]*(?:[.-][a-z0-9]+)*").withDescription("A stable application ID from ScreenAgent ApplicationCatalog. Never supply a package name."))));
        b.register(planned("device.home", "Return to the Android Home screen after explicit review", ActionRisk.NAVIGATION, "", true, fields()));
        b.register(planned("device.back", "Use Android Back after explicit review", ActionRisk.NAVIGATION, "", true, fields()));
        b.register(planned("device.current_app", "Identify the current foreground application by package metadata only", ActionRisk.NAVIGATION, "", true, fields()));
        return b.build();
    }

    /** Android IE-1 registry: only capabilities with concrete intent adapters are executable. */
    public static ActionRegistry androidIntentDefaults() {
        ActionRegistry planned = plannedDefaults();
        Builder b = builder();
        for (ActionDefinition definition : planned.definitions().values()) {
            ActionCapability old = definition.capability;
            boolean implemented = implementedAndroidAction(old.actionId);
            ActionCapability capability = new ActionCapability(old.actionId, old.description, old.risk,
                    implemented ? ActionCapability.Availability.AVAILABLE : ActionCapability.Availability.PLANNED,
                    old.authorizationScope, old.confirmationRequired);
            b.register(new ActionDefinition(capability, definition.arguments, definition.allowSourceReferences));
        }
        return b.build();
    }

    /** Automation-only request registry. Screen observation is not available to the Standard edition. */
    public static ActionRegistry automationTaskDefaults() {
        ActionRegistry available=androidIntentDefaults();Builder b=builder();
        for(String id:java.util.Arrays.asList("device.launch_app","device.open_recents","device.switch_app","device.home","device.back","device.current_app")){
            ActionDefinition definition=available.find(id);if(definition!=null)b.register(definition);
        }
        b.register(new ActionDefinition(new ActionCapability("screen.inspect",
                "Obtain one fresh bounded, redacted observation of the current foreground application after explicit per-task and per-app user consent. No UI interaction is available.",
                ActionRisk.EXTERNAL_READ,ActionCapability.Availability.AVAILABLE,"",false),Collections.emptyMap(),false));
        return b.build();
    }

    private static boolean implementedAndroidAction(String id) {
        switch (id) {
            case "email.compose": case "maps.directions": case "maps.search_places": case "browser.open_url": case "phone.dial":
            case "share.text": case "share.document": case "document.open":
            case "youtube.open_video": case "youtube.open_channel": case "youtube.search_videos": case "youtube.share_video":
            case "instagram.open_profile": case "instagram.open_content": case "instagram.share_link":
            case "whatsapp.open_chat": case "whatsapp.prepare_message": case "whatsapp.share_text": case "whatsapp.share_document":
            case "telegram.open_link": case "telegram.open_chat": case "telegram.prepare_share": case "telegram.share_document":
            case "device.launch_app": case "device.open_recents": case "device.switch_app":
            case "device.home": case "device.back": case "device.current_app":
                return true;
            default: return false;
        }
    }

    private static ActionDefinition planned(String id, String description, ActionRisk risk, String scope,
                                            boolean confirmation, Map<String, ArgumentSpec> args) {
        return new ActionDefinition(new ActionCapability(id, description, risk,
                ActionCapability.Availability.PLANNED, scope, confirmation), args, true);
    }

    private static ArgumentSpec string(int max) { return ArgumentSpec.requiredString(max); }
    private static ArgumentSpec optional(int max) { return ArgumentSpec.optionalString(max); }
    private static Map<String, ArgumentSpec> fields(Object... keyValue) {
        LinkedHashMap<String, ArgumentSpec> result = new LinkedHashMap<>();
        for (int i = 0; i < keyValue.length; i += 2) result.put((String) keyValue[i], (ArgumentSpec) keyValue[i + 1]);
        return result;
    }

    public static final class Builder {
        private final Map<String, ActionDefinition> definitions = new LinkedHashMap<>();
        private boolean built;

        public Builder register(ActionDefinition definition) {
            if (built) throw new IllegalStateException("Registry builder is already frozen.");
            Objects.requireNonNull(definition, "definition");
            String id = definition.capability.actionId;
            if (!id.matches("[a-z][a-z0-9]*(?:\\.[a-z0-9_]+)+"))
                throw new IllegalArgumentException("Action ID must use the stable lower-case namespace format.");
            if (definitions.putIfAbsent(id, definition) != null)
                throw new IllegalArgumentException("Action ID is already registered: " + id);
            return this;
        }

        public ActionRegistry build() {
            if (built) throw new IllegalStateException("Registry builder is already frozen.");
            built = true;
            return new ActionRegistry(definitions);
        }
    }
}
