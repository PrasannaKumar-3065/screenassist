package p.documents;

public class DocumentException extends Exception {
    public enum Reason { UNSUPPORTED, TOO_LARGE, EMPTY, INVALID, IO, CANCELLED }
    public final Reason reason;

    public DocumentException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public DocumentException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }
}
