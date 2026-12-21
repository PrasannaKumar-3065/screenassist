package p.integrations.validation;

import p.integrations.api.ActionRequest;
import p.integrations.api.ActionSourceReference;
import p.integrations.registry.ActionDefinition;
import p.integrations.registry.ActionRegistry;

import java.util.Collections;
import java.util.Set;

public final class ActionValidator {
    private final ActionRegistry registry;

    public ActionValidator(ActionRegistry registry) { this.registry = registry; }

    public ValidationResult validate(ActionRequest request, Set<ActionSourceReference> allowedSources) {
        if (request == null) return ValidationResult.invalid(ValidationResult.Code.INVALID_VALUE, "Action request is missing.");
        if (request.schemaVersion != ActionRequest.CURRENT_SCHEMA_VERSION)
            return ValidationResult.invalid(ValidationResult.Code.UNSUPPORTED_VERSION, "Action schema version is not supported.");
        ActionDefinition definition = registry.find(request.actionId);
        if (definition == null) return ValidationResult.invalid(ValidationResult.Code.UNKNOWN_ACTION, "Action is not registered.");
        if (!definition.allowSourceReferences && !request.sourceReferences.isEmpty())
            return ValidationResult.invalid(ValidationResult.Code.INVALID_SOURCE_REFERENCE, "This action does not accept source references.");
        Set<ActionSourceReference> allow = allowedSources == null ? Collections.emptySet() : allowedSources;
        for (ActionSourceReference reference : request.sourceReferences)
            if (!allow.contains(reference))
                return ValidationResult.invalid(ValidationResult.Code.INVALID_SOURCE_REFERENCE, "Action refers to a source that was not supplied to this request.");
        try {
            java.util.Map<String, Object> normalized = ArgumentValidator.normalize(request.arguments, definition.arguments);
            ActionRequest safeRequest = new ActionRequest(request.schemaVersion, request.actionId,
                    request.executionId, normalized, request.sourceReferences);
            return ValidationResult.valid(new ValidatedAction(safeRequest, definition.capability.actionId));
        } catch (ArgumentValidator.ValidationException e) {
            return ValidationResult.invalid(e.code, e.getMessage());
        } catch (IllegalArgumentException e) {
            return ValidationResult.invalid(ValidationResult.Code.LIMIT_EXCEEDED, "Action arguments exceed safe limits.");
        }
    }
}
