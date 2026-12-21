package p.integrations.api;

import p.integrations.policy.ConfirmationPolicy;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Per-execution facts supplied by trusted app code; contains no Android or provider objects. */
public final class ExecutionContext {
    public final boolean explicitUserRequest;
    public final boolean cancellationRequested;
    public final Set<String> authorizationScopes;
    public final Set<ActionSourceReference> allowedSourceReferences;
    public final ConfirmationPolicy.Confirmation confirmation;
    /** True only for a controller-authorized, bounded navigation step in a started Automation session. */
    public final boolean automationSessionAuthorizedNavigation;

    public ExecutionContext(boolean explicitUserRequest, boolean cancellationRequested,
                            Set<String> authorizationScopes,
                            Set<ActionSourceReference> allowedSourceReferences,
                            ConfirmationPolicy.Confirmation confirmation) {
        this(explicitUserRequest,cancellationRequested,authorizationScopes,allowedSourceReferences,confirmation,false);
    }

    public ExecutionContext(boolean explicitUserRequest, boolean cancellationRequested,
                            Set<String> authorizationScopes,
                            Set<ActionSourceReference> allowedSourceReferences,
                            ConfirmationPolicy.Confirmation confirmation,
                            boolean automationSessionAuthorizedNavigation) {
        this.explicitUserRequest = explicitUserRequest;
        this.cancellationRequested = cancellationRequested;
        this.authorizationScopes = Collections.unmodifiableSet(new HashSet<>(authorizationScopes));
        this.allowedSourceReferences = Collections.unmodifiableSet(new HashSet<>(allowedSourceReferences));
        this.confirmation = confirmation;
        this.automationSessionAuthorizedNavigation=automationSessionAuthorizedNavigation;
    }

    public static ExecutionContext empty() {
        return new ExecutionContext(false, false, Collections.emptySet(), Collections.emptySet(), null,false);
    }
}
