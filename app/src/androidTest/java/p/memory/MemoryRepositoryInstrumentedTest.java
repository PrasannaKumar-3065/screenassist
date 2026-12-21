package p.memory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import p.ai.CancellationToken;
import p.ai.GroundedAnswer;
import p.ai.LlmClient;
import p.ai.RagService;
import p.documents.DocumentRecord;
import p.documents.DocumentRepository;
import p.documents.LocalSearchIndex;
import p.documents.Passage;
import p.testing.IsolatedAppContext;

@RunWith(AndroidJUnit4.class)
public final class MemoryRepositoryInstrumentedTest {
    private Context context;
    private IsolatedAppContext isolatedContext;
    private MemoryRepository memories;
    private DocumentRepository documents;

    @Before public void setUp() throws Exception {
        isolatedContext = IsolatedAppContext.create(InstrumentationRegistry.getInstrumentation().getTargetContext());
        context = isolatedContext;
        documents = new DocumentRepository(context);
        documents.deleteAll();
        memories = new MemoryRepository(context);
        memories.clearAll();
    }

    @After public void tearDown() throws Exception {
        documents.deleteAll();
        memories.clearAll();
        memories.close();
        documents.close();
        isolatedContext.dispose();
    }

    @Test public void savesOnlyAfterExplicitApprovalAndSensitiveConfirmation() {
        assertTrue(memories.list().isEmpty());
        try {
            memories.create("I prefer concise reports.", MemoryRepository.CATEGORY_PREFERENCE,
                    "explicit_chat_save", false, false);
            fail("Saving without explicit user approval must fail.");
        } catch (SecurityException expected) {
            assertTrue(expected.getMessage().contains("explicit user approval"));
        }
        try {
            memories.create("I take diabetes medication.", MemoryRepository.CATEGORY_OTHER,
                    "explicit_chat_save", true, false);
            fail("Sensitive memory must require the warning confirmation.");
        } catch (SecurityException expected) {
            assertTrue(expected.getMessage().contains("sensitive-memory"));
        }
        assertTrue(memories.list().isEmpty());
        MemoryRecord confirmed = memories.create("I take diabetes medication.", MemoryRepository.CATEGORY_OTHER,
                "explicit_chat_save", true, true);
        assertTrue(confirmed.userApproved);
        assertTrue(confirmed.sensitiveAcknowledged);
        assertEquals(MemorySensitivity.SENSITIVE, confirmed.sensitivity);
    }

    @Test public void createsListsEditsDeletesAndClearsMemoryRecords() {
        MemoryRecord first = memories.create("I prefer concise project briefs.", MemoryRepository.CATEGORY_PREFERENCE,
                "explicit_chat_save", true, false);
        MemoryRecord second = memories.create("The Atlas project uses Java.", MemoryRepository.CATEGORY_PROJECT,
                "explicit_chat_save", true, false);
        assertTrue(first.id.matches("[0-9a-f-]{36}"));
        assertEquals(2, memories.list().size());
        MemoryRecord edited = memories.update(first.id, "I prefer short project briefs.",
                MemoryRepository.CATEGORY_PREFERENCE, true, false);
        assertEquals(first.id, edited.id);
        assertEquals(first.createdAt, edited.createdAt);
        assertTrue(edited.updatedAt >= first.updatedAt);
        assertEquals("I prefer short project briefs.", memories.get(first.id).content);
        assertTrue(memories.delete(first.id));
        assertFalse(memories.delete(first.id));
        assertEquals(second.id, memories.list().get(0).id);
        assertEquals(1, memories.clearAll());
        assertEquals(0, memories.clearAll());
        assertTrue(memories.list().isEmpty());
    }

    @Test public void retrievalFiltersUnrelatedMemoriesAndHonorsConversationOptOut() throws Exception {
        MemoryRecord relevant = memories.create("I prefer Vim for project editing.",
                MemoryRepository.CATEGORY_PREFERENCE, "explicit_chat_save", true, false);
        memories.create("My favorite gemstone is emerald.", MemoryRepository.CATEGORY_OTHER,
                "explicit_chat_save", true, false);
        DocumentRecord document = documents.importDocument(bytes("The team uses IntelliJ for project editing."),
                "team-notes.txt", "text/plain", false, null);
        LocalSearchIndex index = new LocalSearchIndex(context);
        assertTrue(index.index(documents, document.id, null));

        final int[] calls = {0};
        LlmClient mock = (prompt, key, model) -> {
            calls[0]++;
            Matcher passageMatcher = Pattern.compile("<excerpt id=\\\"([^\\\"]+)\\\">").matcher(prompt);
            assertTrue("Document passage should be supplied", passageMatcher.find());
            String chunkId = passageMatcher.group(1);
            if (prompt.contains("<memory id=")) {
                assertTrue(prompt.contains(relevant.content));
                assertFalse("Unrelated memory must stay local", prompt.contains("emerald"));
                Matcher memoryMatcher = Pattern.compile("<memory id=\\\"([^\\\"]+)\\\"").matcher(prompt);
                assertTrue(memoryMatcher.find());
                assertEquals(relevant.id, memoryMatcher.group(1));
                return response(chunkId, relevant.id);
            }
            assertFalse("Opt-out must filter memories in the request builder", prompt.contains("<memory id="));
            assertFalse(prompt.contains("Vim"));
            return insufficientResponse();
        };

        RagService rag = new RagService(context, mock, memories);
        String question = "Which editor do I prefer for project editing?";
        GroundedAnswer withMemory = rag.ask(question, "unused", "mock", new CancellationToken(), true);
        assertFalse(withMemory.insufficientEvidence);
        assertEquals(1, withMemory.memorySources.size());
        assertEquals(relevant.id, withMemory.memorySources.get(0).id);
        assertEquals("team-notes.txt", withMemory.citations.get(0).documentName);

        GroundedAnswer optedOut = rag.ask(question, "unused", "mock", new CancellationToken(), false);
        assertTrue("With the saved-memory evidence excluded, the mock response must be insufficient.",
                optedOut.insufficientEvidence);
        assertTrue(optedOut.memorySources.isEmpty());
        assertTrue(optedOut.citations.isEmpty());

        GroundedAnswer noEvidence = rag.ask("Which comet is purple?", "unused", "mock",
                new CancellationToken(), false);
        assertTrue(noEvidence.insufficientEvidence);
        assertEquals("The model must not be called when no allowed context exists.", 2, calls[0]);
    }

    @Test public void editsAndDeletesAreImmediatelyReflectedByLocalSelection() {
        MemoryRecord record = memories.create("My preferred editor is Vim.", MemoryRepository.CATEGORY_PREFERENCE,
                "explicit_chat_save", true, false);
        assertEquals(1, MemorySelector.select("preferred editor", memories.list()).size());
        memories.update(record.id, "My favorite gemstone is emerald.", MemoryRepository.CATEGORY_OTHER, true, false);
        assertTrue(MemorySelector.select("preferred editor", memories.list()).isEmpty());
        assertEquals(1, MemorySelector.select("favorite gemstone", memories.list()).size());
        memories.delete(record.id);
        assertTrue(MemorySelector.select("favorite gemstone", memories.list()).isEmpty());
    }

    private static String response(String chunkId, String memoryId) {
        return "{\"answer\":\"Grounded response.\",\"insufficient_evidence\":false,\"citations\":[\"" + chunkId + "\"],\"memory_ids\":" +
                (memoryId == null ? "[]" : "[\"" + memoryId + "\"]") + "}";
    }

    private static String insufficientResponse() {
        return "{\"answer\":\"I couldn't find enough information in the supplied context.\",\"insufficient_evidence\":true,\"citations\":[],\"memory_ids\":[]}";
    }

    private static ByteArrayInputStream bytes(String value) {
        return new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8));
    }
}
