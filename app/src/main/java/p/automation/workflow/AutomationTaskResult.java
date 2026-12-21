package p.automation.workflow;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class AutomationTaskResult {
    public final String taskId, answer;
    public final AutomationTaskState state;
    public final int operationsUsed;
    public final List<AutomationTaskEvent> events;
    public AutomationTaskResult(String taskId,String answer,AutomationTaskState state,int operationsUsed,List<AutomationTaskEvent> events){
        this.taskId=taskId;this.answer=answer==null?"":answer;this.state=state;this.operationsUsed=operationsUsed;
        this.events=Collections.unmodifiableList(new ArrayList<>(events));
    }
}
