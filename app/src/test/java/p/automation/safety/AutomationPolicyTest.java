package p.automation.safety;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class AutomationPolicyTest {
    private final AutomationPolicy policy = new AutomationPolicy.Default();

    @Test public void sensitiveAndConsequentialOperationsAreHardDenied() {
        for (AutomationPolicy.Operation operation : new AutomationPolicy.Operation[]{
                AutomationPolicy.Operation.PASSWORD_OR_CREDENTIAL_ENTRY,
                AutomationPolicy.Operation.OTP_OR_AUTHENTICATION_SECRET_ENTRY,
                AutomationPolicy.Operation.PAYMENT_OR_FINANCIAL_TRANSACTION,
                AutomationPolicy.Operation.PURCHASE_OR_MONEY_TRANSFER,
                AutomationPolicy.Operation.SECURITY_OR_PERMISSION_CHANGE,
                AutomationPolicy.Operation.ACCOUNT_DELETION,
                AutomationPolicy.Operation.SEND,
                AutomationPolicy.Operation.POST,
                AutomationPolicy.Operation.PUBLISH,
                AutomationPolicy.Operation.SUBMIT,
                AutomationPolicy.Operation.DELETE}) {
            assertFalse("Must remain locally denied: " + operation, policy.isAllowed(operation));
        }
    }

    @Test public void ordinaryOperationsAreNotBlockedByTheSensitiveActionDenyList() {
        assertTrue(policy.isAllowed(AutomationPolicy.Operation.OBSERVE));
        assertTrue(policy.isAllowed(AutomationPolicy.Operation.NAVIGATE));
        assertTrue(policy.isAllowed(AutomationPolicy.Operation.CLICK));
        assertTrue(policy.isAllowed(AutomationPolicy.Operation.SCROLL));
        assertTrue(policy.isAllowed(AutomationPolicy.Operation.SWIPE));
        assertTrue(policy.isAllowed(AutomationPolicy.Operation.ENTER_TEXT));
        assertFalse(policy.isAllowed(null));
    }
}
