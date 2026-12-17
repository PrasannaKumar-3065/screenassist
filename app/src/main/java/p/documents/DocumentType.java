package p.documents;

import java.util.Locale;

final class DocumentType {
    final String extension;
    final String canonicalMime;
    final boolean pdf;

    private DocumentType(String extension, String canonicalMime, boolean pdf) {
        this.extension = extension;
        this.canonicalMime = canonicalMime;
        this.pdf = pdf;
    }

    static DocumentType validate(String name, String declaredMime) throws DocumentException {
        String lower = name.toLowerCase(Locale.ROOT);
        String mime = declaredMime == null ? "" : declaredMime.toLowerCase(Locale.ROOT).split(";")[0].trim();
        boolean generic = mime.isEmpty() || mime.equals("application/octet-stream") || mime.equals("binary/octet-stream");
        if (lower.endsWith(".txt") && (generic || mime.equals("text/plain"))) {
            return new DocumentType("txt", "text/plain", false);
        }
        if ((lower.endsWith(".md") || lower.endsWith(".markdown"))
                && (generic || mime.equals("text/plain") || mime.equals("text/markdown") || mime.equals("text/x-markdown"))) {
            return new DocumentType("md", "text/markdown", false);
        }
        if (lower.endsWith(".pdf") && (generic || mime.equals("application/pdf"))) {
            return new DocumentType("pdf", "application/pdf", true);
        }
        throw new DocumentException(DocumentException.Reason.UNSUPPORTED,
                "Choose a TXT, Markdown, or PDF file with a matching file type.");
    }
}
