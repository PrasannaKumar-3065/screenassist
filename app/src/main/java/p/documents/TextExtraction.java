package p.documents;

final class TextExtraction {
    final String text;
    final DocumentStatus status;
    final int pageCount;
    final String error;

    TextExtraction(String text, DocumentStatus status, int pageCount, String error) {
        this.text = text;
        this.status = status;
        this.pageCount = pageCount;
        this.error = error;
    }
}
