package p.integrations.adapters.android;

import android.content.Intent;

import p.integrations.api.ActionResult;
import p.integrations.api.ExecutionContext;
import p.integrations.validation.ValidatedAction;

import java.util.Collections;
import java.util.Set;

public final class TextShareAdapter extends AndroidAdapter {
    public TextShareAdapter(IntentDispatcher dispatcher) { super(dispatcher); }
    @Override public String adapterId() { return "android.text-share"; }
    @Override public Set<String> supportedActionIds() { return new java.util.HashSet<>(java.util.Arrays.asList("share.text", "youtube.share_video", "instagram.share_link", "whatsapp.share_text")); }
    @Override public ActionResult execute(ValidatedAction action, ExecutionContext context) {
        String id=action.request().actionId;
        String value;
        try {
            if("youtube.share_video".equals(id)) value=ConsumerLinkBuilder.youtubeVideoUrl(text(action.request(),"video_url"),text(action.request(),"video_id"));
            else if("instagram.share_link".equals(id)) value=ConsumerLinkBuilder.instagramShareUrl(text(action.request(),"url"));
            else value=text(action.request(),"text");
        } catch(IllegalArgumentException e) { return ActionResult.of(ActionResult.Status.REJECTED,e.getMessage()); }
        if (value.trim().isEmpty()) return ActionResult.of(ActionResult.Status.REJECTED, "There is no reviewed text to share.");
        Intent intent = buildIntent(value);
        return launch(dispatcher, intent, "Share reviewed link or text");
    }
    public static Intent buildIntent(String value) { return new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, value); }
}
