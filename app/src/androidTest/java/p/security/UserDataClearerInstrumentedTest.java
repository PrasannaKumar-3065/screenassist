package p.security;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import p.documents.DocumentRecord;
import p.documents.DocumentRepository;
import p.documents.LocalSearchIndex;
import p.memory.MemoryRecord;
import p.memory.MemoryRepository;
import p.testing.IsolatedAppContext;

@RunWith(AndroidJUnit4.class)
public final class UserDataClearerInstrumentedTest {
    @Test public void clearsDocumentsIndexMemoryKeySettingsAndSharedCache() throws Exception {
        IsolatedAppContext context = IsolatedAppContext.create(InstrumentationRegistry.getInstrumentation().getTargetContext());
        String suffix = UUID.randomUUID().toString();
        String alias = "screenagent.test." + suffix;
        SecretStore secrets = new SecretStore(alias, "screenagent.test.prefs." + suffix);
        DocumentRepository documents = new DocumentRepository(context);
        MemoryRepository memories = new MemoryRepository(context);
        LocalSearchIndex index = new LocalSearchIndex(context);
        File cached = new File(context.getCacheDir(), "share-fixture.tmp");
        SharedPreferences settings=context.getSharedPreferences("MainActivity", Context.MODE_PRIVATE);
        try {
            DocumentRecord document = documents.importDocument(
                    new ByteArrayInputStream("Private beta fixture token: COPPER-71".getBytes(StandardCharsets.UTF_8)),
                    "fixture.txt", "text/plain", false, null);
            assertTrue(index.index(documents, document.id, null));
            MemoryRecord memory = memories.create("Fixture memory only", MemoryRepository.CATEGORY_OTHER,
                    "test", true, false);
            secrets.saveApiKey(context, "test-only-credential");
            java.security.KeyStore keyStore=java.security.KeyStore.getInstance("AndroidKeyStore");keyStore.load(null);assertTrue(keyStore.containsAlias(alias));
            assertTrue(cached.createNewFile());
            assertTrue(settings.edit().putString("model", "gemini-test").putBoolean("cloud_data_disclosure_accepted", true).commit());

            new UserDataClearer(context, documents, memories, secrets, settings).clearAll();

            assertTrue(documents.listDocuments().isEmpty());
            assertNull(documents.getExtractedText(document.id));
            assertTrue(index.search("COPPER-71", 5, null).isEmpty());
            assertNull(memories.get(memory.id));
            assertFalse(secrets.hasApiKey(context));
            keyStore.load(null);assertFalse(keyStore.containsAlias(alias));
            assertFalse(cached.exists());
            assertTrue(settings.getAll().isEmpty());
        } finally {
            documents.deleteAll(); memories.clearAll();
            index.close(); memories.close(); documents.close();
            if (cached.exists()) cached.delete();
            secrets.clearApiKey(context);
            context.dispose();
        }
    }
}
