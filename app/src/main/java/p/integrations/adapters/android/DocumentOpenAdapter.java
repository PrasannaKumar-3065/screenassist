package p.integrations.adapters.android;

import android.content.Intent;
import android.net.Uri;

import p.documents.DocumentRecord;
import p.documents.DocumentRepository;
import p.integrations.api.ActionResult;
import p.integrations.api.AdapterValidation;
import p.integrations.api.ExecutionContext;
import p.integrations.registry.ActionDefinition;
import p.integrations.sharing.OutboundAttachmentManager;
import p.integrations.validation.ValidatedAction;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public final class DocumentOpenAdapter extends AndroidAdapter {
    private final DocumentRepository documents;
    private final OutboundAttachmentManager files;
    public DocumentOpenAdapter(IntentDispatcher dispatcher, DocumentRepository documents, OutboundAttachmentManager files) {
        super(dispatcher); this.documents = documents; this.files = files;
    }
    @Override public String adapterId() { return "android.document-open"; }
    @Override public Set<String> supportedActionIds() { return Collections.singleton("document.open"); }
    @Override public AdapterValidation validate(p.integrations.api.ActionRequest request, ActionDefinition definition, ExecutionContext context) {
        return documents.getDocument(text(request, "document_id")) == null
                ? AdapterValidation.rejected("This document no longer exists.") : AdapterValidation.accepted();
    }
    @Override public ActionResult execute(ValidatedAction action, ExecutionContext context) {
        try {
            DocumentRecord record = documents.getDocument(text(action.request(), "document_id"));
            if (record == null) return ActionResult.of(ActionResult.Status.REJECTED, "This document no longer exists.");
            List<OutboundAttachmentManager.StagedAttachment> attachments = files.stage(documents, Collections.singletonList(record.id));
            OutboundAttachmentManager.StagedAttachment file = attachments.get(0);
            Intent intent = buildIntent(file);
            return launch(dispatcher, intent, "Open document");
        } catch (IOException | IllegalArgumentException e) {
            return ActionResult.of(ActionResult.Status.REJECTED, e.getMessage() == null ? "The document could not be opened." : e.getMessage());
        }
    }
    public static Intent buildIntent(OutboundAttachmentManager.StagedAttachment file) {
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(file.uri, file.mimeType);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(clipData(Collections.singletonList(file.uri), "ScreenAgent document", file.mimeType));
        return intent;
    }
}
