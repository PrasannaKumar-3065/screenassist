package p.documents;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.ContentValues;
import android.content.Context;
import android.content.ContextWrapper;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.util.UUID;

import p.memory.MemoryRecord;
import p.memory.MemoryRepository;

@RunWith(AndroidJUnit4.class)
public final class DocumentDatabaseMigrationInstrumentedTest {
    @Test public void upgradesV3WithoutChangingExistingDocumentOrIndexRows() throws Exception {
        Context base = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File directory = new File(base.getCacheDir(), "migration-v3-" + UUID.randomUUID());
        assertTrue(directory.mkdirs());
        IsolatedContext context = new IsolatedContext(base, directory);
        File file = context.getDatabasePath("documents.db");
        String documentId = "11111111-1111-4111-8111-111111111111";
        String chunkId = "22222222-2222-4222-8222-222222222222";
        String extracted = "Migration fixture: the preserved project code is BLUEBIRD-42.";
        String chunkText = "The preserved project code is BLUEBIRD-42.";

        createVersion3Database(file, documentId, chunkId, extracted, chunkText);
        DocumentDatabase database = new DocumentDatabase(context);
        MemoryRepository memoryRepository = null;
        try {
            SQLiteDatabase migrated = database.getWritableDatabase();
            assertEquals("Schema version must advance to 4", 4, userVersion(migrated));

            DocumentRecord document = database.get(documentId);
            assertNotNull(document);
            assertEquals("migration.txt", document.displayName);
            assertEquals("text/plain", document.mimeType);
            assertEquals(61L, document.sizeBytes);
            assertEquals(1700000000000L, document.importedAt);
            assertEquals(DocumentStatus.READY, document.status);
            assertEquals(1, document.pageCount);
            assertEquals("originals/" + documentId + ".txt", document.storageRef);
            assertNull(document.extractionError);
            assertEquals("fixture-content-hash", document.contentHash);
            assertEquals(extracted, database.text(documentId));
            assertEquals(1, database.list().size());

            try (Cursor cursor = migrated.rawQuery("SELECT chunk_id,document_id,section,page,chunk_index,start_offset,end_offset,extraction_version,chunker_version,text,token_length FROM chunks", null)) {
                assertTrue(cursor.moveToFirst());
                assertEquals(chunkId, cursor.getString(0));
                assertEquals(documentId, cursor.getString(1));
                assertEquals("Project", cursor.getString(2));
                assertEquals(1, cursor.getInt(3));
                assertEquals(0, cursor.getInt(4));
                assertEquals(0, cursor.getInt(5));
                assertEquals(chunkText.length(), cursor.getInt(6));
                assertEquals(1, cursor.getInt(7));
                assertEquals(2, cursor.getInt(8));
                assertEquals(chunkText, cursor.getString(9));
                assertEquals(5, cursor.getInt(10));
                assertTrue("Expected exactly one preserved chunk", !cursor.moveToNext());
            }
            try (Cursor cursor = migrated.rawQuery("SELECT term,chunk_id,tf FROM postings ORDER BY term", null)) {
                String[] expectedTerms = {"42", "bluebird", "code", "preserved", "project"};
                for (String expectedTerm : expectedTerms) {
                    assertTrue("Missing preserved posting " + expectedTerm, cursor.moveToNext());
                    assertEquals(expectedTerm, cursor.getString(0));
                    assertEquals(chunkId, cursor.getString(1));
                    assertEquals(1, cursor.getInt(2));
                }
                assertTrue("Unexpected extra posting", !cursor.moveToNext());
            }
            try (Cursor cursor = migrated.rawQuery("SELECT document_id,source_hash,extraction_version,chunker_version,chunk_count FROM index_state", null)) {
                assertTrue(cursor.moveToFirst());
                assertEquals(documentId, cursor.getString(0));
                assertEquals("fixture-source-hash", cursor.getString(1));
                assertEquals(1, cursor.getInt(2));
                assertEquals(2, cursor.getInt(3));
                assertEquals(1, cursor.getInt(4));
                assertTrue("Expected exactly one preserved index state", !cursor.moveToNext());
            }
            try (Cursor cursor = migrated.rawQuery("SELECT COUNT(*) FROM postings p JOIN chunks c ON c.chunk_id=p.chunk_id JOIN documents d ON d.id=c.document_id", null)) {
                assertTrue(cursor.moveToFirst());
                assertEquals("All five existing posting relationships must survive", 5, cursor.getInt(0));
            }
            try (Cursor cursor = migrated.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='memories'", null)) {
                assertTrue("Migration must add the memory table", cursor.moveToFirst());
            }

            memoryRepository = new MemoryRepository(context);
            MemoryRecord memory = memoryRepository.create("I prefer the Bluebird project notes.",
                    MemoryRepository.CATEGORY_PREFERENCE, "migration-regression", true, false);
            assertEquals(memory.id, memoryRepository.list().get(0).id);
            MemoryRecord updated = memoryRepository.update(memory.id, "I prefer the concise Bluebird notes.",
                    MemoryRepository.CATEGORY_PREFERENCE, true, false);
            assertEquals(memory.id, updated.id);
            assertEquals(updated.content, memoryRepository.get(memory.id).content);
            assertTrue(memoryRepository.delete(memory.id));
            assertNull(memoryRepository.get(memory.id));
            assertEquals(0, memoryRepository.clearAll());

            assertEquals("Document row must remain untouched by memory operations", documentId,
                    database.get(documentId).id);
            assertEquals("Chunk row must remain untouched by memory operations", 1,
                    count(migrated, "chunks"));
            assertEquals("Posting rows must remain untouched by memory operations", 5,
                    count(migrated, "postings"));
        } finally {
            if (memoryRepository != null) memoryRepository.close();
            database.close();
            deleteDatabaseFiles(directory);
        }
    }

    private static void createVersion3Database(File file, String documentId, String chunkId,
                                               String extracted, String chunkText) {
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(file, null);
        try {
            db.execSQL("CREATE TABLE documents (id TEXT PRIMARY KEY, display_name TEXT NOT NULL, mime_type TEXT NOT NULL, size_bytes INTEGER NOT NULL, imported_at INTEGER NOT NULL, extraction_status TEXT NOT NULL, page_count INTEGER NOT NULL, storage_ref TEXT NOT NULL, extraction_error TEXT, content_hash TEXT NOT NULL)");
            db.execSQL("CREATE INDEX documents_hash_idx ON documents(content_hash)");
            db.execSQL("CREATE TABLE document_text (document_id TEXT PRIMARY KEY REFERENCES documents(id) ON DELETE CASCADE, extracted_text TEXT NOT NULL)");
            db.execSQL("CREATE TABLE chunks(chunk_id TEXT PRIMARY KEY,document_id TEXT NOT NULL REFERENCES documents(id),section TEXT NOT NULL,page INTEGER NOT NULL,chunk_index INTEGER NOT NULL,start_offset INTEGER NOT NULL,end_offset INTEGER NOT NULL,extraction_version INTEGER NOT NULL,chunker_version INTEGER NOT NULL,text TEXT NOT NULL,token_length INTEGER NOT NULL)");
            db.execSQL("CREATE INDEX chunks_document_idx ON chunks(document_id)");
            db.execSQL("CREATE TABLE postings(term TEXT NOT NULL,chunk_id TEXT NOT NULL REFERENCES chunks(chunk_id) ON DELETE CASCADE,tf INTEGER NOT NULL,PRIMARY KEY(term,chunk_id))");
            db.execSQL("CREATE INDEX postings_chunk_idx ON postings(chunk_id)");
            db.execSQL("CREATE TABLE index_state(document_id TEXT PRIMARY KEY,source_hash TEXT NOT NULL,extraction_version INTEGER NOT NULL,chunker_version INTEGER NOT NULL,chunk_count INTEGER NOT NULL)");

            ContentValues document = new ContentValues();
            document.put("id", documentId);
            document.put("display_name", "migration.txt");
            document.put("mime_type", "text/plain");
            document.put("size_bytes", 61L);
            document.put("imported_at", 1700000000000L);
            document.put("extraction_status", DocumentStatus.READY.name());
            document.put("page_count", 1);
            document.put("storage_ref", "originals/" + documentId + ".txt");
            document.putNull("extraction_error");
            document.put("content_hash", "fixture-content-hash");
            db.insertOrThrow("documents", null, document);

            ContentValues text = new ContentValues();
            text.put("document_id", documentId);
            text.put("extracted_text", extracted);
            db.insertOrThrow("document_text", null, text);

            ContentValues chunk = new ContentValues();
            chunk.put("chunk_id", chunkId);
            chunk.put("document_id", documentId);
            chunk.put("section", "Project");
            chunk.put("page", 1);
            chunk.put("chunk_index", 0);
            chunk.put("start_offset", 0);
            chunk.put("end_offset", chunkText.length());
            chunk.put("extraction_version", 1);
            chunk.put("chunker_version", 2);
            chunk.put("text", chunkText);
            chunk.put("token_length", 5);
            db.insertOrThrow("chunks", null, chunk);

            ContentValues posting = new ContentValues();
            posting.put("term", "bluebird");
            posting.put("chunk_id", chunkId);
            posting.put("tf", 1);
            db.insertOrThrow("postings", null, posting);
            for (String term : new String[]{"42", "code", "preserved", "project"}) {
                ContentValues additionalPosting = new ContentValues();
                additionalPosting.put("term", term);
                additionalPosting.put("chunk_id", chunkId);
                additionalPosting.put("tf", 1);
                db.insertOrThrow("postings", null, additionalPosting);
            }

            ContentValues state = new ContentValues();
            state.put("document_id", documentId);
            state.put("source_hash", "fixture-source-hash");
            state.put("extraction_version", 1);
            state.put("chunker_version", 2);
            state.put("chunk_count", 1);
            db.insertOrThrow("index_state", null, state);
            db.execSQL("PRAGMA user_version=3");
        } finally {
            db.close();
        }
    }

    private static int userVersion(SQLiteDatabase db) {
        try (Cursor cursor = db.rawQuery("PRAGMA user_version", null)) {
            assertTrue(cursor.moveToFirst());
            return cursor.getInt(0);
        }
    }

    private static int count(SQLiteDatabase db, String table) {
        try (Cursor cursor = db.rawQuery("SELECT COUNT(*) FROM " + table, null)) {
            assertTrue(cursor.moveToFirst());
            return cursor.getInt(0);
        }
    }

    private static void deleteDatabaseFiles(File directory) {
        File[] files = directory.listFiles();
        if (files != null) for (File file : files) file.delete();
        directory.delete();
    }

    private static final class IsolatedContext extends ContextWrapper {
        private final File databaseDirectory;
        IsolatedContext(Context base, File databaseDirectory) {
            super(base);
            this.databaseDirectory = databaseDirectory;
        }
        @Override public Context getApplicationContext() { return this; }
        @Override public File getDatabasePath(String name) { return new File(databaseDirectory, name); }
    }
}
