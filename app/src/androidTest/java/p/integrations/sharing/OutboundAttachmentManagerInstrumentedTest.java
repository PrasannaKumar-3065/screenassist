package p.integrations.sharing;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import p.documents.DocumentRecord;
import p.documents.DocumentRepository;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class OutboundAttachmentManagerInstrumentedTest {
    @Test public void stagedCopyUsesPrivateProviderAndExpiresWithoutDeletingSource() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        DocumentRepository repository = new DocumentRepository(context);
        OutboundAttachmentManager manager = new OutboundAttachmentManager(context);
        DocumentRecord record = repository.importDocument(new ByteArrayInputStream("outbound share fixture".getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                "fixture.txt", "text/plain", false, null);
        try {
            List<OutboundAttachmentManager.StagedAttachment> staged = manager.stage(repository, Collections.singletonList(record.id));
            assertEquals(1, staged.size());
            assertEquals("content", staged.get(0).uri.getScheme());
            assertEquals(context.getPackageName() + ".fileprovider", staged.get(0).uri.getAuthority());
            assertTrue(staged.get(0).file.getCanonicalPath().startsWith(new File(context.getCacheDir(), "outbound_share").getCanonicalPath()));
            assertTrue(staged.get(0).file.isFile());
            assertEquals("text/plain", context.getContentResolver().getType(staged.get(0).uri));
            try (java.io.InputStream input = context.getContentResolver().openInputStream(staged.get(0).uri)) {
                assertNotNull("Provider URI must be readable through ContentResolver", input);
                java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                byte[] buffer = new byte[256]; int count;
                while ((count = input.read(buffer)) != -1) bytes.write(buffer, 0, count);
                assertEquals("outbound share fixture", new String(bytes.toByteArray(), java.nio.charset.StandardCharsets.UTF_8));
            }
            try (android.database.Cursor cursor = context.getContentResolver().query(staged.get(0).uri,
                    new String[]{android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE}, null, null, null)) {
                assertNotNull(cursor); assertTrue(cursor.moveToFirst());
                assertEquals("fixture.txt", cursor.getString(0)); assertEquals(staged.get(0).sizeBytes, cursor.getLong(1));
            }
            File batch = staged.get(0).file.getParentFile();
            batch.setLastModified(System.currentTimeMillis() - OutboundAttachmentManager.TTL_MILLIS - 1);
            manager.cleanupExpired(System.currentTimeMillis());
            assertFalse(staged.get(0).file.exists());
            assertNotNull(repository.getDocument(record.id));
        } finally { repository.deleteDocument(record.id); repository.close(); }
    }

    @Test public void partialStagingFailureRemovesTheNewTemporaryBatch() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        DocumentRepository repository = new DocumentRepository(context);
        OutboundAttachmentManager manager = new OutboundAttachmentManager(context);
        DocumentRecord record = repository.importDocument(new ByteArrayInputStream("partial fixture".getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                "partial.txt", "text/plain", false, null);
        File root = new File(context.getCacheDir(), "outbound_share");
        try {
            Set<String> before = childNames(root);
            try {
                manager.stage(repository, java.util.Arrays.asList(record.id, UUID.randomUUID().toString()));
                fail("Missing document should reject the staged operation.");
            } catch (java.io.IOException expected) { }
            assertEquals(before, childNames(root));
            assertNotNull(repository.getDocument(record.id));
        } finally { repository.deleteDocument(record.id); repository.close(); }
    }

    private static Set<String> childNames(File directory) {
        Set<String> names = new HashSet<>(); File[] files = directory.listFiles();
        if (files != null) for (File file : files) names.add(file.getName());
        return names;
    }
}
