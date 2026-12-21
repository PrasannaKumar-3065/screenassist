package p.documents;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;
import p.memory.MemoryRecord;

public final class DocumentDatabase extends SQLiteOpenHelper {
    private static final String NAME = "documents.db";

    public DocumentDatabase(Context context) { super(context, NAME, null, 4); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE documents (id TEXT PRIMARY KEY, display_name TEXT NOT NULL, mime_type TEXT NOT NULL, size_bytes INTEGER NOT NULL, imported_at INTEGER NOT NULL, extraction_status TEXT NOT NULL, page_count INTEGER NOT NULL, storage_ref TEXT NOT NULL, extraction_error TEXT, content_hash TEXT NOT NULL)");
        db.execSQL("CREATE INDEX documents_hash_idx ON documents(content_hash)");
        db.execSQL("CREATE TABLE document_text (document_id TEXT PRIMARY KEY REFERENCES documents(id) ON DELETE CASCADE, extracted_text TEXT NOT NULL)");
        createIndexTables(db);
        createMemoryTable(db);
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) createIndexTables(db);
        if (oldVersion < 3) db.execSQL("DELETE FROM postings WHERE chunk_id NOT IN (SELECT chunk_id FROM chunks)");
        if (oldVersion < 4) createMemoryTable(db);
    }

    public void insertMemory(MemoryRecord record) {
        ContentValues values = memoryValues(record);
        getWritableDatabase().insertOrThrow("memories", null, values);
    }

    public List<MemoryRecord> listMemories() {
        ArrayList<MemoryRecord> records = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query("memories", null, null, null, null, null,
                "updated_at DESC, id ASC")) {
            while (cursor.moveToNext()) records.add(memoryFrom(cursor));
        }
        return records;
    }

    public MemoryRecord getMemory(String id) {
        try (Cursor cursor = getReadableDatabase().query("memories", null, "id=?", new String[]{id}, null, null, null)) {
            return cursor.moveToFirst() ? memoryFrom(cursor) : null;
        }
    }

    public int updateMemory(MemoryRecord record) {
        return getWritableDatabase().update("memories", memoryValues(record), "id=?", new String[]{record.id});
    }

    public int deleteMemory(String id) {
        return getWritableDatabase().delete("memories", "id=?", new String[]{id});
    }

    public int clearMemories() {
        return getWritableDatabase().delete("memories", null, null);
    }

    private static void createMemoryTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS memories (id TEXT PRIMARY KEY NOT NULL, content TEXT NOT NULL, category TEXT NOT NULL, source TEXT NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, user_approved INTEGER NOT NULL CHECK(user_approved IN (0,1)), sensitivity TEXT NOT NULL, sensitivity_acknowledged INTEGER NOT NULL CHECK(sensitivity_acknowledged IN (0,1)))");
        db.execSQL("CREATE INDEX IF NOT EXISTS memories_updated_idx ON memories(updated_at DESC)");
    }

    private static ContentValues memoryValues(MemoryRecord record) {
        ContentValues values = new ContentValues();
        values.put("id", record.id);
        values.put("content", record.content);
        values.put("category", record.category);
        values.put("source", record.source);
        values.put("created_at", record.createdAt);
        values.put("updated_at", record.updatedAt);
        values.put("user_approved", record.userApproved ? 1 : 0);
        values.put("sensitivity", record.sensitivity);
        values.put("sensitivity_acknowledged", record.sensitiveAcknowledged ? 1 : 0);
        return values;
    }

    private static MemoryRecord memoryFrom(Cursor cursor) {
        return new MemoryRecord(cursor.getString(cursor.getColumnIndexOrThrow("id")),
                cursor.getString(cursor.getColumnIndexOrThrow("content")),
                cursor.getString(cursor.getColumnIndexOrThrow("category")),
                cursor.getString(cursor.getColumnIndexOrThrow("source")),
                cursor.getLong(cursor.getColumnIndexOrThrow("created_at")),
                cursor.getLong(cursor.getColumnIndexOrThrow("updated_at")),
                cursor.getInt(cursor.getColumnIndexOrThrow("user_approved")) == 1,
                cursor.getString(cursor.getColumnIndexOrThrow("sensitivity")),
                cursor.getInt(cursor.getColumnIndexOrThrow("sensitivity_acknowledged")) == 1);
    }

    void insert(DocumentRecord record, String text) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.insertOrThrow("documents", null, values(record));
            ContentValues content = new ContentValues();
            content.put("document_id", record.id);
            content.put("extracted_text", text);
            db.insertOrThrow("document_text", null, content);
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    List<DocumentRecord> list() {
        List<DocumentRecord> result = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query("documents", null, "extraction_status != ?",
                new String[]{DocumentStatus.DELETE_PENDING.name()}, null, null, "imported_at DESC")) {
            while (cursor.moveToNext()) result.add(from(cursor));
        }
        return result;
    }

    DocumentRecord get(String id) {
        try (Cursor cursor = getReadableDatabase().query("documents", null, "id=?", new String[]{id}, null, null, null)) {
            return cursor.moveToFirst() ? from(cursor) : null;
        }
    }

    DocumentRecord findHash(String hash) {
        try (Cursor cursor = getReadableDatabase().query("documents", null,
                "content_hash=? AND extraction_status != ?", new String[]{hash, DocumentStatus.DELETE_PENDING.name()},
                null, null, "imported_at DESC", "1")) {
            return cursor.moveToFirst() ? from(cursor) : null;
        }
    }

    String text(String id) {
        try (Cursor cursor = getReadableDatabase().query("document_text", new String[]{"extracted_text"},
                "document_id=?", new String[]{id}, null, null, null)) {
            return cursor.moveToFirst() ? cursor.getString(0) : null;
        }
    }

    void updateName(String id, String name, long importedAt) {
        ContentValues values = new ContentValues();
        values.put("display_name", name);
        values.put("imported_at", importedAt);
        getWritableDatabase().update("documents", values, "id=?", new String[]{id});
    }

    void updateExtraction(String id, DocumentStatus status, int pages, String error, String text) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues values = new ContentValues();
            values.put("extraction_status", status.name());
            values.put("page_count", pages);
            values.put("extraction_error", error);
            db.update("documents", values, "id=?", new String[]{id});
            ContentValues extracted = new ContentValues();
            extracted.put("document_id", id);
            extracted.put("extracted_text", text);
            db.insertWithOnConflict("document_text", null, extracted, SQLiteDatabase.CONFLICT_REPLACE);
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    void markDeletePending(String id) {
        ContentValues values = new ContentValues();
        values.put("extraction_status", DocumentStatus.DELETE_PENDING.name());
        getWritableDatabase().update("documents", values, "id=?", new String[]{id});
    }

    List<DocumentRecord> pendingDeletes() {
        List<DocumentRecord> result = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query("documents", null, "extraction_status=?",
                new String[]{DocumentStatus.DELETE_PENDING.name()}, null, null, null)) {
            while (cursor.moveToNext()) result.add(from(cursor));
        }
        return result;
    }

    java.util.Set<String> storageReferences() {
        java.util.Set<String> references = new java.util.HashSet<>();
        try (Cursor cursor = getReadableDatabase().rawQuery("SELECT storage_ref FROM documents", null)) {
            while (cursor.moveToNext()) references.add(cursor.getString(0));
        }
        return references;
    }

    void finishDelete(String id) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("document_text", "document_id=?", new String[]{id});
            db.execSQL("DELETE FROM postings WHERE chunk_id IN (SELECT chunk_id FROM chunks WHERE document_id=?)", new Object[]{id});
            db.delete("chunks", "document_id=?", new String[]{id});
            db.delete("index_state", "document_id=?", new String[]{id});
            db.delete("documents", "id=?", new String[]{id});
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    private static void createIndexTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS chunks(chunk_id TEXT PRIMARY KEY,document_id TEXT NOT NULL REFERENCES documents(id),section TEXT NOT NULL,page INTEGER NOT NULL,chunk_index INTEGER NOT NULL,start_offset INTEGER NOT NULL,end_offset INTEGER NOT NULL,extraction_version INTEGER NOT NULL,chunker_version INTEGER NOT NULL,text TEXT NOT NULL,token_length INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX IF NOT EXISTS chunks_document_idx ON chunks(document_id)");
        db.execSQL("CREATE TABLE IF NOT EXISTS postings(term TEXT NOT NULL,chunk_id TEXT NOT NULL REFERENCES chunks(chunk_id) ON DELETE CASCADE,tf INTEGER NOT NULL,PRIMARY KEY(term,chunk_id))");
        db.execSQL("CREATE INDEX IF NOT EXISTS postings_chunk_idx ON postings(chunk_id)");
        db.execSQL("CREATE TABLE IF NOT EXISTS index_state(document_id TEXT PRIMARY KEY,source_hash TEXT NOT NULL,extraction_version INTEGER NOT NULL,chunker_version INTEGER NOT NULL,chunk_count INTEGER NOT NULL)");
    }

    private static ContentValues values(DocumentRecord r) {
        ContentValues v = new ContentValues();
        v.put("id", r.id); v.put("display_name", r.displayName); v.put("mime_type", r.mimeType);
        v.put("size_bytes", r.sizeBytes); v.put("imported_at", r.importedAt);
        v.put("extraction_status", r.status.name()); v.put("page_count", r.pageCount);
        v.put("storage_ref", r.storageRef); v.put("extraction_error", r.extractionError);
        v.put("content_hash", r.contentHash);
        return v;
    }

    private static DocumentRecord from(Cursor c) {
        return new DocumentRecord(c.getString(c.getColumnIndexOrThrow("id")),
                c.getString(c.getColumnIndexOrThrow("display_name")), c.getString(c.getColumnIndexOrThrow("mime_type")),
                c.getLong(c.getColumnIndexOrThrow("size_bytes")), c.getLong(c.getColumnIndexOrThrow("imported_at")),
                DocumentStatus.valueOf(c.getString(c.getColumnIndexOrThrow("extraction_status"))),
                c.getInt(c.getColumnIndexOrThrow("page_count")), c.getString(c.getColumnIndexOrThrow("storage_ref")),
                c.getString(c.getColumnIndexOrThrow("extraction_error")), c.getString(c.getColumnIndexOrThrow("content_hash")));
    }
}
