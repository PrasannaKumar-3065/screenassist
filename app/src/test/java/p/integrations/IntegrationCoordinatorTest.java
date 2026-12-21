package p.integrations;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import p.integrations.api.ActionCapability;
import p.integrations.api.ActionRequest;
import p.integrations.api.ActionResult;
import p.integrations.api.AdapterValidation;
import p.integrations.api.ExecutionContext;
import p.integrations.api.IntegrationAdapter;
import p.integrations.execution.ExecutionState;
import p.integrations.execution.ExecutionStateMachine;
import p.integrations.execution.IntegrationCoordinator;
import p.integrations.policy.ActionRisk;
import p.integrations.policy.ConfirmationPolicy;
import p.integrations.registry.ActionDefinition;
import p.integrations.registry.ActionRegistry;
import p.integrations.registry.ArgumentSpec;
import p.integrations.validation.ValidatedAction;

import static org.junit.Assert.*;

public final class IntegrationCoordinatorTest {
    @Test public void invalidTransitionsAreRejected() {
        ExecutionStateMachine machine = new ExecutionStateMachine();
        assertThrows(IllegalStateException.class, () -> machine.transition(ExecutionState.EXECUTING));
        machine.transition(ExecutionState.VALIDATED);
        machine.transition(ExecutionState.EXECUTING);
        machine.transition(ExecutionState.HANDED_OFF);
        assertThrows(IllegalStateException.class, () -> machine.transition(ExecutionState.COMPLETED));
    }

    @Test public void cancelledActionCannotReachAdapter() {
        MockAdapter adapter = new MockAdapter("test.prepare");
        IntegrationCoordinator coordinator = coordinator(adapter, localRegistry());
        ActionResult result = coordinator.execute(request("test.prepare", "ok"),
                new ExecutionContext(false, true, Collections.emptySet(), Collections.emptySet(), null));
        assertEquals(ActionResult.Status.CANCELLED, result.status);
        assertEquals(0, adapter.executions.get());
    }

    @Test public void duplicateExecutionIsRejected() {
        MockAdapter adapter = new MockAdapter("test.prepare");
        IntegrationCoordinator coordinator = coordinator(adapter, localRegistry());
        ActionRequest request = request("test.prepare", "ok");
        ExecutionContext context = context(false, Collections.emptySet(), null);
        assertEquals(ActionResult.Status.SUCCESS, coordinator.execute(request, context).status);
        assertEquals(ActionResult.Status.REJECTED, coordinator.execute(request, context).status);
        assertEquals(1, adapter.executions.get());
    }

    @Test public void mockAdapterReceivesOnlyValidatedAction() {
        MockAdapter adapter = new MockAdapter("test.prepare");
        IntegrationCoordinator coordinator = coordinator(adapter, localRegistry());
        ActionResult result = coordinator.execute(request("test.prepare", " reviewed "),
                context(false, Collections.emptySet(), null));
        assertEquals(ActionResult.Status.SUCCESS, result.status);
        assertNotNull(adapter.received.get());
        assertEquals("reviewed", adapter.received.get().request().arguments.get("text"));
        assertEquals("test.prepare", adapter.received.get().definitionId());
    }

    @Test public void missingAdapterFailsClosedAsUnavailable() {
        IntegrationCoordinator coordinator = coordinator(null, localRegistry());
        ActionResult result = coordinator.execute(request("test.prepare", "ok"),
                context(false, Collections.emptySet(), null));
        assertEquals(ActionResult.Status.UNAVAILABLE, result.status);
    }

    @Test public void plannedDefaultActionIsUnavailable() {
        IntegrationCoordinator coordinator = new IntegrationCoordinator(ActionRegistry.plannedDefaults(),
                Collections.emptyList(), new ConfirmationPolicy());
        ActionRequest request = new ActionRequest(1, "gmail.search_messages", UUID.randomUUID().toString(),
                Collections.singletonMap("query", "from:example"), Collections.emptyList());
        ActionResult result = coordinator.execute(request, context(false, Collections.singleton("gmail.readonly"), null));
        assertEquals(ActionResult.Status.UNAVAILABLE, result.status);
        assertEquals(ExecutionState.UNAVAILABLE, coordinator.stateFor(request.executionId));
    }

    @Test public void unknownActionIsRejectedWithoutAdapterExecution() {
        MockAdapter adapter = new MockAdapter("test.prepare");
        IntegrationCoordinator coordinator = coordinator(adapter, localRegistry());
        ActionRequest request = new ActionRequest(1, "shell.execute", UUID.randomUUID().toString(),
                Collections.singletonMap("command", "whoami"), Collections.emptyList());
        assertEquals(ActionResult.Status.REJECTED, coordinator.execute(request, ExecutionContext.empty()).status);
        assertEquals(0, adapter.executions.get());
    }

    @Test public void noAuthorizationReturnsAuthRequired() {
        ActionCapability capability = new ActionCapability("test.read", "test", ActionRisk.EXTERNAL_READ,
                ActionCapability.Availability.AVAILABLE, "test.read", false);
        ActionDefinition definition = new ActionDefinition(capability,
                Collections.singletonMap("query", ArgumentSpec.requiredString(40)), false);
        ActionRegistry registry = ActionRegistry.builder().register(definition).build();
        MockAdapter adapter = new MockAdapter("test.read");
        IntegrationCoordinator coordinator = coordinator(adapter, registry);
        ActionRequest request = new ActionRequest(1, "test.read", UUID.randomUUID().toString(),
                Collections.singletonMap("query", "find"), Collections.emptyList());
        assertEquals(ActionResult.Status.AUTH_REQUIRED, coordinator.execute(request, ExecutionContext.empty()).status);
        assertEquals(0, adapter.executions.get());
    }

    @Test public void changedArgumentsCannotReuseConfirmationAtCoordinator() {
        ConfirmationPolicy confirmations = new ConfirmationPolicy();
        ActionCapability capability = new ActionCapability("test.write", "test", ActionRisk.EXTERNAL_WRITE,
                ActionCapability.Availability.AVAILABLE, "test.write", true);
        ActionDefinition definition = new ActionDefinition(capability,
                Collections.singletonMap("text", ArgumentSpec.requiredString(100)), false);
        ActionRegistry registry = ActionRegistry.builder().register(definition).build();
        MockAdapter adapter = new MockAdapter("test.write");
        IntegrationCoordinator coordinator = new IntegrationCoordinator(registry, Collections.singletonList(adapter), confirmations);
        ActionRequest approved = new ActionRequest(1, "test.write", UUID.randomUUID().toString(),
                Collections.singletonMap("text", "first"), Collections.emptyList());
        ConfirmationPolicy.Confirmation token = confirmations.confirmAfterUserInteraction(approved, true);
        ActionRequest changed = new ActionRequest(1, "test.write", UUID.randomUUID().toString(),
                Collections.singletonMap("text", "second"), Collections.emptyList());
        ExecutionContext context = new ExecutionContext(true, false, Collections.singleton("test.write"), Collections.emptySet(), token);
        assertEquals(ActionResult.Status.AWAITING_CONFIRMATION, coordinator.execute(changed, context).status);
        assertEquals(0, adapter.executions.get());
    }

    @Test public void exactConfirmationAllowsOnlyOneExternalWrite() {
        ConfirmationPolicy confirmations = new ConfirmationPolicy();
        ActionCapability capability = new ActionCapability("test.write", "test", ActionRisk.EXTERNAL_WRITE,
                ActionCapability.Availability.AVAILABLE, "test.write", true);
        ActionDefinition definition = new ActionDefinition(capability,
                Collections.singletonMap("text", ArgumentSpec.requiredString(100)), false);
        ActionRegistry registry = ActionRegistry.builder().register(definition).build();
        MockAdapter adapter = new MockAdapter("test.write");
        IntegrationCoordinator coordinator = new IntegrationCoordinator(registry, Collections.singletonList(adapter), confirmations);
        ActionRequest request = new ActionRequest(1, "test.write", UUID.randomUUID().toString(),
                Collections.singletonMap("text", "approved"), Collections.emptyList());
        ConfirmationPolicy.Confirmation token = confirmations.confirmAfterUserInteraction(request, true);
        ExecutionContext context = new ExecutionContext(true, false, Collections.singleton("test.write"), Collections.emptySet(), token);
        assertEquals(ActionResult.Status.SUCCESS, coordinator.execute(request, context).status);
        assertEquals(ActionResult.Status.REJECTED, coordinator.execute(request, context).status);
        ActionRequest secondRequest = new ActionRequest(1, "test.write", UUID.randomUUID().toString(),
                Collections.singletonMap("text", "approved"), Collections.emptyList());
        ExecutionContext replayedToken = new ExecutionContext(true, false, Collections.singleton("test.write"), Collections.emptySet(), token);
        assertEquals(ActionResult.Status.AWAITING_CONFIRMATION, coordinator.execute(secondRequest, replayedToken).status);
        ConfirmationPolicy.Confirmation secondToken = confirmations.confirmAfterUserInteraction(secondRequest, true);
        ExecutionContext freshApproval = new ExecutionContext(true, false, Collections.singleton("test.write"), Collections.emptySet(), secondToken);
        assertEquals(ActionResult.Status.SUCCESS, coordinator.execute(secondRequest, freshApproval).status);
        assertEquals(2, adapter.executions.get());
    }

    @Test public void navigationConfirmationCannotBeReplayedWithANewExecutionId() {
        ConfirmationPolicy confirmations = new ConfirmationPolicy();
        ActionRegistry registry = ActionRegistry.androidIntentDefaults();
        MockAdapter adapter = new MockAdapter("share.text");
        IntegrationCoordinator coordinator = new IntegrationCoordinator(registry, Collections.singletonList(adapter), confirmations);
        ActionRequest first = ActionRequest.create(1, "share.text", Collections.singletonMap("text", "reviewed"), Collections.emptyList());
        ConfirmationPolicy.Confirmation token = confirmations.confirmAfterUserInteraction(first, true);
        ExecutionContext approved = new ExecutionContext(true, false, Collections.emptySet(), Collections.emptySet(), token);
        assertEquals(ActionResult.Status.SUCCESS, coordinator.execute(first, approved).status);
        ActionRequest second = ActionRequest.create(1, "share.text", Collections.singletonMap("text", "reviewed"), Collections.emptyList());
        assertEquals(ActionResult.Status.AWAITING_CONFIRMATION, coordinator.execute(second, approved).status);
        assertEquals(1, adapter.executions.get());
        assertEquals(ActionResult.Status.SUCCESS, coordinator.execute(second,
                new ExecutionContext(true, false, Collections.emptySet(), Collections.emptySet(),
                        confirmations.confirmAfterUserInteraction(second, true))).status);
        assertEquals(2, adapter.executions.get());
    }

    @Test public void handedOffRemainsDistinctFromCompleted() {
        MockAdapter adapter = new MockAdapter("test.prepare");
        adapter.result = ActionResult.of(ActionResult.Status.HANDED_OFF, "Opened the destination.");
        IntegrationCoordinator coordinator = coordinator(adapter, localRegistry());
        ActionRequest request = request("test.prepare", "ok");
        ActionResult result = coordinator.execute(request, context(false, Collections.emptySet(), null));
        assertEquals(ActionResult.Status.HANDED_OFF, result.status);
        assertEquals(ExecutionState.HANDED_OFF, coordinator.stateFor(request.executionId));
        assertThrows(IllegalStateException.class, () -> {
            ExecutionStateMachine machine = new ExecutionStateMachine();
            machine.transition(ExecutionState.VALIDATED);
            machine.transition(ExecutionState.EXECUTING);
            machine.transition(ExecutionState.HANDED_OFF);
            machine.transition(ExecutionState.COMPLETED);
        });
    }

    @Test public void malformedProposalNeverReachesAdapter() {
        MockAdapter adapter = new MockAdapter("test.prepare");
        IntegrationCoordinator coordinator = coordinator(adapter, localRegistry());
        assertEquals(ActionResult.Status.REJECTED, coordinator.handleJson("not json", ExecutionContext.empty()).status);
        assertEquals(0, adapter.executions.get());
    }

    @Test public void activeAutomationAuthorizationSkipsConfirmationForRegisteredNavigationOnly() {
        ActionRegistry registry = ActionRegistry.androidIntentDefaults();
        MockAdapter navigation = new MockAdapter("device.current_app");
        MockAdapter share = new MockAdapter("share.text");
        IntegrationCoordinator coordinator = new IntegrationCoordinator(registry,
                Arrays.asList(navigation, share), new ConfirmationPolicy());
        ExecutionContext taskContext = new ExecutionContext(true, false, Collections.emptySet(),
                Collections.emptySet(), null, true);

        ActionRequest currentApp = ActionRequest.create(1, "device.current_app", Collections.emptyMap(), Collections.emptyList());
        assertEquals(ActionResult.Status.SUCCESS, coordinator.execute(currentApp, taskContext).status);
        ActionRequest shareText = ActionRequest.create(1, "share.text", Collections.singletonMap("text", "reviewed"), Collections.emptyList());
        assertEquals(ActionResult.Status.AWAITING_CONFIRMATION, coordinator.execute(shareText, taskContext).status);
        assertEquals(1, navigation.executions.get());
        assertEquals(0, share.executions.get());
    }

    private static IntegrationCoordinator coordinator(MockAdapter adapter, ActionRegistry registry) {
        return new IntegrationCoordinator(registry, adapter == null ? Collections.emptyList() : Collections.singletonList(adapter), new ConfirmationPolicy());
    }

    private static ActionRegistry localRegistry() {
        ActionDefinition definition = new ActionDefinition(new ActionCapability("test.prepare", "test-only", ActionRisk.LOCAL_PREPARATION,
                ActionCapability.Availability.AVAILABLE, "", false),
                Collections.singletonMap("text", ArgumentSpec.requiredString(100)), false);
        return ActionRegistry.builder().register(definition).build();
    }

    private static ActionRequest request(String id, String text) {
        return new ActionRequest(1, id, UUID.randomUUID().toString(), Collections.singletonMap("text", text), Collections.emptyList());
    }

    private static ExecutionContext context(boolean user, Set<String> scopes, ConfirmationPolicy.Confirmation confirmation) {
        return new ExecutionContext(user, false, scopes, Collections.emptySet(), confirmation);
    }

    private static final class MockAdapter implements IntegrationAdapter {
        final String actionId;
        final AtomicInteger executions = new AtomicInteger();
        final AtomicReference<ValidatedAction> received = new AtomicReference<>();
        ActionResult result = ActionResult.of(ActionResult.Status.SUCCESS, "Prepared locally.");

        MockAdapter(String actionId) { this.actionId = actionId; }
        @Override public String adapterId() { return "test.adapter." + actionId; }
        @Override public Set<String> supportedActionIds() { return Collections.singleton(actionId); }
        @Override public AdapterValidation validate(ActionRequest request, ActionDefinition definition, ExecutionContext context) {
            return AdapterValidation.accepted();
        }
        @Override public ActionResult execute(ValidatedAction action, ExecutionContext context) {
            executions.incrementAndGet();
            received.set(action);
            return result;
        }
    }
}
