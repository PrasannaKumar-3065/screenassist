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

public final class DocumentShareAdapter extends AndroidAdapter {
    private final DocumentRepository documents;
    private final OutboundAttachmentManager files;
    public DocumentShareAdapter(IntentDispatcher dispatcher, DocumentRepository documents, OutboundAttachmentManager files) {
        super(dispatcher); this.documents = documents; this.files = files;
    }
    @Override public String adapterId() { return "android.document-share"; }
    @Override public Set<String> supportedActionIds() { return new java.util.HashSet<>(java.util.Arrays.asList("share.document", "whatsapp.share_document", "telegram.share_document")); }
    @Override public AdapterValidation validate(p.integrations.api.ActionRequest request, ActionDefinition definition, ExecutionContext context) {
        List<String> ids = strings(request, "document_ids");
        if (ids.isEmpty() || ids.size() > OutboundAttachmentManager.MAX_FILES) return AdapterValidation.rejected("Select one to five documents to share.");
        for (String id : ids) if (documents.getDocument(id) == null) return AdapterValidation.rejected("A selected document is no longer available.");
        return AdapterValidation.accepted();
    }
    @Override public ActionResult execute(ValidatedAction action, ExecutionContext context) {
        try {
            List<OutboundAttachmentManager.StagedAttachment> attachments = files.stage(documents, strings(action.request(), "document_ids"));
            return launch(dispatcher, buildIntent(attachments), "Share selected documents");
        } catch (IOException | IllegalArgumentException e) {
            return ActionResult.of(ActionResult.Status.REJECTED, e.getMessage() == null ? "Selected documents could not be prepared." : e.getMessage());
        }
    }
    public static Intent buildIntent(List<OutboundAttachmentManager.StagedAttachment> attachments) {
        List<Uri> uris = uris(attachments);
        Intent intent = new Intent(uris.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE);
        intent.setType(combinedMime(attachments));
        if (uris.size() == 1) intent.putExtra(Intent.EXTRA_STREAM, uris.get(0));
        else intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, new ArrayList<>(uris));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(clipData(uris, "Selected ScreenAgent documents", intent.getType()));
        return intent;
    }
}
