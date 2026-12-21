package p;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public final class TemporaryShareFileTest {
    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    @Test public void temporaryCopyIsRemovedAfterSuccessfulProcessing() throws Exception {
        String result = TemporaryShareFile.withCopy(folder.getRoot(), bytes("image fixture"), 1024,
                (file, size) -> {
                    assertTrue(file.exists());
                    assertEquals(13L, size);
                    return new String(java.nio.file.Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
                });
        assertEquals("image fixture", result);
        assertNoStagedFiles();
    }

    @Test public void temporaryCopyIsRemovedWhenProcessingFails() throws Exception {
        try {
            TemporaryShareFile.withCopy(folder.getRoot(), bytes("invalid image"), 1024,
                    (file, size) -> { assertTrue(file.exists()); throw new IOException("decode failed"); });
            fail("Expected processing failure");
        } catch (IOException expected) { assertEquals("decode failed", expected.getMessage()); }
        assertNoStagedFiles();
    }

    @Test public void startupCleanupRemovesExpiredShareFilesButKeepsRecentOnes() throws Exception {
        File old = new File(folder.getRoot(), "share-old.tmp");
        File recent = new File(folder.getRoot(), "share-recent.tmp");
        java.nio.file.Files.write(old.toPath(), bytes("old").readAllBytes());
        java.nio.file.Files.write(recent.toPath(), bytes("recent").readAllBytes());
        long now = System.currentTimeMillis();
        assertTrue(old.setLastModified(now - 25L * 60L * 60L * 1000L));
        assertEquals(1, TemporaryShareFile.cleanupAbandoned(folder.getRoot(), now));
        assertFalse(old.exists());
        assertTrue(recent.exists());
    }

    private void assertNoStagedFiles() {
        File[] files = folder.getRoot().listFiles((dir, name) -> name.startsWith("share-") && name.endsWith(".tmp"));
        assertTrue(files == null || files.length == 0);
    }

    private static ByteArrayInputStream bytes(String text) { return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)); }
}
