package p.integrations.execution;

import p.integrations.api.ActionRequest;
import p.integrations.api.ActionResult;
import p.integrations.api.AdapterValidation;
import p.integrations.api.ExecutionContext;
import p.integrations.api.IntegrationAdapter;
import p.integrations.planning.ActionProposal;
import p.integrations.planning.ActionResponseParser;
import p.integrations.policy.ActionPolicy;
import p.integrations.policy.ConfirmationPolicy;
import p.integrations.registry.ActionDefinition;
import p.integrations.registry.ActionRegistry;
import p.integrations.validation.ActionValidator;
import p.integrations.validation.ValidatedAction;
import p.integrations.validation.ValidationResult;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** IE-0 orchestration boundary. The default production registry has no executable capabilities. */
public final class IntegrationCoordinator {
    private final ActionRegistry registry;
    private final ActionValidator validator;
    private final ActionPolicy policy;
    private final ConfirmationPolicy confirmations;
    private final Map<String, IntegrationAdapter> adaptersByAction;
    private final ActionResponseParser parser = new ActionResponseParser();
    private final Set<String> executingOrExecuted = ConcurrentHashMap.newKeySet();
    private final Map<String, ExecutionState> lastStates = new ConcurrentHashMap<>();
    private final Object executionLock = new Object();

    public IntegrationCoordinator(ActionRegistry registry, Collection<IntegrationAdapter> adapters,
                                   ConfirmationPolicy confirmations) {
        this.registry = registry;
        this.validator = new ActionValidator(registry);
        this.confirmations = confirmations;
        this.policy = new ActionPolicy(confirmations);
        HashMap<String, IntegrationAdapter> mapped = new HashMap<>();
        HashSet<String> adapterIds = new HashSet<>();
        for (IntegrationAdapter adapter : adapters) {
            if (adapter == null || adapter.adapterId() == null || adapter.adapterId().trim().isEmpty())
                throw new IllegalArgumentException("Adapters must have an application-defined identity.");
            if (!adapterIds.add(adapter.adapterId())) throw new IllegalArgumentException("Duplicate adapter identity.");
            for (String actionId : adapter.supportedActionIds()) {
                if (registry.find(actionId) == null) throw new IllegalArgumentException("Adapter supports an unregistered action.");
                if (mapped.putIfAbsent(actionId, adapter) != null) throw new IllegalArgumentException("Multiple adapters claim one action.");
            }
        }
        this.adaptersByAction = Collections.unmodifiableMap(mapped);
    }

    public ActionResult handleJson(String raw, ExecutionContext context) {
        final ActionProposal proposal;
        try { proposal = parser.parse(raw); }
        catch (RuntimeException e) { return ActionResult.of(ActionResult.Status.REJECTED, "Action proposal is malformed or unsupported."); }
        return execute(proposal.toRequest(), context);
    }

    public ActionResult execute(ActionRequest request, ExecutionContext suppliedContext) {
        if (request == null) return ActionResult.of(ActionResult.Status.REJECTED, "Action request is missing.");
        ExecutionStateMachine machine = new ExecutionStateMachine();
        ExecutionContext context = suppliedContext == null ? ExecutionContext.empty() : suppliedContext;
        if (context.cancellationRequested) return finish(request, machine, ExecutionState.CANCELLED,
                ActionResult.Status.CANCELLED, "Action was cancelled.");

        ActionDefinition definition = registry.find(request.actionId);
        if (definition == null) return finish(request, machine, ExecutionState.FAILED,
                ActionResult.Status.REJECTED, "Action is not registered.");

        ValidationResult validation = validator.validate(request, context.allowedSourceReferences);
        if (!validation.isValid()) return finish(request, machine, ExecutionState.FAILED,
                ActionResult.Status.REJECTED, validation.message);
        ValidatedAction action = validation.action;
        machine.transition(ExecutionState.VALIDATED);

        if (definition.capability.availability != p.integrations.api.ActionCapability.Availability.AVAILABLE)
            return finish(request, machine, ExecutionState.UNAVAILABLE, ActionResult.Status.UNAVAILABLE,
                    "This capability is planned but is not implemented.");

        ActionPolicy.Decision decision = policy.evaluate(action.request(), definition.capability, context);
        if (decision == ActionPolicy.Decision.REJECTED)
            return finish(request, machine, ExecutionState.FAILED, ActionResult.Status.REJECTED,
                    "Application policy does not allow this action.");
        if (decision == ActionPolicy.Decision.AUTH_REQUIRED)
            return finish(request, machine, ExecutionState.AUTH_REQUIRED, ActionResult.Status.AUTH_REQUIRED,
                    "Authorization is required before this action can run.");
        if (decision == ActionPolicy.Decision.AWAITING_CONFIRMATION) {
            machine.transition(ExecutionState.AWAITING_CONFIRMATION);
            remember(request, machine);
            return ActionResult.of(ActionResult.Status.AWAITING_CONFIRMATION,
                    "Review and explicitly confirm this exact action before execution.");
        }

        IntegrationAdapter adapter = adaptersByAction.get(request.actionId);
        if (adapter == null) return finish(request, machine, ExecutionState.UNAVAILABLE,
                ActionResult.Status.UNAVAILABLE, "No application adapter is available for this action.");

        AdapterValidation adapterValidation;
        try { adapterValidation = adapter.validate(action.request(), definition, context); }
        catch (RuntimeException e) { return finish(request, machine, ExecutionState.FAILED,
                ActionResult.Status.REJECTED, "Adapter validation failed safely."); }
        if (adapterValidation == null || !adapterValidation.valid)
            return finish(request, machine, ExecutionState.FAILED, ActionResult.Status.REJECTED,
                    adapterValidation == null ? "Adapter validation failed safely." : adapterValidation.message);

        synchronized (executionLock) {
            if (executingOrExecuted.contains(request.executionId))
                return finish(request, machine, ExecutionState.FAILED, ActionResult.Status.REJECTED,
                        "This action request has already been executed.");
            boolean sessionNavigationAuthorized=context.automationSessionAuthorizedNavigation&&context.explicitUserRequest
                    && definition.capability.risk==p.integrations.policy.ActionRisk.NAVIGATION
                    && isAutomationNavigation(request.actionId);
            boolean requiresConfirmation = !sessionNavigationAuthorized && (definition.capability.confirmationRequired
                    || definition.capability.risk == p.integrations.policy.ActionRisk.EXTERNAL_WRITE);
            if (requiresConfirmation && !confirmations.consume(action.request(), context.confirmation))
                return finish(request, machine, ExecutionState.FAILED, ActionResult.Status.AWAITING_CONFIRMATION,
                        "A fresh confirmation is required for this action.");
            executingOrExecuted.add(request.executionId);
        }

        machine.transition(ExecutionState.EXECUTING);
        remember(request, machine);
        ActionResult result;
        try { result = adapter.execute(action, context); }
        catch (RuntimeException e) {
            return finish(request, machine, ExecutionState.FAILED, ActionResult.Status.FAILED,
                    "The application adapter failed.");
        }
        if (result == null) return finish(request, machine, ExecutionState.FAILED,
                ActionResult.Status.FAILED, "The application adapter returned no result.");
        switch (result.status) {
            case SUCCESS:
                machine.transition(ExecutionState.COMPLETED);
                break;
            case HANDED_OFF:
                machine.transition(ExecutionState.HANDED_OFF);
                break;
            case CANCELLED:
                machine.transition(ExecutionState.CANCELLED);
                break;
            case UNAVAILABLE:
                machine.transition(ExecutionState.UNAVAILABLE);
                break;
            case AUTH_REQUIRED:
                machine.transition(ExecutionState.AUTH_REQUIRED);
                break;
            case AWAITING_CONFIRMATION:
                machine.transition(ExecutionState.FAILED);
                remember(request, machine);
                return ActionResult.of(ActionResult.Status.FAILED,
                        "Adapter returned an invalid post-execution confirmation state.");
            case NEEDS_USER_INPUT:
                machine.transition(ExecutionState.FAILED);
                break;
            case FAILED:
            case REJECTED:
                machine.transition(ExecutionState.FAILED);
                break;
        }
        remember(request, machine);
        return result;
    }

    private static boolean isAutomationNavigation(String id) {
        return "device.launch_app".equals(id)||"device.open_recents".equals(id)
                ||"device.switch_app".equals(id)||"device.home".equals(id)
                ||"device.back".equals(id)||"device.current_app".equals(id);
    }

    public ExecutionState stateFor(String executionId) { return lastStates.get(executionId); }

    private ActionResult finish(ActionRequest request, ExecutionStateMachine machine,
                                ExecutionState state, ActionResult.Status status, String message) {
        if (machine.current() != state) machine.transition(state);
        remember(request, machine);
        return ActionResult.of(status, message);
    }

    private void remember(ActionRequest request, ExecutionStateMachine machine) {
        lastStates.put(request.executionId, machine.current());
    }
}
