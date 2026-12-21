package p.integrations;

import org.junit.Test;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import p.integrations.api.ActionCapability;
import p.integrations.api.ActionRequest;
import p.integrations.api.ActionSourceReference;
import p.integrations.api.ExecutionContext;
import p.integrations.planning.ActionResponseParser;
import p.integrations.policy.ActionRisk;
import p.integrations.policy.ActionPolicy;
import p.integrations.policy.ConfirmationPolicy;
import p.integrations.registry.ActionDefinition;
import p.integrations.registry.ActionRegistry;
import p.integrations.registry.ArgumentSpec;
import p.integrations.validation.ActionValidator;
import p.integrations.validation.ValidationResult;

import static org.junit.Assert.*;

public final class ActionValidationPolicyTest {
    @Test public void unknownActionIsRejected() {
        ValidationResult result = new ActionValidator(ActionRegistry.plannedDefaults())
                .validate(request("missing.action", Collections.emptyMap()), Collections.emptySet());
        assertEquals(ValidationResult.Code.UNKNOWN_ACTION, result.code);
    }

    @Test public void duplicateRegistryRegistrationIsRejected() {
        ActionRegistry.Builder builder = ActionRegistry.builder();
        ActionDefinition definition = definition("test.action", ActionRisk.LOCAL_PREPARATION,
                ActionCapability.Availability.AVAILABLE, "", false, schemas("value", ArgumentSpec.requiredString(30)));
        builder.register(definition);
        assertThrows(IllegalArgumentException.class, () -> builder.register(definition));
    }

    @Test public void registryBuilderCannotChangeAfterBuild() {
        ActionRegistry.Builder builder = ActionRegistry.builder();
        builder.build();
        assertThrows(IllegalStateException.class, () -> builder.register(definition("test.other", ActionRisk.LOCAL_PREPARATION,
                ActionCapability.Availability.AVAILABLE, "", false, Collections.emptyMap())));
    }

    @Test public void missingRequiredArgumentIsRejected() {
        ValidationResult result = validator("test.action", ActionRisk.LOCAL_PREPARATION, "", false,
                schemas("value", ArgumentSpec.requiredString(30))).validate(request("test.action", Collections.emptyMap()), Collections.emptySet());
        assertEquals(ValidationResult.Code.MISSING_ARGUMENT, result.code);
    }

    @Test public void unknownArgumentIsRejected() {
        ValidationResult result = validator("test.action", ActionRisk.LOCAL_PREPARATION, "", false,
                schemas("value", ArgumentSpec.requiredString(30))).validate(request("test.action", fields("value", "ok", "other", true)), Collections.emptySet());
        assertEquals(ValidationResult.Code.UNKNOWN_ARGUMENT, result.code);
    }

    @Test public void incorrectArgumentTypeIsRejected() {
        ValidationResult result = validator("test.action", ActionRisk.LOCAL_PREPARATION, "", false,
                schemas("value", ArgumentSpec.requiredString(30))).validate(request("test.action", fields("value", 12)), Collections.emptySet());
        assertEquals(ValidationResult.Code.INVALID_TYPE, result.code);
    }

    @Test public void oversizedStringArgumentIsRejected() {
        ValidationResult result = validator("test.action", ActionRisk.LOCAL_PREPARATION, "", false,
                schemas("value", ArgumentSpec.requiredString(3))).validate(request("test.action", fields("value", "four")), Collections.emptySet());
        assertEquals(ValidationResult.Code.LIMIT_EXCEEDED, result.code);
    }

    @Test public void trimsAndNormalizesStringsBeforeValidation() {
        ValidationResult result = validator("test.action", ActionRisk.LOCAL_PREPARATION, "", false,
                schemas("value", ArgumentSpec.requiredString(30))).validate(request("test.action", fields("value", "  value  ")), Collections.emptySet());
        assertTrue(result.isValid());
        assertEquals("value", result.action.request().arguments.get("value"));
    }

    @Test public void rejectsMalformedAndNonHttpsUrls() {
        ActionValidator validator = new ActionValidator(ActionRegistry.plannedDefaults());
        assertEquals(ValidationResult.Code.INVALID_VALUE,
                validator.validate(request("browser.open_url", fields("url", "javascript:alert(1)")), Collections.emptySet()).code);
        assertEquals(ValidationResult.Code.INVALID_VALUE,
                validator.validate(request("browser.open_url", fields("url", "https://user:pass@example.org")), Collections.emptySet()).code);
        assertEquals(ValidationResult.Code.INVALID_VALUE,
                validator.validate(request("browser.open_url", fields("url", "https://example.org:99999")), Collections.emptySet()).code);
    }

    @Test public void sourceReferencesMustMatchLocallyAllowedProvenance() {
        ActionSourceReference source = new ActionSourceReference(ActionSourceReference.Type.DOCUMENT_CHUNK, UUID.randomUUID().toString());
        ActionDefinition definition = definition("test.action", ActionRisk.LOCAL_PREPARATION,
                ActionCapability.Availability.AVAILABLE, "", false, schemas("value", ArgumentSpec.requiredString(30)), true);
        ActionValidator validator = new ActionValidator(ActionRegistry.builder().register(definition).build());
        assertEquals(ValidationResult.Code.INVALID_SOURCE_REFERENCE,
                validator.validate(request("test.action", fields("value", "ok"), source), Collections.emptySet()).code);
        assertTrue(validator.validate(request("test.action", fields("value", "ok"), source), Collections.singleton(source)).isValid());
    }

    @Test public void rejectsSourceRefsForActionThatDoesNotAcceptThem() {
        ActionSourceReference source = new ActionSourceReference(ActionSourceReference.Type.MEMORY, UUID.randomUUID().toString());
        ValidationResult result = validator("test.action", ActionRisk.LOCAL_PREPARATION, "", false,
                schemas("value", ArgumentSpec.requiredString(30))).validate(request("test.action", fields("value", "ok"), source), Collections.singleton(source));
        assertEquals(ValidationResult.Code.INVALID_SOURCE_REFERENCE, result.code);
    }

    @Test public void externalWriteNeedsConfirmationBoundToExactNormalizedRequest() {
        ConfirmationPolicy confirmations = new ConfirmationPolicy();
        ActionPolicy policy = new ActionPolicy(confirmations);
        ActionCapability capability = new ActionCapability("test.write", "test", ActionRisk.EXTERNAL_WRITE,
                ActionCapability.Availability.AVAILABLE, "test.write", true);
        ActionRequest original = request("test.write", fields("value", "A"));
        ConfirmationPolicy.Confirmation token = confirmations.confirmAfterUserInteraction(original, true);
        ActionRequest changed = new ActionRequest(1, "test.write", UUID.randomUUID().toString(), fields("value", "B"), Collections.emptyList());
        ExecutionContext changedContext = context(false, Collections.singleton("test.write"), Collections.emptySet(), token);
        assertEquals(ActionPolicy.Decision.AWAITING_CONFIRMATION, policy.evaluate(changed, capability, changedContext));
        assertEquals(ActionPolicy.Decision.ALLOW, policy.evaluate(original, capability,
                context(false, Collections.singleton("test.write"), Collections.emptySet(), token)));
    }

    @Test public void confirmationCannotBeCreatedWithoutPositiveUserAction() {
        ConfirmationPolicy policy = new ConfirmationPolicy();
        assertThrows(IllegalArgumentException.class, () -> policy.confirmAfterUserInteraction(request("test.write", fields("value", "x")), false));
    }

    @Test public void confirmationExpiresAfterBoundedReviewWindow() {
        java.util.concurrent.atomic.AtomicLong now = new java.util.concurrent.atomic.AtomicLong(1000L);
        ConfirmationPolicy policy = new ConfirmationPolicy(now::get);
        ActionRequest request = request("test.write", fields("value", "approved"));
        ConfirmationPolicy.Confirmation confirmation = policy.confirmAfterUserInteraction(request, true);
        assertTrue(policy.isBoundTo(request, confirmation));
        now.addAndGet(ConfirmationPolicy.CONFIRMATION_TTL_MILLIS + 1);
        assertFalse(policy.isBoundTo(request, confirmation));
    }

    @Test public void sourceReferenceRequiresCanonicalUuid() {
        assertThrows(IllegalArgumentException.class, () -> new ActionSourceReference(
                ActionSourceReference.Type.DOCUMENT_CHUNK, "1-1-1-1-1"));
    }

    @Test public void externalReadNeedsAuthorizationScope() {
        ActionCapability capability = new ActionCapability("test.read", "test", ActionRisk.EXTERNAL_READ,
                ActionCapability.Availability.AVAILABLE, "provider.read", false);
        ActionPolicy policy = new ActionPolicy(new ConfirmationPolicy());
        assertEquals(ActionPolicy.Decision.AUTH_REQUIRED, policy.evaluate(request("test.read", Collections.emptyMap()), capability, ExecutionContext.empty()));
    }

    @Test public void destructiveRiskIsDeniedEvenWithAuthorizationAndConfirmation() {
        ConfirmationPolicy confirmations = new ConfirmationPolicy();
        ActionRequest request = request("test.delete", Collections.emptyMap());
        ActionCapability capability = new ActionCapability("test.delete", "test", ActionRisk.DESTRUCTIVE,
                ActionCapability.Availability.AVAILABLE, "delete.scope", true);
        ExecutionContext context = context(true, Collections.singleton("delete.scope"), Collections.emptySet(),
                confirmations.confirmAfterUserInteraction(request, true));
        assertEquals(ActionPolicy.Decision.REJECTED, new ActionPolicy(confirmations).evaluate(request, capability, context));
    }

    @Test public void plannedDefaultActionsAreNotAvailableForExecution() {
        for (String id : new String[]{"email.compose", "maps.directions", "browser.open_url", "phone.dial", "share.text",
                "share.document", "document.open", "calendar.create_event", "gmail.create_draft", "gmail.search_messages", "gmail.send_message"}) {
            assertEquals(id, ActionCapability.Availability.PLANNED, ActionRegistry.plannedDefaults().find(id).capability.availability);
        }
    }

    private static ActionValidator validator(String id, ActionRisk risk, String scope, boolean confirm,
                                             Map<String, ArgumentSpec> args) {
        return new ActionValidator(ActionRegistry.builder().register(definition(id, risk,
                ActionCapability.Availability.AVAILABLE, scope, confirm, args)).build());
    }

    private static ActionDefinition definition(String id, ActionRisk risk, ActionCapability.Availability availability,
                                               String scope, boolean confirm, Map<String, ArgumentSpec> args) {
        return definition(id, risk, availability, scope, confirm, args, false);
    }

    private static ActionDefinition definition(String id, ActionRisk risk, ActionCapability.Availability availability,
                                               String scope, boolean confirm, Map<String, ArgumentSpec> args, boolean allowSources) {
        return new ActionDefinition(new ActionCapability(id, "test capability", risk, availability, scope, confirm), args, allowSources);
    }

    private static ActionRequest request(String id, Map<String, ?> args, ActionSourceReference... refs) {
        return new ActionRequest(1, id, UUID.randomUUID().toString(), args, java.util.Arrays.asList(refs));
    }

    private static ExecutionContext context(boolean user, Set<String> scopes, Set<ActionSourceReference> sources,
                                            ConfirmationPolicy.Confirmation confirmation) {
        return new ExecutionContext(user, false, scopes, sources, confirmation);
    }

    private static Map<String, Object> fields(Object... args) {
        LinkedHashMap<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i += 2) result.put((String) args[i], args[i + 1]);
        return result;
    }

    private static Map<String, ArgumentSpec> schemas(Object... args) {
        LinkedHashMap<String, ArgumentSpec> result = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i += 2) result.put((String) args[i], (ArgumentSpec) args[i + 1]);
        return result;
    }
}
