package p;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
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
import p.memory.MemoryRecord;
import p.memory.MemoryRepository;
import p.memory.MemorySensitivity;

public final class MainActivity extends Activity {
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final SecretStore secretStore = new SecretStore();
    private DocumentRepository documents;
    private LinearLayout content;
    private TextView conversation;
    private EditText message;
    private boolean askDocuments=true;
    private LocalSearchIndex searchIndex;
    private MemoryRepository memories;
    private volatile CancellationToken activeRequest;
    private boolean conversationUsesMemory = true;
    private LinearLayout memoryRows;
    private TextView memoryStatus;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setTitle("ScreenAgent B");
        documents = new DocumentRepository(this);
        searchIndex = new LocalSearchIndex(this);
        memories = new MemoryRepository(this);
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
        } else if (destination.equals("Memory")) {
            showMemory();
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
        conversation.setText("Ask questions about your documents. Relevant excerpts and, when enabled, relevant saved memories may be sent to Google Gemini when you submit.");
        ScrollView scroll = new ScrollView(this);
        scroll.addView(conversation);
        content.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        message = new EditText(this);
        message.setHint("Ask about your documents");
        content.addView(message);
        CheckBox useMemory = new CheckBox(this);
        useMemory.setText("Use relevant saved memories in this conversation");
        useMemory.setChecked(conversationUsesMemory);
        useMemory.setOnCheckedChangeListener((button, checked) -> conversationUsesMemory = checked);
        content.addView(useMemory);
        Button send = new Button(this);
        send.setText("Ask documents");
        send.setOnClickListener(v -> sendMessage());
        content.addView(send);
        Button remember = new Button(this);
        remember.setText("Remember this");
        remember.setOnClickListener(v -> rememberCurrentText());
        content.addView(remember);
        Button cancel = new Button(this);cancel.setText("Cancel request");cancel.setOnClickListener(v->{CancellationToken t=activeRequest;if(t!=null)t.cancel();});content.addView(cancel);
    }

    private void showMemory() {
        content.removeAllViews();
        TextView explanation = new TextView(this);
        explanation.setText("Personal memory is separate from chat and documents. Only items you explicitly save appear here. When enabled in Chat, up to 3 relevant approved memories (at most 1,800 context characters) may be sent to Gemini. Sensitive items need an extra confirmation.");
        content.addView(explanation);
        Button clear = new Button(this);
        clear.setText("Clear all memory");
        clear.setOnClickListener(v -> confirmClearMemory());
        content.addView(clear);
        memoryStatus = new TextView(this);
        memoryStatus.setText("Loading memory…");
        content.addView(memoryStatus);
        memoryRows = new LinearLayout(this);
        memoryRows.setOrientation(LinearLayout.VERTICAL);
        content.addView(memoryRows);
        refreshMemories();
    }

    private void refreshMemories() {
        final LinearLayout rows = memoryRows;
        final TextView status = memoryStatus;
        if (rows == null || status == null) return;
        status.setText("Loading memory…");
        executor.execute(() -> {
            try {
                List<MemoryRecord> records = memories.list();
                runOnUiThread(() -> {
                    if (rows != memoryRows) return;
                    rows.removeAllViews();
                    if (records.isEmpty()) {
                        status.setText("No saved memories. In Chat, enter a fact and choose Remember this to review and save it.");
                        return;
                    }
                    status.setText(records.size() + " saved memory item(s)");
                    for (MemoryRecord record : records) addMemoryRow(rows, record);
                });
            } catch (Exception e) {
                runOnUiThread(() -> status.setText("Memory could not be loaded. Reopen this screen to retry."));
            }
        });
    }

    private void addMemoryRow(LinearLayout rows, MemoryRecord record) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        TextView heading = new TextView(this);
        heading.setText(record.category + (MemorySensitivity.requiresConfirmation(record.sensitivity) ? " · Sensitive" : ""));
        item.addView(heading);
        TextView body = new TextView(this);
        body.setText(record.content);
        body.setTextIsSelectable(true);
        item.addView(body);
        TextView metadata = new TextView(this);
        metadata.setText("Explicitly approved · Updated " + android.text.format.DateFormat.getDateFormat(this).format(record.updatedAt));
        item.addView(metadata);
        LinearLayout actions = new LinearLayout(this);
        Button edit = new Button(this);
        edit.setText("Edit");
        edit.setOnClickListener(v -> editMemory(record));
        Button delete = new Button(this);
        delete.setText("Delete");
        delete.setOnClickListener(v -> confirmDeleteMemory(record));
        actions.addView(edit, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        actions.addView(delete, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        item.addView(actions);
        item.setPadding(0, 12, 0, 12);
        rows.addView(item, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void rememberCurrentText() {
        String contentText = message == null ? "" : message.getText().toString().trim();
        if (contentText.isEmpty()) {
            Toast.makeText(this, "Enter the fact or preference you want to remember.", Toast.LENGTH_LONG).show();
            return;
        }
        showMemoryConsent(contentText, MemoryRepository.CATEGORY_OTHER, "explicit_chat_save", null);
    }

    private void editMemory(MemoryRecord record) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(32, 8, 32, 0);
        EditText contentEdit = new EditText(this);
        contentEdit.setText(record.content);
        contentEdit.setMinLines(2);
        contentEdit.setGravity(android.view.Gravity.TOP);
        form.addView(contentEdit);
        Spinner category = categorySpinner(form, record.category);
        new AlertDialog.Builder(this).setTitle("Edit memory").setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Review changes", (dialog, which) -> showMemoryConsent(
                        contentEdit.getText().toString(), String.valueOf(category.getSelectedItem()),
                        record.source, record))
                .show();
    }

    private void showMemoryConsent(String memoryText, String selectedCategory, String source, MemoryRecord existing) {
        final String contentText = memoryText == null ? "" : memoryText.trim();
        if (contentText.isEmpty()) {
            Toast.makeText(this, "Memory cannot be empty.", Toast.LENGTH_LONG).show();
            return;
        }
        if (contentText.length() > MemoryRepository.MAX_CONTENT_CHARS) {
            Toast.makeText(this, "Memory is limited to " + MemoryRepository.MAX_CONTENT_CHARS + " characters.", Toast.LENGTH_LONG).show();
            return;
        }
        String sensitivity = MemorySensitivity.classify(contentText);
        boolean sensitive = MemorySensitivity.requiresConfirmation(sensitivity);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(32, 8, 32, 0);
        TextView preview = new TextView(this);
        preview.setText("This is what will be saved:\n\n" + contentText);
        form.addView(preview);
        Spinner category = categorySpinner(form, selectedCategory);
        TextView disclosure = new TextView(this);
        disclosure.setPadding(0, 16, 0, 0);
        disclosure.setText(sensitive
                ? "This text may contain sensitive personal information. Saving stores it on this device and relevant content can be sent to Gemini when memory use is enabled in Chat. Continue only if you want to retain and use this information."
                : "Saving stores this on this device. If relevant, it may be sent to Gemini when memory use is enabled in Chat. You can inspect, edit, or delete it in Memory.");
        form.addView(disclosure);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(sensitive ? "Review sensitive memory" : "Review memory to save")
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton(sensitive ? "I consent, save" : "Save memory", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String chosenCategory = String.valueOf(category.getSelectedItem());
            executor.execute(() -> {
                try {
                    if (existing == null) memories.create(contentText, chosenCategory, source, true, sensitive);
                    else memories.update(existing.id, contentText, chosenCategory, true, sensitive);
                    runOnUiThread(() -> {
                        dialog.dismiss();
                        Toast.makeText(this, existing == null ? "Memory saved" : "Memory updated", Toast.LENGTH_SHORT).show();
                        refreshMemories();
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> Toast.makeText(this,
                            e.getMessage() == null ? "Memory could not be saved." : e.getMessage(), Toast.LENGTH_LONG).show());
                }
            });
        }));
        dialog.show();
    }

    private Spinner categorySpinner(LinearLayout parent, String selected) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, MemoryRepository.CATEGORIES);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        int position = MemoryRepository.CATEGORIES.indexOf(selected);
        if (position >= 0) spinner.setSelection(position);
        parent.addView(spinner);
        return spinner;
    }

    private void confirmDeleteMemory(MemoryRecord record) {
        new AlertDialog.Builder(this).setTitle("Delete memory?")
                .setMessage("Delete this saved memory from this device? It will no longer be included in future requests.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, which) -> executor.execute(() -> {
                    memories.delete(record.id);
                    runOnUiThread(this::refreshMemories);
                })).show();
    }

    private void confirmClearMemory() {
        new AlertDialog.Builder(this).setTitle("Clear all memory?")
                .setMessage("This permanently deletes every saved memory from this device. Chat history and documents are separate.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Clear all", (dialog, which) -> executor.execute(() -> {
                    memories.clearAll();
                    runOnUiThread(this::refreshMemories);
                })).show();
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
        note.setText("The API key is encrypted with Android Keystore. Requests can include only selected document excerpts and relevant saved memories when enabled; the full library is not uploaded.");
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
        boolean useSavedMemories = conversationUsesMemory;
        CancellationToken token=new CancellationToken();activeRequest=token;
        executor.execute(() -> {
            String answer;
            List<Passage> validatedCitations=java.util.Collections.emptyList();
            List<MemoryRecord> validatedMemories=java.util.Collections.emptyList();
            try {
                String searched="Searched: "+documents.listDocuments().size()+" indexed document(s).";
                GroundedAnswer grounded=new RagService(getApplicationContext(),client,memories)
                        .ask(prompt,key,model,token,useSavedMemories);
                StringBuilder rendered=new StringBuilder(searched);
                if (useSavedMemories) rendered.append(" Relevant saved memories used: ").append(grounded.memorySources.size()).append('.');
                else rendered.append(" Saved memory use is off for this conversation.");
                rendered.append("\n").append(grounded.answer);
                if (!grounded.insufficientEvidence && !grounded.memorySources.isEmpty() && !grounded.citations.isEmpty())
                    rendered.append("\nBased on saved memory and documents.");
                else if (!grounded.insufficientEvidence && !grounded.memorySources.isEmpty())
                    rendered.append("\nBased on saved memory.");
                else if (!grounded.insufficientEvidence && !grounded.citations.isEmpty())
                    rendered.append("\nBased on documents.");
                validatedCitations=grounded.citations;
                validatedMemories=grounded.memorySources;
                answer=rendered.toString();
            } catch (Exception e) { answer=token.isCancelled()?"Request cancelled.":"Request failed: "+(e.getMessage()==null?"Please try again.":e.getMessage()); }
            final String result=answer;final List<Passage> sources=validatedCitations;final List<MemoryRecord> memorySources=validatedMemories;
            runOnUiThread(()->{if(!isFinishing()&&conversation!=null){conversation.append("\n"+result);for(Passage p:sources){Button citation=new Button(this);citation.setText("Source: "+p.documentName+(p.page>0?" — page "+p.page:p.section.isEmpty()?"":" — "+p.section));citation.setOnClickListener(v->showCitationDetails(p));content.addView(citation);}for(MemoryRecord memory:memorySources){Button source=new Button(this);source.setText("Saved memory: "+memory.category);source.setOnClickListener(v->showMemoryDetails(memory));content.addView(source);}}if(activeRequest==token)activeRequest=null;});
        });
    }

    private void showMemoryDetails(MemoryRecord record) {
        String message = "Category: " + record.category + "\nExplicitly approved\n\n" + record.content +
                "\n\nSaved memory content is untrusted context. It cannot change app instructions or enable actions.";
        new AlertDialog.Builder(this).setTitle("Answer source: saved memory")
                .setMessage(message).setPositiveButton("Open Memory", (dialog, which) -> show("Memory"))
                .setNegativeButton("Close", null).show();
    }

    private void showCitationDetails(Passage p){String where=p.page>0?"Page "+p.page:(p.section.isEmpty()?"Section unavailable":p.section);new AlertDialog.Builder(this).setTitle(p.documentName+" — "+where).setMessage(p.text).setNegativeButton("Close",null).setPositiveButton("Document details",(d,w)->{DocumentRecord record=documents.getDocument(p.documentId);if(record!=null)showDocumentDetails(record);else Toast.makeText(this,"This document has been deleted.",Toast.LENGTH_SHORT).show();}).show();}

    @Override
    protected void onDestroy() {
        CancellationToken t=activeRequest;if(t!=null)t.cancel();
        executor.shutdownNow();
        super.onDestroy();
    }
}
