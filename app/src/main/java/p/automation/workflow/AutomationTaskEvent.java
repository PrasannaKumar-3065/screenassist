package p.automation.workflow;

import java.util.UUID;

/** Safe, in-memory workflow event. It deliberately has no arbitrary payload field. */
public final class AutomationTaskEvent {
    public enum Type {
        TASK_STARTED, MODEL_PLANNING, TOOL_PROPOSED, TOOL_VALIDATED, TOOL_REJECTED,
        OPERATION_STARTED, HANDOFF_STARTED, DESTINATION_VERIFIED, MANUAL_SELECTION_REQUIRED,
        OPERATION_FAILED, TASK_PAUSED, TASK_RESUMED, TASK_COMPLETED, TASK_CANCELLED,
        TASK_EXPIRED, TASK_NEEDS_USER_INPUT, SCREEN_OBSERVATION_REQUESTED,
        SCREEN_OBSERVATION_CONSENT_APPROVED, SCREEN_OBSERVATION_CONSENT_DENIED,
        SCREEN_OBSERVATION_BLOCKED, SCREEN_OBSERVATION_SENDING, SCREEN_OBSERVATION_DELIVERED
    }
    public final String eventId, taskId, toolId, applicationId, statusCode, summary;
    public final long sequence, timestampMillis;
    public final Type type;

    public AutomationTaskEvent(String taskId, long sequence, long timestampMillis, Type type,
                               String toolId, String applicationId, String statusCode, String summary) {
        this.eventId=UUID.randomUUID().toString(); this.taskId=taskId; this.sequence=sequence;
        this.timestampMillis=timestampMillis; this.type=type; this.toolId=safe(toolId,80);
        this.applicationId=safe(applicationId,80); this.statusCode=safe(statusCode,40);
        this.summary=safe(summary,(int)AutomationTaskLimits.MAX_EVENT_SUMMARY_CHARS);
    }
    private static String safe(String value,int max){
        if(value==null)return "";
        String clean=value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", " ").trim();
        return clean.length()>max?clean.substring(0,max):clean;
    }
}
