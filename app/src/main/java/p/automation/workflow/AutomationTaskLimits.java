package p.automation.workflow;

public final class AutomationTaskLimits {
    public static final int MAX_OPERATIONS = 8;
    public static final long MAX_DURATION_MILLIS = 120_000L;
    public static final int MAX_MODEL_ROUNDS = MAX_OPERATIONS + 1;
    public static final int MAX_EVENT_COUNT = 64;
    public static final long MAX_EVENT_SUMMARY_CHARS = 240;
    public static final int MAX_RESULT_CHARS = 500;
    public static final int MAX_TOOL_ARGUMENT_CHARS = 4096;
    private AutomationTaskLimits() {}
}
