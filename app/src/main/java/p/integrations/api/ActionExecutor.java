package p.integrations.api;

import p.integrations.validation.ValidatedAction;

public interface ActionExecutor {
    ActionResult execute(ValidatedAction action, ExecutionContext context);
}
