package p.integrations.api;

public final class AdapterValidation {
    public final boolean valid;
    public final String message;

    private AdapterValidation(boolean valid, String message) {
        this.valid = valid;
        this.message = message == null ? "" : message;
    }

    public static AdapterValidation accepted() { return new AdapterValidation(true, ""); }
    public static AdapterValidation rejected(String message) { return new AdapterValidation(false, message); }
}
