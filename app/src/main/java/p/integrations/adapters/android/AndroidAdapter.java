package p.integrations.adapters.android;

import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;

import p.integrations.api.ActionRequest;
import p.integrations.api.ActionResult;
import p.integrations.api.AdapterValidation;
import p.integrations.api.ExecutionContext;
import p.integrations.api.IntegrationAdapter;
import p.integrations.registry.ActionDefinition;
import p.integrations.validation.ValidatedAction;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

abstract class AndroidAdapter implements IntegrationAdapter {
    final IntentDispatcher dispatcher;
    AndroidAdapter(IntentDispatcher dispatcher) { this.dispatcher = dispatcher; }

    @Override public AdapterValidation validate(ActionRequest request, ActionDefinition definition, ExecutionContext context) {
        return AdapterValidation.accepted();
    }

    static String text(ActionRequest request, String key) {
        Object value = request.arguments.get(key); return value instanceof String ? (String) value : "";
    }
    @SuppressWarnings("unchecked") static List<String> strings(ActionRequest request, String key) {
        Object value = request.arguments.get(key); return value instanceof List<?> ? (List<String>) value : Collections.emptyList();
    }
    static Intent emailExtras(Intent intent, ActionRequest request) {
        putRecipients(intent, Intent.EXTRA_EMAIL, strings(request, "to"));
        putRecipients(intent, Intent.EXTRA_CC, strings(request, "cc"));
        putRecipients(intent, Intent.EXTRA_BCC, strings(request, "bcc"));
        intent.putExtra(Intent.EXTRA_SUBJECT, text(request, "subject"));
        intent.putExtra(Intent.EXTRA_TEXT, text(request, "body"));
        return intent;
    }
    private static void putRecipients(Intent intent, String key, List<String> values) {
        if (!values.isEmpty()) intent.putExtra(key, values.toArray(new String[0]));
    }
    static ClipData clipData(List<Uri> uris, String label, String mime) {
        if (uris.isEmpty()) return null;
        ClipData clip = ClipData.newRawUri(label, uris.get(0));
        for (int i = 1; i < uris.size(); i++) clip.addItem(new ClipData.Item(uris.get(i)));
        return clip;
    }
    static List<Uri> uris(List<p.integrations.sharing.OutboundAttachmentManager.StagedAttachment> attachments) {
        ArrayList<Uri> result = new ArrayList<>();
        for (p.integrations.sharing.OutboundAttachmentManager.StagedAttachment item : attachments) result.add(item.uri);
        return result;
    }
    static String combinedMime(List<p.integrations.sharing.OutboundAttachmentManager.StagedAttachment> files) {
        if (files.size() == 1) return files.get(0).mimeType;
        String mime = files.get(0).mimeType;
        for (p.integrations.sharing.OutboundAttachmentManager.StagedAttachment item : files)
            if (!mime.equals(item.mimeType)) return "*/*";
        if (mime.startsWith("text/")) return "text/*";
        return mime;
    }
    static ActionResult launch(IntentDispatcher dispatcher, Intent intent, String title) {
        return dispatcher.dispatch(intent, title);
    }
    static ActionResult launchDirect(IntentDispatcher dispatcher, Intent intent, String title) {
        return dispatcher.dispatch(intent, title, false);
    }
}
