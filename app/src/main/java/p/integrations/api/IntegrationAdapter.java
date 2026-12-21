package p.integrations.api;

import p.integrations.registry.ActionDefinition;
import p.integrations.validation.ValidatedAction;

import java.util.Set;

/** Adapter contract contains no Android, Google client, network, UI, or OS integration types. */
public interface IntegrationAdapter extends ActionExecutor {
    String adapterId();
    Set<String> supportedActionIds();
    AdapterValidation validate(ActionRequest request, ActionDefinition definition, ExecutionContext context);
}
