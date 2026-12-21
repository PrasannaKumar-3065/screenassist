package p.integrations.policy;

import p.integrations.api.ActionRequest;
import p.integrations.api.ExecutionContext;
import p.integrations.api.ActionCapability;

public final class ActionPolicy {
    public enum Decision { ALLOW, AWAITING_CONFIRMATION, AUTH_REQUIRED, REJECTED }

    private final ConfirmationPolicy confirmations;

    public ActionPolicy(ConfirmationPolicy confirmations) { this.confirmations = confirmations; }

    public Decision evaluate(ActionRequest request, ActionCapability capability, ExecutionContext context) {
        if (context == null || context.cancellationRequested) return Decision.REJECTED;
        if (context.automationSessionAuthorizedNavigation && context.explicitUserRequest
                && capability.risk == ActionRisk.NAVIGATION && isAutomationNavigation(capability.actionId))
            return Decision.ALLOW;
        switch (capability.risk) {
            case DESTRUCTIVE:
                return Decision.REJECTED;
            case NAVIGATION:
                if (!context.explicitUserRequest) return Decision.REJECTED;
                break;
            case EXTERNAL_READ:
            case EXTERNAL_WRITE:
                if (!capability.authorizationScope.isEmpty()
                        && !context.authorizationScopes.contains(capability.authorizationScope))
                    return Decision.AUTH_REQUIRED;
                break;
            case LOCAL_PREPARATION:
                break;
        }
        boolean needsConfirmation = capability.confirmationRequired || capability.risk == ActionRisk.EXTERNAL_WRITE;
        if (needsConfirmation && !confirmations.isBoundTo(request, context.confirmation))
            return Decision.AWAITING_CONFIRMATION;
        return Decision.ALLOW;
    }

    private static boolean isAutomationNavigation(String id) {
        return "device.launch_app".equals(id)||"device.open_recents".equals(id)
                ||"device.switch_app".equals(id)||"device.home".equals(id)
                ||"device.back".equals(id)||"device.current_app".equals(id);
    }
}
