package p.integrations.registry;

import p.integrations.api.ActionCapability;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public final class ActionDefinition {
    public final ActionCapability capability;
    public final Map<String, ArgumentSpec> arguments;
    public final boolean allowSourceReferences;

    public ActionDefinition(ActionCapability capability, Map<String, ArgumentSpec> arguments,
                            boolean allowSourceReferences) {
        this.capability = Objects.requireNonNull(capability, "capability");
        LinkedHashMap<String, ArgumentSpec> copy = new LinkedHashMap<>();
        for (Map.Entry<String, ArgumentSpec> entry : arguments.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isEmpty() || entry.getValue() == null)
                throw new IllegalArgumentException("Argument definitions must have names and schemas.");
            copy.put(entry.getKey(), entry.getValue());
        }
        this.arguments = Collections.unmodifiableMap(copy);
        this.allowSourceReferences = allowSourceReferences;
    }
}
