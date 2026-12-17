package p.documents;

public final class DocumentLimits {
    public static final long MAX_FILE_BYTES = 20L * 1024L * 1024L;
    public static final int MAX_TEXT_CHARS = 1_000_000;
    public static final int MAX_PDF_PAGES = 300;

    private DocumentLimits() {}
}
