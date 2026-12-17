package p.memory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class MemorySelectorUnitTest {
    @Test public void selectsOnlyApprovedMemoriesRelevantToTheQuery() {
        MemoryRecord relevant = record("1", "I prefer Vim for project editing.", true,
                MemorySensitivity.STANDARD, false, 2);
        MemoryRecord unrelated = record("2", "My favorite gemstone is emerald.", true,
                MemorySensitivity.STANDARD, false, 3);
        MemoryRecord unapproved = record("3", "I prefer Emacs for project editing.", false,
                MemorySensitivity.STANDARD, false, 4);
        List<MemoryRecord> selected = MemorySelector.select("Which editor do I prefer for project editing?",
                Arrays.asList(relevant, unrelated, unapproved));
        assertEquals(1, selected.size());
        assertEquals("1", selected.get(0).id);
    }

    @Test public void enforcesItemAndCharacterBudgetsAndSensitiveApproval() {
        MemoryRecord first = record("a", "project preference", true, MemorySensitivity.STANDARD, false, 1);
        MemoryRecord second = record("b", "project context", true, MemorySensitivity.STANDARD, false, 2);
        MemoryRecord sensitiveNotAcknowledged = record("c", "project account detail", true,
                MemorySensitivity.SENSITIVE, false, 3);
        assertEquals(1, MemorySelector.select("project", Arrays.asList(first, second), 1, 1800).size());
        assertTrue(MemorySelector.select("project", Collections.singletonList(first), 3, 20).isEmpty());
        assertTrue(MemorySelector.select("project", Collections.singletonList(sensitiveNotAcknowledged), 3, 1800).isEmpty());
    }

    @Test public void emptyOrUnrelatedQueriesReturnNoMemories() {
        MemoryRecord record = record("1", "I prefer Vim for project editing.", true,
                MemorySensitivity.STANDARD, false, 1);
        assertTrue(MemorySelector.select("   ", Collections.singletonList(record)).isEmpty());
        assertTrue(MemorySelector.select("favorite comet", Collections.singletonList(record)).isEmpty());
    }

    @Test public void conservativeClassifierFlagsSensitiveTopics() {
        assertEquals(MemorySensitivity.SENSITIVE, MemorySensitivity.classify("My diabetes medication is insulin."));
        assertEquals(MemorySensitivity.SENSITIVE, MemorySensitivity.classify("My bank account is at Example Bank."));
        assertEquals(MemorySensitivity.SENSITIVE, MemorySensitivity.classify("My religious community is important to me."));
        assertEquals(MemorySensitivity.STANDARD, MemorySensitivity.classify("I prefer short project summaries."));
    }

    private static MemoryRecord record(String id, String content, boolean approved,
                                       String sensitivity, boolean acknowledged, long updatedAt) {
        return new MemoryRecord(id, content, MemoryRepository.CATEGORY_PREFERENCE, "test", 1,
                updatedAt, approved, sensitivity, acknowledged);
    }
}
