package p.integrations;

import org.junit.Test;
import p.integrations.email.EmailDraftParser;
import static org.junit.Assert.*;

public final class EmailDraftParserTest {
    @Test public void extractsCaseInsensitiveHeadersAndKeepsBodyParagraphs() {
        EmailDraftParser.ParsedDraft parsed = EmailDraftParser.parse("DRAFT EMAIL\nTo: one@example.com, two@example.com\ncc: copy@example.com\nBCC: [NEEDED: address]\nSubject: A subject\n\nDear team,\n\nPlease review.\n- First\n- Second");
        assertFalse(parsed.ambiguous); assertTrue(parsed.hasHeaders);
        assertEquals(2, parsed.to.size()); assertEquals("copy@example.com", parsed.cc.get(0));
        assertTrue(parsed.bcc.isEmpty()); assertEquals("A subject", parsed.subject);
        assertEquals("Dear team,\n\nPlease review.\n- First\n- Second", parsed.body);
        assertFalse(parsed.body.contains("To:")); assertFalse(parsed.body.contains("Subject:"));
    }

    @Test public void supportsEmailDraftLabelAndMissingOptionalHeaders() {
        EmailDraftParser.ParsedDraft parsed = EmailDraftParser.parse("Email draft:\nSubject: Follow up\n\nHello\n\nThanks");
        assertTrue(parsed.hasHeaders); assertTrue(parsed.to.isEmpty()); assertTrue(parsed.cc.isEmpty()); assertTrue(parsed.bcc.isEmpty());
        assertEquals("Follow up", parsed.subject); assertEquals("Hello\n\nThanks", parsed.body);
    }

    @Test public void missingSubjectOrRecipientsIsNotInvented() {
        EmailDraftParser.ParsedDraft parsed = EmailDraftParser.parse("DRAFT EMAIL\nTo: [NEEDED: recipient email]\n\nHello");
        assertTrue(parsed.to.isEmpty()); assertEquals("", parsed.subject); assertEquals("Hello", parsed.body);
    }

    @Test public void ambiguousDuplicateOrMalformedHeaderPreservesOriginal() {
        String duplicate = "DRAFT EMAIL\nTo: a@example.com\nTo: b@example.com\n\nBody";
        EmailDraftParser.ParsedDraft parsed = EmailDraftParser.parse(duplicate);
        assertTrue(parsed.ambiguous); assertEquals(duplicate, parsed.body); assertTrue(parsed.to.isEmpty());
        String malformed = "To: a@example.com\nnot a header\n\nBody";
        assertTrue(EmailDraftParser.parse(malformed).ambiguous);
    }

    @Test public void unstructuredDraftIsPreservedAndLongBodyIsNotTruncated() {
        String text = "DRAFT EMAIL\n\n" + "paragraph\n\n".repeat(1000);
        EmailDraftParser.ParsedDraft parsed = EmailDraftParser.parse(text);
        assertFalse(parsed.ambiguous); assertFalse(parsed.hasHeaders);
        assertEquals("paragraph\n\n".repeat(1000), parsed.body);
    }
}
