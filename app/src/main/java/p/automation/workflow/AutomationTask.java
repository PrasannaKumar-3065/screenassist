package p.automation.workflow;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import p.ai.CancellationToken;

/** Process-memory task record. The request is not copied into task events or logs. */
public final class AutomationTask {
    public final String id;
    public final long sessionGeneration,startedAtMillis,deadlineMillis;
    public final CancellationToken cancellationToken;
    private AutomationTaskState state=AutomationTaskState.IDLE;
    private int operationsUsed;
    private long sequence;
    private boolean observationConsentGranted,observationConsentDenied;
    private final List<AutomationTaskEvent> events=new ArrayList<>();

    AutomationTask(String id,long generation,long started,long deadline,CancellationToken token){
        this.id=id;this.sessionGeneration=generation;this.startedAtMillis=started;this.deadlineMillis=deadline;this.cancellationToken=token;
    }
    synchronized AutomationTaskState state(){return state;}
    synchronized void state(AutomationTaskState next){state=next;}
    synchronized int operationsUsed(){return operationsUsed;}
    synchronized int countOperation(){return ++operationsUsed;}
    synchronized boolean observationConsentGranted(){return observationConsentGranted;}
    synchronized boolean observationConsentDenied(){return observationConsentDenied;}
    synchronized void grantObservationConsent(){observationConsentGranted=true;observationConsentDenied=false;}
    synchronized void denyObservationConsent(){observationConsentDenied=true;observationConsentGranted=false;}
    synchronized void revokeObservationConsent(){observationConsentGranted=false;observationConsentDenied=false;}
    synchronized List<AutomationTaskEvent> events(){return Collections.unmodifiableList(new ArrayList<>(events));}
    synchronized AutomationTaskEvent addEvent(long now,AutomationTaskEvent.Type type,String tool,String app,String code,String summary){
        AutomationTaskEvent event=new AutomationTaskEvent(id,++sequence,now,type,tool,app,code,summary);
        if(events.size()<AutomationTaskLimits.MAX_EVENT_COUNT)events.add(event);
        return event;
    }
}
