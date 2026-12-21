package p.automation.safety;

/** Local hard-deny policy for future execution. Model-proposed actions cannot override this policy. */
public interface AutomationPolicy {
    enum Operation {
        OBSERVE, NAVIGATE, CLICK, SCROLL, SWIPE, ENTER_TEXT,
        PASSWORD_OR_CREDENTIAL_ENTRY, OTP_OR_AUTHENTICATION_SECRET_ENTRY,
        PAYMENT_OR_FINANCIAL_TRANSACTION, PURCHASE_OR_MONEY_TRANSFER,
        SECURITY_OR_PERMISSION_CHANGE, ACCOUNT_DELETION,
        SEND, POST, PUBLISH, SUBMIT, DELETE
    }

    boolean isAllowed(Operation operation);

    final class Default implements AutomationPolicy {
        @Override public boolean isAllowed(Operation operation) {
            if (operation == null) return false;
            switch (operation) {
                case PASSWORD_OR_CREDENTIAL_ENTRY:
                case OTP_OR_AUTHENTICATION_SECRET_ENTRY:
                case PAYMENT_OR_FINANCIAL_TRANSACTION:
                case PURCHASE_OR_MONEY_TRANSFER:
                case SECURITY_OR_PERMISSION_CHANGE:
                case ACCOUNT_DELETION:
                case SEND:
                case POST:
                case PUBLISH:
                case SUBMIT:
                case DELETE:
                    return false;
                default:
                    return true;
            }
        }
    }
}
