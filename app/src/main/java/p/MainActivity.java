package p;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.io.InputStream;
import java.util.List;

import p.documents.DocumentException;
import p.documents.DocumentRecord;
import p.documents.DocumentRepository;
import p.documents.DocumentStatus;
import p.documents.DuplicateContentException;
import p.documents.LocalSearchIndex;
import p.documents.Passage;
import p.ai.RagService;
import p.ai.GroundedAnswer;
import p.ai.CancellationToken;
import p.ai.GeminiClient;
import p.ai.LlmClient;
import p.security.SecretStore;

public final class MainActivity extends Activity {
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final SecretStore secretStore = new SecretStore();
    private DocumentRepository documents;
    private LinearLayout content;
    private TextView conversation;
    private EditText message;
    private boolean askDocuments=true;
    private LocalSearchIndex searchIndex;
    private volatile CancellationToken activeRequest;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setTitle("ScreenAgent B");
        documents = new DocumentRepository(this);
        searchIndex = new LocalSearchIndex(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(16, 16, 16, 16);

        TextView title = new TextView(this);
        title.setText("ScreenAgent B");
        title.setTextSize(24);
        root.addView(title);

        LinearLayout navigation = new LinearLayout(this);
        for (String destination : new String[]{"Chat", "Documents", "Memory", "Shared", "Settings"}) {
            Button button = new Button(this);
            button.setText(destination);
            button.setOnClickListener(v -> show(destination));
            navigation.addView(button, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        root.addView(navigation);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        ScrollView contentScroll = new ScrollView(this);
        contentScroll.setFillViewport(true);
        contentScroll.addView(content);
        root.addView(contentScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        show("Chat");
    }

    private void show(String destination) {
        content.removeAllViews();
        if (destination.equals("Chat")) {
            showChat();
        } else if (destination.equals("Documents")) {
            showDocuments();
        } else if (destination.equals("Settings")) {
            showSettings();
        } else {
            TextView placeholder = new TextView(this);
            placeholder.setText(destination + " will be added in a later milestone.");
            placeholder.setTextSize(18);
            content.addView(placeholder);
        }
    }

    private void showChat() {
        conversation = new TextView(this);
        conversation.setText("Ask questions about your documents. Relevant excerpts are sent to Google Gemini when you submit.");
        ScrollView scroll = new ScrollView(this);
        scroll.addView(conversation);
        content.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        message = new EditText(this);
        message.setHint("Ask about your documents");
        content.addView(message);
        Button send = new Button(this);
        send.setText("Ask documents");
        send.setOnClickListener(v -> sendMessage());
        content.addView(send);
        Button cancel = new Button(this);cancel.setText("Cancel request");cancel.setOnClickListener(v->{CancellationToken t=activeRequest;if(t!=null)t.cancel();});content.addView(cancel);
    }

    private void showSettings() {
        EditText apiKey = new EditText(this);
        apiKey.setHint("Gemini API key");
        apiKey.setInputType(129);
        EditText model = new EditText(this);
        model.setHint("Gemini model");
        model.setText(getPreferences(MODE_PRIVATE).getString("model", "gemini-3.8-flash"));
        Button save = new Button(this);
        save.setText("Save settings");
        save.setOnClickListener(v -> {
            try {
                String key = apiKey.getText().toString().trim();
                if (!key.isEmpty()) secretStore.saveApiKey(this, key);
                getPreferences(MODE_PRIVATE).edit().putString("model", model.getText().toString().trim()).apply();
                Toast.makeText(this, "Settings saved", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "Could not save the API key", Toast.LENGTH_LONG).show();
            }
        });
        Button clear = new Button(this);
        clear.setText("Clear API key");
        clear.setOnClickListener(v -> {
            secretStore.clearApiKey(this);
            Toast.makeText(this, "API key cleared", Toast.LENGTH_SHORT).show();
        });
        content.addView(apiKey);
        content.addView(model);
        content.addView(save);
        content.addView(clear);
        TextView note = new TextView(this);
        note.setText("The API key is encrypted with Android Keystore. Gemini receives only the message text in this milestone.");
        content.addView(note);
    }

    private void showDocuments() {
        content.removeAllViews();
        TextView heading = new TextView(this);
        heading.setText("Documents stay on this device. TXT, Markdown and text-based PDF only; 20 MiB, 300-page and 1,000,000-character limits.");
        content.addView(heading);
        Button importButton = new Button(this);
        importButton.setText("Import document");
        importButton.setOnClickListener(v -> openDocumentPicker());
        content.addView(importButton);
        Button deleteAll = new Button(this);
        deleteAll.setText("Delete all documents");
        deleteAll.setOnClickListener(v -> confirmDeleteAll());
        content.addView(deleteAll);
        refreshDocuments();
    }

    private void refreshDocuments() {
        if (content == null) return;
        final LinearLayout target = content;
        executor.execute(() -> {
            List<DocumentRecord> records = documents.listDocuments();
            runOnUiThread(() -> {
                if (target != content) return;
                for (int i = target.getChildCount() - 1; i >= 3; i--) target.removeViewAt(i);
                if (records.isEmpty()) {
                    TextView empty = new TextView(this);
                    empty.setText("No documents yet. Import a TXT, Markdown, or PDF file.");
                    target.addView(empty);
                    return;
                }
                for (DocumentRecord record : records) addDocumentRow(target, record);
            });
        });
    }

    private void addDocumentRow(LinearLayout target, DocumentRecord record) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText(record.displayName + "  ·  " + record.status);
        title.setTextSize(17);
        title.setOnClickListener(v -> showDocumentDetails(record));
        row.addView(title);
        TextView details = new TextView(this);
        String message = formatBytes(record.sizeBytes) + " · " + record.pageCount + " page(s)";
        if (record.extractionError != null) message += "\n" + record.extractionError;
        details.setText(message);
        row.addView(details);
        LinearLayout actions = new LinearLayout(this);
        Button reindex = new Button(this);
        reindex.setText("Re-index");
        reindex.setOnClickListener(v -> reindexDocument(record));
        Button delete = new Button(this);
        delete.setText("Delete");
        delete.setOnClickListener(v -> confirmDelete(record));
        actions.addView(reindex, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        actions.addView(delete, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(actions);
        row.setPadding(0, 10, 0, 10);
        target.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void showDocumentDetails(DocumentRecord record) {
        String text = "Name: " + record.displayName + "\nType: " + record.mimeType
                + "\nSize: " + formatBytes(record.sizeBytes) + "\nStatus: " + record.status
                + "\nPages: " + record.pageCount + "\nImported: " + record.importedAt
                + "\nSHA-256: " + record.contentHash;
        if (record.extractionError != null) text += "\n\n" + record.extractionError;
        new AlertDialog.Builder(this).setTitle("Document details").setMessage(text).setPositiveButton("Close", null).show();
    }

    private void openDocumentPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,
                        new String[]{"text/plain", "text/markdown", "text/x-markdown", "application/pdf"});
        startActivityForResult(intent, 41);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != 41 || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        String name = displayName(uri);
        String mime = getContentResolver().getType(uri);
        importDocument(uri, name, mime, false);
    }

    private String displayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri, new String[]{"_display_name"}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) return cursor.getString(0);
        } catch (Exception e) {
            Toast.makeText(this, "Could not read the selected file name", Toast.LENGTH_LONG).show();
        }
        return "document";
    }

    private void importDocument(Uri uri, String name, String mime, boolean replaceDuplicate) {
        content.removeAllViews();
        TextView progress = new TextView(this);
        progress.setText("Importing " + name + "… 0 bytes");
        content.addView(progress);
        executor.execute(() -> {
            try {
                InputStream input = getContentResolver().openInputStream(uri);
                if (input == null) throw new IllegalStateException("The selected document could not be opened.");
                DocumentRecord record = documents.importDocument(input, name, mime, replaceDuplicate,
                        bytes -> runOnUiThread(() -> progress.setText("Importing " + name + "… " + formatBytes(bytes))));
                if (record.status == DocumentStatus.READY) searchIndex.index(documents, record.id, null);
                runOnUiThread(() -> {
                    Toast.makeText(this, record.status == DocumentStatus.READY ? "Document imported" : record.extractionError,
                            Toast.LENGTH_LONG).show();
                    show("Documents");
                });
            } catch (DuplicateContentException duplicate) {
                runOnUiThread(() -> new AlertDialog.Builder(this)
                        .setTitle("Duplicate document")
                        .setMessage("This file has the same content as “" + duplicate.existing.displayName + "”. Replace its displayed name or skip this import?")
                        .setPositiveButton("Replace existing", (dialog, which) -> importDocument(uri, name, mime, true))
                        .setNegativeButton("Skip", (dialog, which) -> show("Documents"))
                        .show());
            } catch (Exception e) {
                runOnUiThread(() -> {
                    new AlertDialog.Builder(this).setTitle("Import failed")
                            .setMessage(e.getMessage() == null ? "The document could not be imported." : e.getMessage())
                            .setPositiveButton("OK", (dialog, which) -> show("Documents")).show();
                });
            }
        });
    }

    private void reindexDocument(DocumentRecord record) {
        Toast.makeText(this, "Re-indexing " + record.displayName + "…", Toast.LENGTH_SHORT).show();
        executor.execute(() -> {
            try {
                DocumentRecord updated = documents.reindex(record.id);
                runOnUiThread(() -> {
                    Toast.makeText(this, updated.status == DocumentStatus.READY ? "Document re-indexed" : updated.extractionError,
                            Toast.LENGTH_LONG).show();
                    refreshDocuments();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    private void confirmDelete(DocumentRecord record) {
        new AlertDialog.Builder(this).setTitle("Delete document?")
                .setMessage("Delete “" + record.displayName + "” and its extracted text from this device?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, which) -> executor.execute(() -> {
                    try {
                        documents.deleteDocument(record.id);
                        runOnUiThread(() -> { Toast.makeText(this, "Document deleted", Toast.LENGTH_SHORT).show(); refreshDocuments(); });
                    } catch (Exception e) {
                        runOnUiThread(() -> Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show());
                    }
                })).show();
    }

    private void confirmDeleteAll() {
        new AlertDialog.Builder(this).setTitle("Delete all documents?")
                .setMessage("This permanently removes all imported originals and extracted text from this device.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete all", (dialog, which) -> executor.execute(() -> {
                    try {
                        int deleted = documents.deleteAll();
                        runOnUiThread(() -> { Toast.makeText(this, deleted + " document(s) deleted", Toast.LENGTH_SHORT).show(); refreshDocuments(); });
                    } catch (Exception e) {
                        runOnUiThread(() -> Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show());
                    }
                })).show();
    }

    private static String formatBytes(long bytes) {
        return String.format(java.util.Locale.ROOT, "%.1f KiB", bytes / 1024.0);
    }

    private void sendMessage() {
        String prompt = message.getText().toString().trim();
        if (prompt.isEmpty()) return;
        final String key;
        try {
            key = secretStore.getApiKey(this);
        } catch (Exception e) {
            Toast.makeText(this, "Could not read the saved API key", Toast.LENGTH_LONG).show();
            return;
        }
        if (key.isEmpty()) {
            Toast.makeText(this, "Add a Gemini API key in Settings", Toast.LENGTH_LONG).show();
            return;
        }
        message.setText("");
        conversation.append("\n\nYou: " + prompt + "\nSearching local documents…");
        String model = getPreferences(MODE_PRIVATE).getString("model", "gemini-3.8-flash");
        LlmClient client = new GeminiClient();
        CancellationToken token=new CancellationToken();activeRequest=token;
        executor.execute(() -> {
            String answer;
            List<Passage> validatedCitations=java.util.Collections.emptyList();
            try {
                String searched="Searched: "+documents.listDocuments().size()+" indexed document(s).";
                GroundedAnswer grounded=new RagService(getApplicationContext(),client).ask(prompt,key,model,token);
                StringBuilder rendered=new StringBuilder(searched+"\n"+grounded.answer);
                validatedCitations=grounded.citations;
                answer=rendered.toString();
            } catch (Exception e) { answer=token.isCancelled()?"Request cancelled.":"Request failed: "+(e.getMessage()==null?"Please try again.":e.getMessage()); }
            final String result=answer;final List<Passage> sources=validatedCitations;runOnUiThread(()->{if(!isFinishing()&&conversation!=null){conversation.append("\n"+result);for(Passage p:sources){Button citation=new Button(this);citation.setText("Source: "+p.documentName+(p.page>0?" — page "+p.page:p.section.isEmpty()?"":" — "+p.section));citation.setOnClickListener(v->showCitationDetails(p));content.addView(citation);}}if(activeRequest==token)activeRequest=null;});
        });
    }

    private void showCitationDetails(Passage p){String where=p.page>0?"Page "+p.page:(p.section.isEmpty()?"Section unavailable":p.section);new AlertDialog.Builder(this).setTitle(p.documentName+" — "+where).setMessage(p.text).setNegativeButton("Close",null).setPositiveButton("Document details",(d,w)->{DocumentRecord record=documents.getDocument(p.documentId);if(record!=null)showDocumentDetails(record);else Toast.makeText(this,"This document has been deleted.",Toast.LENGTH_SHORT).show();}).show();}

    @Override
    protected void onDestroy() {
        CancellationToken t=activeRequest;if(t!=null)t.cancel();
        executor.shutdownNow();
        super.onDestroy();
    }
}
