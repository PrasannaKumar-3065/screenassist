package p.automation.workflow;

public interface AutomationTaskListener {
    void onTaskEvent(AutomationTaskEvent event, AutomationTaskState state, int operationsUsed);
    default void onTaskFinished(AutomationTaskResult result) {}
}
