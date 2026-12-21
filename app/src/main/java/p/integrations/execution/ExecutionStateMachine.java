package p.integrations.execution;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

/** Deterministic per-request state machine. Terminal states cannot be re-entered or advanced. */
public final class ExecutionStateMachine {
    private static final Map<ExecutionState, EnumSet<ExecutionState>> ALLOWED = transitions();
    private final List<ExecutionState> history = new ArrayList<>(Collections.singletonList(ExecutionState.PROPOSED));

    public synchronized ExecutionState current() { return history.get(history.size() - 1); }
    public synchronized List<ExecutionState> history() { return Collections.unmodifiableList(new ArrayList<>(history)); }

    public synchronized void transition(ExecutionState next) {
        ExecutionState current = current();
        EnumSet<ExecutionState> allowed = ALLOWED.get(current);
        if (allowed == null || !allowed.contains(next))
            throw new IllegalStateException("Invalid execution transition: " + current + " -> " + next);
        history.add(next);
    }

    private static Map<ExecutionState, EnumSet<ExecutionState>> transitions() {
        EnumMap<ExecutionState, EnumSet<ExecutionState>> map = new EnumMap<>(ExecutionState.class);
        map.put(ExecutionState.PROPOSED, EnumSet.of(ExecutionState.VALIDATED, ExecutionState.FAILED,
                ExecutionState.CANCELLED, ExecutionState.UNAVAILABLE));
        map.put(ExecutionState.VALIDATED, EnumSet.of(ExecutionState.AWAITING_CONFIRMATION,
                ExecutionState.EXECUTING, ExecutionState.FAILED, ExecutionState.CANCELLED,
                ExecutionState.UNAVAILABLE, ExecutionState.AUTH_REQUIRED));
        map.put(ExecutionState.AWAITING_CONFIRMATION, EnumSet.of(ExecutionState.EXECUTING,
                ExecutionState.FAILED, ExecutionState.CANCELLED, ExecutionState.UNAVAILABLE,
                ExecutionState.AUTH_REQUIRED));
        map.put(ExecutionState.EXECUTING, EnumSet.of(ExecutionState.HANDED_OFF, ExecutionState.COMPLETED,
                ExecutionState.FAILED, ExecutionState.CANCELLED, ExecutionState.UNAVAILABLE,
                ExecutionState.AUTH_REQUIRED));
        return Collections.unmodifiableMap(map);
    }
}
