package p.integrations.adapters.android;

import android.content.Intent;
import android.net.Uri;

import p.integrations.api.ActionRequest;
import p.integrations.api.ActionResult;
import p.integrations.api.AdapterValidation;
import p.integrations.api.ExecutionContext;
import p.integrations.registry.ActionDefinition;
import p.integrations.validation.ValidatedAction;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Builds only reviewed public HTTPS destinations for consumer apps. */
public final class ConsumerAppAdapter extends AndroidAdapter {
    private static final Set<String> IDS = new HashSet<>(Arrays.asList(
            "youtube.open_video", "youtube.open_channel", "youtube.search_videos",
            "instagram.open_profile", "instagram.open_content",
            "whatsapp.open_chat", "whatsapp.prepare_message",
            "telegram.open_link", "telegram.open_chat", "telegram.prepare_share"));
    public ConsumerAppAdapter(IntentDispatcher dispatcher) { super(dispatcher); }
    @Override public String adapterId() { return "consumer.https-handoff"; }
    @Override public Set<String> supportedActionIds() { return java.util.Collections.unmodifiableSet(IDS); }

    @Override public AdapterValidation validate(ActionRequest request, ActionDefinition definition, ExecutionContext context) {
        try { buildUrl(request); return AdapterValidation.accepted(); }
        catch (IllegalArgumentException e) { return AdapterValidation.rejected(e.getMessage()); }
    }

    @Override public ActionResult execute(ValidatedAction action, ExecutionContext context) {
        try {
            String destination = buildUrl(action.request());
            Intent intent = buildIntent(destination);
            return launchDirect(dispatcher, intent, chooserTitle(action.request().actionId));
        } catch (IllegalArgumentException e) {
            return ActionResult.of(ActionResult.Status.REJECTED, e.getMessage());
        }
    }

    public static Intent buildIntent(String url) { return new Intent(Intent.ACTION_VIEW, Uri.parse(ConsumerLinkBuilder.validatedHttps(url))); }

    public static String buildUrl(ActionRequest request) {
        String id = request.actionId;
        switch (id) {
            case "youtube.open_video": return ConsumerLinkBuilder.youtubeVideoUrl(text(request,"video_url"), text(request,"video_id"));
            case "youtube.open_channel": return ConsumerLinkBuilder.youtubeChannelUrl(text(request,"channel_url"), text(request,"handle"));
            case "youtube.search_videos": return ConsumerLinkBuilder.youtubeSearchUrl(text(request,"query"));
            case "instagram.open_profile": return ConsumerLinkBuilder.instagramProfileUrl(text(request,"profile_url"), text(request,"username"));
            case "instagram.open_content": return ConsumerLinkBuilder.instagramContentUrl(text(request,"url"));
            case "whatsapp.open_chat": return ConsumerLinkBuilder.whatsappUrl(text(request,"phone_number"), null);
            case "whatsapp.prepare_message": return ConsumerLinkBuilder.whatsappUrl(text(request,"phone_number"), text(request,"message"));
            case "telegram.open_link": return ConsumerLinkBuilder.telegramPublicLink(text(request,"url"));
            case "telegram.open_chat": return ConsumerLinkBuilder.telegramUsernameUrl(text(request,"username"));
            case "telegram.prepare_share": return ConsumerLinkBuilder.telegramShareUrl(text(request,"url"), text(request,"text"));
            default: throw new IllegalArgumentException("This consumer-app action is not supported.");
        }
    }

    private static String chooserTitle(String actionId) {
        if (actionId.startsWith("youtube.")) return "Open YouTube link";
        if (actionId.startsWith("instagram.")) return "Open Instagram link";
        if (actionId.startsWith("whatsapp.")) return "Open WhatsApp link";
        if ("telegram.prepare_share".equals(actionId)) return "Prepare Telegram share";
        return "Open Telegram link";
    }
}
