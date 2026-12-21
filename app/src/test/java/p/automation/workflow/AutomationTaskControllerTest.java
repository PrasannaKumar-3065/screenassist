package p.automation.workflow;

import org.json.JSONObject;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import p.ai.CancellationToken;
import p.ai.GeminiClient;
import p.automation.controller.AutomationSessionController;
import p.automation.controller.AutomationSessionState;
import p.automation.screen.ScreenObservation;
import p.integrations.api.ActionRequest;
import p.integrations.api.ActionResult;
import p.integrations.catalog.ApplicationCatalog;
import p.integrations.registry.ActionRegistry;

import static org.junit.Assert.*;

public final class AutomationTaskControllerTest {
    private static final ActionRegistry REGISTRY=ActionRegistry.automationTaskDefaults().availableSubset(AutomationTaskController.TASK_TOOLS);
    private static final ApplicationCatalog CATALOG=ApplicationCatalog.defaults();

    @Test public void threeSequentialToolCallRoundsFinishAndKeepAnOrderedTimeline(){
        AutomationSessionController session=started();AutomationTaskController controller=new AutomationTaskController(session);
        FakeModel model=new FakeModel();model.turns.add(call("device.launch_app","call-1",json("application_id","youtube")));
        model.turns.add(call("device.switch_app","call-2",json("application_id","google.gmail")));
        model.turns.add(call("device.switch_app","call-3",json("application_id","youtube")));
        model.turns.add(GeminiClient.ToolTurn.textResponse("Opened Gmail and returned to YouTube."));
        FakeExecutor executor=new FakeExecutor();AutomationTaskResult result=run(controller,session,model,executor);
        assertEquals(AutomationTaskState.COMPLETED,result.state);assertEquals(3,result.operationsUsed);
        assertEquals(Arrays.asList("device.launch_app","device.switch_app","device.switch_app"),executor.actions);
        assertEquals(3,model.continuations);assertEquals("call-3",model.lastResults.get(0).callId);
        assertFalse(model.lastResults.get(0).response.optBoolean("external_action_completed",true));
        assertIncreasingSequences(result.events);assertTrue(has(result.events,AutomationTaskEvent.Type.DESTINATION_VERIFIED));
        controller.close();
    }

    @Test public void multipleCallsInOneTurnExecuteSequentiallyAndPreserveCallIds(){
        AutomationSessionController session=started();AutomationTaskController controller=new AutomationTaskController(session);FakeExecutor executor=new FakeExecutor();FakeModel model=new FakeModel();
        model.turns.add(GeminiClient.ToolTurn.proposal(new JSONObject(),Arrays.asList(
                function("device.launch_app","a",json("application_id","youtube")),
                function("device.switch_app","b",json("application_id","google.gmail")))));
        model.turns.add(GeminiClient.ToolTurn.textResponse("Done."));
        AutomationTaskResult result=run(controller,session,model,executor);
        assertEquals(AutomationTaskState.COMPLETED,result.state);assertEquals(Arrays.asList("device.launch_app","device.switch_app"),executor.actions);
        assertEquals(2,model.lastResults.size());assertEquals("a",model.lastResults.get(0).callId);assertEquals("b",model.lastResults.get(1).callId);
        controller.close();
    }

    @Test public void timelineRetainsFinishedTaskEventsUntilExplicitClear(){
        AutomationSessionController session=started();AutomationTaskController controller=new AutomationTaskController(session);
        FakeExecutor executor=new FakeExecutor();FakeModel first=new FakeModel();first.turns.add(GeminiClient.ToolTurn.textResponse("First complete."));
        AutomationTaskResult one=run(controller,session,first,executor);int firstCount=controller.events().size();
        FakeModel second=new FakeModel();second.turns.add(GeminiClient.ToolTurn.textResponse("Second complete."));
        AutomationTaskResult two=run(controller,session,second,executor);
        assertTrue(firstCount>0);assertTrue(controller.events().size()>firstCount);
        assertEquals(one.taskId,controller.events().get(0).taskId);assertEquals(two.taskId,controller.events().get(controller.events().size()-1).taskId);
        controller.clearFinishedEvents();assertTrue(controller.events().isEmpty());controller.close();
    }

    @Test public void operationBudgetStopsAtEightAndNeverExecutesNinthProposal(){
        AutomationSessionController session=started();AutomationTaskController controller=new AutomationTaskController(session);FakeExecutor executor=new FakeExecutor();FakeModel model=new FakeModel();
        model.turns.add(GeminiClient.ToolTurn.proposal(new JSONObject(),Arrays.asList(
                function("device.current_app","1",new JSONObject()),function("device.open_recents","2",new JSONObject()),
                function("device.home","3",new JSONObject()),function("device.back","4",new JSONObject()))));
        model.turns.add(GeminiClient.ToolTurn.proposal(new JSONObject(),Arrays.asList(
                function("device.launch_app","5",json("application_id","youtube")),function("device.switch_app","6",json("application_id","google.gmail")),
                function("device.current_app","7",new JSONObject()),function("device.open_recents","8",new JSONObject()))));
        model.turns.add(call("device.home","9",new JSONObject()));
        AutomationTaskResult result=run(controller,session,model,executor);
        assertEquals(AutomationTaskState.EXPIRED,result.state);assertEquals(8,result.operationsUsed);assertEquals(8,executor.actions.size());
        assertTrue(has(result.events,AutomationTaskEvent.Type.TASK_EXPIRED));controller.close();
    }

    @Test public void currentApplicationStatusUsesOnlyVerifiedNavigationMetadata(){
        AutomationSessionController session=started();AutomationTaskController controller=new AutomationTaskController(session);FakeModel model=new FakeModel();
        model.turns.add(call("device.current_app","current-1",new JSONObject()));model.turns.add(GeminiClient.ToolTurn.textResponse("You are in Gmail."));
        AutomationTaskController.OperationExecutor executor=new FakeExecutor(){@Override public ActionResult execute(ActionRequest request,CancellationToken token){
            actions.add(request.actionId);return ActionResult.of(ActionResult.Status.SUCCESS,"Application: Gmail\nPackage: com.google.android.gm\nCatalogue ID: google.gmail");}};
        AutomationTaskResult result=run(controller,session,model,executor);AutomationTaskEvent verified=null;
        for(AutomationTaskEvent event:result.events)if(event.type==AutomationTaskEvent.Type.DESTINATION_VERIFIED)verified=event;
        assertNotNull(verified);assertEquals("google.gmail",verified.applicationId);controller.close();
    }

    @Test public void screenObservationRequiresTaskAndAppConsentAndPreservesToolCallId(){
        AutomationSessionController session=started();AutomationTaskController controller=new AutomationTaskController(session);FakeModel model=new FakeModel();
        model.turns.add(call("screen.inspect","inspect-1",new JSONObject()));model.turns.add(GeminiClient.ToolTurn.textResponse("The visible page says Blender tutorials."));
        AtomicInteger prompts=new AtomicInteger(),inspections=new AtomicInteger();
        AutomationTaskController.ScreenObservationProvider observer=new AutomationTaskController.ScreenObservationProvider(){
            @Override public String currentForegroundPackage(){return "com.google.android.youtube";}
            @Override public String ownPackage(){return "p.agent.automation.debug";}
            @Override public ScreenObservation inspect(String id,String pkg,String label,java.util.Set<String> excluded,CancellationToken token){inspections.incrementAndGet();return ScreenObservation.status(ScreenObservation.Status.OBSERVED,pkg,label);}
            @Override public boolean isCurrent(ScreenObservation observation){return true;}
        };
        AutomationTaskResult result=awaitStart(controller,session,model,observer,(pkg,label,token)->{prompts.incrementAndGet();return AutomationTaskController.ConsentDecision.ALLOWED;});
        assertEquals(1,prompts.get());assertEquals(1,inspections.get());assertEquals(AutomationTaskState.COMPLETED,result.state);
        assertEquals("inspect-1",model.lastResults.get(0).callId);assertEquals("OBSERVED",model.lastResults.get(0).response.optString("status"));
        assertTrue(has(result.events,AutomationTaskEvent.Type.SCREEN_OBSERVATION_CONSENT_APPROVED));
        assertTrue(has(result.events,AutomationTaskEvent.Type.SCREEN_OBSERVATION_SENDING));assertTrue(has(result.events,AutomationTaskEvent.Type.SCREEN_OBSERVATION_DELIVERED));
        controller.close();
    }

    @Test public void deniedObservationReturnsNoContentAndDoesNotInspect(){
        AutomationSessionController session=started();AutomationTaskController controller=new AutomationTaskController(session);FakeModel model=new FakeModel();
        model.turns.add(call("screen.inspect","inspect-denied",new JSONObject()));model.turns.add(GeminiClient.ToolTurn.textResponse("No screen content was provided."));AtomicInteger inspections=new AtomicInteger();
        AutomationTaskController.ScreenObservationProvider observer=new AutomationTaskController.ScreenObservationProvider(){
            @Override public String currentForegroundPackage(){return "com.google.android.youtube";}@Override public String ownPackage(){return "p.agent.automation.debug";}
            @Override public ScreenObservation inspect(String id,String pkg,String label,java.util.Set<String> excluded,CancellationToken token){inspections.incrementAndGet();return ScreenObservation.status(ScreenObservation.Status.OBSERVED,pkg,label);}
            @Override public boolean isCurrent(ScreenObservation observation){return true;}
        };
        AutomationTaskResult result=awaitStart(controller,session,model,observer,(pkg,label,token)->AutomationTaskController.ConsentDecision.DENIED);
        assertEquals(0,inspections.get());assertEquals("inspect-denied",model.lastResults.get(0).callId);assertEquals("DENIED",model.lastResults.get(0).response.optString("status"));
        assertFalse(model.lastResults.get(0).response.has("nodes"));assertTrue(has(result.events,AutomationTaskEvent.Type.SCREEN_OBSERVATION_CONSENT_DENIED));
        assertFalse(has(result.events,AutomationTaskEvent.Type.SCREEN_OBSERVATION_SENDING));controller.close();
    }

    @Test public void taskCompletionDoesNotCarryConsentIntoAnotherTask(){
        AutomationSessionController session=started();AutomationTaskController controller=new AutomationTaskController(session);AtomicInteger prompts=new AtomicInteger();
        AutomationTaskController.ScreenObservationProvider observer=new AutomationTaskController.ScreenObservationProvider(){
            @Override public String currentForegroundPackage(){return "com.google.android.youtube";}@Override public String ownPackage(){return "p.agent.automation.debug";}
            @Override public ScreenObservation inspect(String id,String pkg,String label,java.util.Set<String> excluded,CancellationToken token){return ScreenObservation.status(ScreenObservation.Status.OBSERVED,pkg,label);}
            @Override public boolean isCurrent(ScreenObservation observation){return true;}
        };
        for(int i=0;i<2;i++){FakeModel model=new FakeModel();model.turns.add(call("screen.inspect","inspect-"+i,new JSONObject()));model.turns.add(GeminiClient.ToolTurn.textResponse("Observed."));awaitStart(controller,session,model,observer,(pkg,label,token)->{prompts.incrementAndGet();return AutomationTaskController.ConsentDecision.ALLOWED;});}
        assertEquals(2,prompts.get());controller.close();
    }

    @Test public void foregroundPackageChangeUsesOneTaskWideConsentAndFreshCurrentApp(){
        AutomationSessionController session=started();AutomationTaskController controller=new AutomationTaskController(session);FakeModel model=new FakeModel();AtomicInteger prompts=new AtomicInteger(),inspections=new AtomicInteger();AtomicReference<String> foreground=new AtomicReference<>("com.google.android.youtube");
        model.turns.add(call("screen.inspect","before-switch",new JSONObject()));model.turns.add(call("screen.inspect","after-switch",new JSONObject()));model.turns.add(GeminiClient.ToolTurn.textResponse("Inspected the selected app."));
        AutomationTaskController.ScreenObservationProvider observer=new AutomationTaskController.ScreenObservationProvider(){
            @Override public String currentForegroundPackage(){return foreground.get();}@Override public String ownPackage(){return "p.agent.automation.debug";}
            @Override public ScreenObservation inspect(String id,String pkg,String label,java.util.Set<String> excluded,CancellationToken token){inspections.incrementAndGet();if(inspections.get()==1)foreground.set("com.google.android.gm");return ScreenObservation.status(ScreenObservation.Status.OBSERVED,pkg,label);}
            @Override public boolean isCurrent(ScreenObservation observation){return true;}
        };
        AutomationTaskResult result=awaitStart(controller,session,model,observer,(pkg,label,token)->{prompts.incrementAndGet();return AutomationTaskController.ConsentDecision.ALLOWED;});
        assertEquals(1,prompts.get());assertEquals(2,inspections.get());assertEquals("STALE",model.resultHistory.get(0).get(0).response.optString("status"));assertEquals("before-switch",model.resultHistory.get(0).get(0).callId);
        assertEquals("OBSERVED",model.resultHistory.get(1).get(0).response.optString("status"));assertEquals("after-switch",model.resultHistory.get(1).get(0).callId);
        assertTrue(has(result.events,AutomationTaskEvent.Type.SCREEN_OBSERVATION_BLOCKED));controller.close();
    }

    private static AutomationTaskResult awaitStart(AutomationTaskController controller,AutomationSessionController session,FakeModel model,
            AutomationTaskController.ScreenObservationProvider observer,AutomationTaskController.ObservationConsentRequester consent){
        controller.startTask("inspect page","synthetic-key","gemini-test",REGISTRY,CATALOG,model,new FakeExecutor(),observer,consent);return await(controller);
    }

    @Test public void atMostOneRetryOccursOnlyWhenExecutorOptsIn(){
        AutomationSessionController session=started();AutomationTaskController controller=new AutomationTaskController(session);FakeModel model=new FakeModel();
        model.turns.add(call("device.home","retry-1",new JSONObject()));model.turns.add(GeminiClient.ToolTurn.textResponse("Done."));
        AtomicInteger attempts=new AtomicInteger();AutomationTaskController.OperationExecutor executor=new FakeExecutor(){@Override public ActionResult execute(ActionRequest request,CancellationToken token){
            actions.add(request.actionId);return attempts.incrementAndGet()==1?ActionResult.of(ActionResult.Status.FAILED,"Transient handoff error."):ActionResult.of(ActionResult.Status.SUCCESS,"Home verified.");}
            @Override public boolean isEligibleForRetry(ActionRequest request,ActionResult result){return true;}};
        AutomationTaskResult result=run(controller,session,model,executor);
        assertEquals(AutomationTaskState.COMPLETED,result.state);assertEquals(2,result.operationsUsed);assertEquals(2,attempts.get());controller.close();
    }

    @Test public void unregisteredToolAndUnknownCatalogueTargetNeverReachExecutor(){
        AutomationSessionController session=started();AutomationTaskController controller=new AutomationTaskController(session);FakeExecutor executor=new FakeExecutor();FakeModel model=new FakeModel();
        model.turns.add(GeminiClient.ToolTurn.proposal(new JSONObject(),Arrays.asList(
                function("screen.tap_element","x",json("node_id","n1")),
                function("device.launch_app","y",json("application_id","made.up")))));
        model.turns.add(GeminiClient.ToolTurn.textResponse("The request was rejected by local navigation policy."));
        AutomationTaskResult result=run(controller,session,model,executor);
        assertEquals(0,executor.actions.size());assertEquals(2,result.operationsUsed);assertTrue(has(result.events,AutomationTaskEvent.Type.TOOL_REJECTED));
        controller.close();
    }

    @Test public void taskRequiresReadySessionAndRejectsDuplicateConcurrentTask(){
        AutomationSessionController session=new AutomationSessionController();AutomationTaskController controller=new AutomationTaskController(session);
        try{controller.startTask("task","key","model",REGISTRY,CATALOG,new FakeModel(),new FakeExecutor());fail("No session should reject task.");}
        catch(IllegalStateException expected){assertTrue(expected.getMessage().contains("Start a connected"));}
        session.start(true,true);CountDownLatch planning=new CountDownLatch(1),release=new CountDownLatch(1);FakeModel model=new FakeModel(){@Override public GeminiClient.ToolTurn plan(String p,String k,String m,ActionRegistry r,CancellationToken t)throws Exception{planning.countDown();release.await();return GeminiClient.ToolTurn.textResponse("done");}};
        controller.startTask("first","key","model",REGISTRY,CATALOG,model,new FakeExecutor());
        try{assertTrue(planning.await(1,TimeUnit.SECONDS));}catch(InterruptedException e){throw new AssertionError(e);}
        try{controller.startTask("second","key","model",REGISTRY,CATALOG,model,new FakeExecutor());fail("Second task should be rejected.");}
        catch(IllegalStateException expected){assertTrue(expected.getMessage().contains("already active"));}
        controller.cancelTask();release.countDown();controller.close();
    }

    @Test public void cancellationDuringPlanningImmediatelyTerminatesTask(){
        AutomationSessionController session=started();AutomationTaskController controller=new AutomationTaskController(session);CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);FakeModel model=new FakeModel(){@Override public GeminiClient.ToolTurn plan(String p,String k,String m,ActionRegistry r,CancellationToken t)throws Exception{entered.countDown();release.await();t.throwIfCancelled();return GeminiClient.ToolTurn.textResponse("not reached");}};
        controller.startTask("task","key","model",REGISTRY,CATALOG,model,new FakeExecutor());try{assertTrue(entered.await(1,TimeUnit.SECONDS));}catch(InterruptedException e){throw new AssertionError(e);}
        controller.cancelTask();assertEquals(AutomationTaskState.CANCELLED,controller.state());release.countDown();assertTrue(has(controller.events(),AutomationTaskEvent.Type.TASK_CANCELLED));controller.close();
    }

    @Test public void pauseDiscardsProposalReceivedDuringPauseAndRequiresFreshModelTurn(){
        AutomationSessionController session=started();AutomationTaskController controller=new AutomationTaskController(session);FakeExecutor executor=new FakeExecutor();CountDownLatch planning=new CountDownLatch(1),release=new CountDownLatch(1);FakeModel model=new FakeModel(){
            @Override public GeminiClient.ToolTurn plan(String p,String k,String m,ActionRegistry r,CancellationToken t)throws Exception{planning.countDown();release.await();return call("device.launch_app","stale",json("application_id","youtube"));}
            @Override public GeminiClient.ToolTurn continueTurn(GeminiClient.ToolTurn turn,List<GeminiClient.FunctionResult> results,String k,String m,ActionRegistry r,CancellationToken t){assertEquals("NOT_EXECUTED_AFTER_PAUSE",results.get(0).response.optString("status"));return GeminiClient.ToolTurn.textResponse("Replanned after resume.");}
        };
        controller.startTask("task","key","model",REGISTRY,CATALOG,model,executor);try{assertTrue(planning.await(1,TimeUnit.SECONDS));}catch(InterruptedException e){throw new AssertionError(e);}
        assertTrue(controller.pauseTask());release.countDown();assertTrue(controller.resumeTask());AutomationTaskResult result=await(controller);
        assertEquals(AutomationTaskState.COMPLETED,result.state);assertTrue(executor.actions.isEmpty());assertTrue(has(result.events,AutomationTaskEvent.Type.TASK_PAUSED));assertTrue(has(result.events,AutomationTaskEvent.Type.TASK_RESUMED));controller.close();
    }

    @Test public void serviceGenerationInvalidationCancelsAnActiveTask(){
        AutomationSessionController session=started();AutomationTaskController controller=new AutomationTaskController(session);CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);FakeModel model=new FakeModel(){@Override public GeminiClient.ToolTurn plan(String p,String k,String m,ActionRegistry r,CancellationToken t)throws Exception{entered.countDown();release.await();t.throwIfCancelled();return GeminiClient.ToolTurn.textResponse("no");}};
        controller.startTask("task","key","model",REGISTRY,CATALOG,model,new FakeExecutor());try{assertTrue(entered.await(1,TimeUnit.SECONDS));}catch(InterruptedException e){throw new AssertionError(e);}
        session.onServiceStatus(false,false,false);controller.onSessionStatusChanged();assertEquals(AutomationTaskState.CANCELLED,controller.state());release.countDown();controller.close();
    }

    @Test public void deadlineIsEnforcedByControllerBeforeProposalExecution(){
        AutomationSessionController session=started();AtomicLong now=new AtomicLong(100);AutomationTaskController controller=new AutomationTaskController(session,now::get);FakeExecutor executor=new FakeExecutor();FakeModel model=new FakeModel(){@Override public GeminiClient.ToolTurn plan(String p,String k,String m,ActionRegistry r,CancellationToken t){now.addAndGet(AutomationTaskLimits.MAX_DURATION_MILLIS+1);return call("device.home","late",new JSONObject());}};
        controller.startTask("task","key","model",REGISTRY,CATALOG,model,executor);AutomationTaskResult result=await(controller);
        assertEquals(AutomationTaskState.EXPIRED,result.state);assertEquals(0,executor.actions.size());controller.close();
    }

    private static AutomationTaskResult run(AutomationTaskController controller,AutomationSessionController session,FakeModel model,AutomationTaskController.OperationExecutor executor){
        controller.startTask("open apps","synthetic-key","gemini-test",REGISTRY,CATALOG,model,executor);return await(controller);
    }
    private static AutomationTaskResult await(AutomationTaskController controller){
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(2);while(controller.isActive()&&System.nanoTime()<deadline){Thread.yield();}
        assertFalse("Task did not finish within bounded test time",controller.isActive());return controller.lastResult();
    }
    private static AutomationSessionController started(){AutomationSessionController session=new AutomationSessionController();assertEquals(AutomationSessionState.READY,session.start(true,true));return session;}
    private static GeminiClient.ToolTurn call(String name,String id,JSONObject arguments){return GeminiClient.ToolTurn.proposal(json("role","model","parts",new org.json.JSONArray().put(json("functionCall",json("name",name,"id",id,"args",arguments)))),Collections.singletonList(function(name,id,arguments)));}
    private static JSONObject json(Object... pairs){JSONObject value=new JSONObject();try{for(int i=0;i<pairs.length;i+=2)value.put(String.valueOf(pairs[i]),pairs[i+1]);return value;}catch(org.json.JSONException impossible){throw new AssertionError(impossible);}}
    private static GeminiClient.FunctionCall function(String name,String id,JSONObject arguments){return new GeminiClient.FunctionCall(name,arguments,id);}
    private static boolean has(List<AutomationTaskEvent> events,AutomationTaskEvent.Type type){for(AutomationTaskEvent event:events)if(event.type==type)return true;return false;}
    private static void assertIncreasingSequences(List<AutomationTaskEvent> events){long previous=0;for(AutomationTaskEvent event:events){assertTrue(event.sequence>previous);previous=event.sequence;}}

    private static class FakeModel implements AutomationTaskController.Model {
        final List<GeminiClient.ToolTurn> turns=new ArrayList<>();final List<List<GeminiClient.FunctionResult>> resultHistory=new ArrayList<>();int continuations;List<GeminiClient.FunctionResult> lastResults=Collections.emptyList();int index;
        @Override public GeminiClient.ToolTurn plan(String prompt,String key,String model,ActionRegistry registry,CancellationToken token)throws Exception{return turns.get(index++);}
        @Override public GeminiClient.ToolTurn continueTurn(GeminiClient.ToolTurn previous,List<GeminiClient.FunctionResult> results,String key,String model,ActionRegistry registry,CancellationToken token){continuations++;lastResults=new ArrayList<>(results);resultHistory.add(new ArrayList<>(results));return turns.get(index++);}
    }
    private static class FakeExecutor implements AutomationTaskController.OperationExecutor {
        final List<String> actions=new ArrayList<>();final AtomicInteger inFlight=new AtomicInteger(),maxInFlight=new AtomicInteger();
        @Override public ActionResult execute(ActionRequest request,CancellationToken token){int active=inFlight.incrementAndGet();maxInFlight.updateAndGet(previous->Math.max(previous,active));actions.add(request.actionId);inFlight.decrementAndGet();return ActionResult.of(ActionResult.Status.SUCCESS,"Navigation verified.");}
    }
}
