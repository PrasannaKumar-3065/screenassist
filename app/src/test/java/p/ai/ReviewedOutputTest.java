package p.ai;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.Collections;

import p.documents.Passage;
import p.memory.MemoryRecord;
import p.memory.MemoryRepository;
import p.memory.MemorySensitivity;

public final class ReviewedOutputTest {
    private static final String CHUNK_ID = "123e4567-e89b-12d3-a456-426614174000";
    private static final Passage SOURCE = new Passage(CHUNK_ID, "doc-1", "Resume.pdf", "Experience",
            "Relevant résumé excerpt", 2, 0, 0, 80, 1, 1.0);

    @Test public void copiedDraftDoesNotExposeInternalCitationId() {
        String reviewed = "I am interested in the role. [citation: " + CHUNK_ID + "]";
        String copied = ReviewedOutput.forClipboard(reviewed, Collections.singletonList(SOURCE), false);
        assertFalse(copied.contains(CHUNK_ID));
        assertFalse(copied.contains("Sources:"));
        assertEquals("I am interested in the role.", copied);
    }

    @Test public void optionalSourceFooterUsesHumanReadableTrustedMetadata() {
        String copied = ReviewedOutput.forClipboard("Please see my application.", Collections.singletonList(SOURCE), true);
        assertTrue(copied.contains("Sources:\n- Resume.pdf — page 2"));
        assertFalse(copied.contains(CHUNK_ID));
    }

    @Test public void memoryAttributionUsesCategoryWithoutLeakingInternalId() {
        MemoryRecord memory = new MemoryRecord("memory-uuid-123", "I prefer concise messages.",
                MemoryRepository.CATEGORY_PREFERENCE, "explicit_chat_save", 1, 1, true,
                MemorySensitivity.STANDARD, false);
        String copied = ReviewedOutput.forClipboard("I prefer concise messages.", Collections.emptyList(),
                Collections.singletonList(memory), true);
        assertTrue(copied.endsWith("Sources:\n- Saved memory — " + MemoryRepository.CATEGORY_PREFERENCE));
        assertFalse(copied.contains(memory.id));
    }

    @Test public void emailCopiesOnlyReviewedEmailAndKeepsHeadersWhenPresent() {
        String email = "To: hiring@example.org\nSubject: Application for trainee role\n\nHello,\nI would like to apply.\n\nRegards";
        String copied = ReviewedOutput.forClipboard(email, Collections.emptyList(), false);
        assertEquals(email, copied);
        assertFalse(copied.contains("Gmail"));
        assertFalse(copied.contains("Searched:"));
        assertFalse(copied.contains("Inbox"));
    }

    @Test public void messageCopiesOnlyEditedMessage() {
        String edited = "Hi Sam,\nI can meet after 3 pm.\nThanks!";
        assertEquals(edited, ReviewedOutput.forClipboard(edited, Collections.emptyList(), false));
    }

    @Test public void checklistStructureAndReviewedEditsArePreserved() {
        String edited = "Application checklist:\n- Update résumé\n- [ ] Attach references\n- Submit before Friday";
        assertEquals(edited, ReviewedOutput.forClipboard(edited, Collections.emptyList(), false));
    }

    @Test public void markdownTableAndLinksBecomeReadablePlainTextWithoutDroppingContent() {
        String reviewed = "| Field | Value |\n| --- | --- |\n| Email | person@example.org |\nProfile: [LinkedIn](https://example.org/profile)";
        String copied = ReviewedOutput.forClipboard(reviewed, Collections.emptyList(), false);
        assertEquals("Field: Email; Value: person@example.org\nProfile: LinkedIn (https://example.org/profile)", copied);
        assertFalse(copied.contains("| --- |"));
    }

    @Test public void relevantResumeDetailsAndMissingInformationPlaceholdersArePreserved() {
        String draft = "Email: person@example.org\nPhone: +1 555 0100\nLinkedIn: https://example.org/in/person\nGitHub: https://github.com/person\nSkills: Java, Android\n[NEEDED: hiring manager name]";
        String copied = ReviewedOutput.forClipboard(draft, Collections.singletonList(SOURCE), false);
        assertEquals(draft, copied);
        assertTrue(copied.contains("person@example.org"));
        assertTrue(copied.contains("+1 555 0100"));
        assertTrue(copied.contains("[NEEDED: hiring manager name]"));
    }
}
