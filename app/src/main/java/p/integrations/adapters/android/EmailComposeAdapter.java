package p.integrations.adapters.android;

import android.content.Intent;
import android.net.Uri;

import p.documents.DocumentRepository;
import p.integrations.api.ActionResult;
import p.integrations.api.AdapterValidation;
import p.integrations.api.ExecutionContext;
import p.integrations.registry.ActionDefinition;
import p.integrations.sharing.OutboundAttachmentManager;
import p.integrations.validation.ValidatedAction;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public final class EmailComposeAdapter extends AndroidAdapter {
    private final DocumentRepository documents;
    private final OutboundAttachmentManager files;
    public EmailComposeAdapter(IntentDispatcher dispatcher, DocumentRepository documents, OutboundAttachmentManager files) {
        super(dispatcher); this.documents = documents; this.files = files;
    }
    @Override public String adapterId() { return "android.email-compose"; }
    @Override public Set<String> supportedActionIds() { return Collections.singleton("email.compose"); }
    @Override public AdapterValidation validate(p.integrations.api.ActionRequest request, ActionDefinition definition, ExecutionContext context) {
        List<String> ids = strings(request, "document_ids");
        if (ids.size() > OutboundAttachmentManager.MAX_FILES) return AdapterValidation.rejected("Choose no more than five attachments.");
        for (String id : ids) if (documents.getDocument(id) == null) return AdapterValidation.rejected("A selected attachment is no longer available.");
        return AdapterValidation.accepted();
    }
    @Override public ActionResult execute(ValidatedAction action, ExecutionContext context) {
        try {
            List<String> ids = strings(action.request(), "document_ids");
            List<OutboundAttachmentManager.StagedAttachment> attachments = ids.isEmpty() ? Collections.emptyList() : files.stage(documents, ids);
            Intent intent = buildIntent(action.request(), attachments);
            return attachments.isEmpty() ? launchDirect(dispatcher, intent, "Open email app")
                    : launch(dispatcher, intent, "Open email app");
        } catch (IOException | IllegalArgumentException e) {
            return ActionResult.of(ActionResult.Status.REJECTED, e.getMessage() == null ? "Selected attachments could not be prepared." : e.getMessage());
        }
    }

    public static Intent buildIntent(p.integrations.api.ActionRequest request,
                                     List<OutboundAttachmentManager.StagedAttachment> attachments) {
        if (attachments == null || attachments.isEmpty()) {
            Intent compose = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"));
            return emailExtras(compose, request);
        }
        List<Uri> uris = uris(attachments);
        Intent compose = new Intent(uris.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE);
        // Keep a concrete MIME for homogeneous attachments. On RMX3771 Gmail does
        // not resolve ACTION_SEND with */*, so use the generic binary type only for
        // mixed attachments where no single concrete MIME accurately describes all files.
        compose.setType(emailAttachmentMime(attachments));
        emailExtras(compose, request);
        if (uris.size() == 1) compose.putExtra(Intent.EXTRA_STREAM, uris.get(0));
        else compose.putParcelableArrayListExtra(Intent.EXTRA_STREAM, new ArrayList<>(uris));
        compose.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        compose.setClipData(clipData(uris, "Selected email attachments", compose.getType()));
        return compose;
    }

    private static String emailAttachmentMime(List<OutboundAttachmentManager.StagedAttachment> attachments) {
        String first = attachments.get(0).mimeType;
        for (OutboundAttachmentManager.StagedAttachment attachment : attachments)
            if (!first.equals(attachment.mimeType)) return "application/octet-stream";
        return first;
    }
}
