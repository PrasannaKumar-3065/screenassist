package p.documents;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Test;

public final class DocumentImportUnitTest {
    @Test public void acceptsSupportedExtensionsAndMimes() throws Exception {
        assertEquals("text/plain", DocumentType.validate("notes.txt", "text/plain").canonicalMime);
        assertEquals("text/markdown", DocumentType.validate("notes.md", "text/markdown").canonicalMime);
        assertEquals("text/markdown", DocumentType.validate("notes.markdown", "text/plain").canonicalMime);
        assertEquals("application/pdf", DocumentType.validate("report.pdf", "application/pdf").canonicalMime);
    }

    @Test public void rejectsUnsupportedOrMismatchedTypes() {
        assertThrows(DocumentException.class, () -> DocumentType.validate("book.docx", "application/octet-stream"));
        assertThrows(DocumentException.class, () -> DocumentType.validate("fake.pdf", "text/plain"));
        assertThrows(DocumentException.class, () -> DocumentType.validate("fake.txt", "application/pdf"));
    }

    @Test public void extractsUtf8TextAndPreservesMarkdownHeadings() throws Exception {
        Path txt = Files.createTempFile("screenagent", ".txt");
        Path md = Files.createTempFile("screenagent", ".md");
        try {
            Files.write(txt, "café\r\nsecond line".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            Files.write(md, "# Heading\n\nBody **bold**".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            assertEquals("café\nsecond line", TextFileExtractor.extract(txt));
            assertEquals("# Heading\n\nBody **bold**", TextFileExtractor.extract(md));
        } finally { Files.deleteIfExists(txt); Files.deleteIfExists(md); }
    }

    @Test public void rejectsEmptyMalformedAndOversizedExtractedText() throws Exception {
        Path empty = Files.createTempFile("screenagent-empty", ".txt");
        Path malformed = Files.createTempFile("screenagent-invalid", ".txt");
        Path large = Files.createTempFile("screenagent-large", ".txt");
        try {
            Files.write(malformed, new byte[]{(byte) 0xc3, 0x28});
            Files.write(large, new byte[DocumentLimits.MAX_TEXT_CHARS + 1]);
            assertThrows(DocumentException.class, () -> TextFileExtractor.extract(empty));
            assertThrows(DocumentException.class, () -> TextFileExtractor.extract(malformed));
            assertThrows(DocumentException.class, () -> TextFileExtractor.extract(large));
        } finally {
            Files.deleteIfExists(empty); Files.deleteIfExists(malformed); Files.deleteIfExists(large);
        }
    }
}
