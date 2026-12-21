package p.automation.navigation;

import org.junit.Test;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import p.automation.controller.AutomationSessionController;
import p.integrations.catalog.ApplicationCatalog;
import static org.junit.Assert.*;

public class NavigationControllerTest {
    private static final ApplicationCatalog CATALOG=ApplicationCatalog.defaults();
    private static final class Fake implements NavigationController.Platform,AppLauncher.Resolver {
        final ForegroundAppTracker tracker;boolean connected=true,installed=true,launcher=true,launchAccepted=true;
        boolean recents=true,back=true,home=true,discardConfirmation=false;RecentAppsController.Selection selection=RecentAppsController.Selection.MANUAL_SELECTION_REQUIRED;
        String launched="",foregroundAfterLaunch="";int opens;
        Fake(ForegroundAppTracker tracker){this.tracker=tracker;}
        public boolean isInstalledAndEnabled(String p){return installed;}
        public boolean hasLauncherActivity(String p){return launcher;}
        public boolean launch(String p){launched=p;if(launchAccepted)tracker.update(foregroundAfterLaunch.isEmpty()?p:foregroundAfterLaunch,4,"p.agent.automation.debug");return launchAccepted;}
        public boolean openRecents(){opens++;return recents;}
        public RecentAppsController.Selection selectExactTask(AppLauncher.Target target,java.util.function.BooleanSupplier valid){
            if(!valid.getAsBoolean())return RecentAppsController.Selection.CANCELLED;
            if(selection==RecentAppsController.Selection.SELECTED)tracker.update(target.packageName,13,"p.agent.automation.debug");
            return selection;
        }
        public String currentPackage(){return tracker.current().packageName;}
        public int currentWindowId(){return tracker.current().windowId;}
        public boolean globalBack(){if(back)tracker.update("com.android.launcher",3,"p.agent.automation.debug");return back;}
        public boolean globalHome(){if(home)tracker.update("com.android.launcher",3,"p.agent.automation.debug");return home;}
        public boolean serviceConnected(){return connected;}
        public boolean hasDiscardConfirmation(){return discardConfirmation;}
    }
    private NavigationController create(AutomationSessionController session,Fake fake,ForegroundAppTracker tracker,long timeout){
        return new NavigationController(session,new AppLauncher(CATALOG,fake),fake,tracker,CATALOG,timeout);
    }
    private static AutomationSessionController started(){AutomationSessionController c=new AutomationSessionController();c.start(true,true);return c;}

    @Test public void launchResolvesCatalogIdAndVerifiesForeground(){
        AutomationSessionController s=started();ForegroundAppTracker t=new ForegroundAppTracker();Fake f=new Fake(t);
        NavigationResult r=create(s,f,t,50).execute(NavigationRequest.forApplication(NavigationRequest.Type.LAUNCH_APP,"youtube"));
        assertEquals(NavigationStatus.SUCCESS,r.status);assertEquals("com.google.android.youtube",r.packageName);
        assertEquals("youtube",r.applicationId);assertEquals("com.google.android.youtube",f.launched);assertTrue(s.isSessionStarted());
    }
    @Test public void unknownUnavailableAndMissingLauncherAreDistinct(){
        AutomationSessionController s=started();ForegroundAppTracker t=new ForegroundAppTracker();Fake f=new Fake(t);NavigationController c=create(s,f,t,10);
        assertEquals(NavigationStatus.UNKNOWN_APPLICATION,c.execute(NavigationRequest.forApplication(NavigationRequest.Type.LAUNCH_APP,"made.up")).status);
        f.installed=false;assertEquals(NavigationStatus.APPLICATION_UNAVAILABLE,c.execute(NavigationRequest.forApplication(NavigationRequest.Type.LAUNCH_APP,"youtube")).status);
        f.installed=true;f.launcher=false;assertEquals(NavigationStatus.NO_LAUNCHER_ACTIVITY,c.execute(NavigationRequest.forApplication(NavigationRequest.Type.LAUNCH_APP,"youtube")).status);
    }
    @Test public void launchFailureTimeoutAndWrongForegroundDoNotClaimSuccess(){
        AutomationSessionController s=started();ForegroundAppTracker t=new ForegroundAppTracker();Fake f=new Fake(t);NavigationController c=create(s,f,t,10);
        f.launchAccepted=false;assertEquals(NavigationStatus.ACTION_FAILED,c.execute(NavigationRequest.forApplication(NavigationRequest.Type.LAUNCH_APP,"youtube")).status);
        f.launchAccepted=true;f.foregroundAfterLaunch="com.google.android.gm";
        assertEquals(NavigationStatus.TIMEOUT,c.execute(NavigationRequest.forApplication(NavigationRequest.Type.LAUNCH_APP,"youtube")).status);
    }
    @Test public void recentsManualSelectionAndUnavailableAreReported(){
        AutomationSessionController s=started();ForegroundAppTracker t=new ForegroundAppTracker();Fake f=new Fake(t);NavigationController c=create(s,f,t,10);
        assertEquals(NavigationStatus.MANUAL_SELECTION_REQUIRED,c.execute(NavigationRequest.forApplication(NavigationRequest.Type.SWITCH_APP,"google.gmail")).status);
        f.recents=false;assertEquals(NavigationStatus.ACTION_UNAVAILABLE,c.execute(NavigationRequest.forApplication(NavigationRequest.Type.SWITCH_APP,"google.gmail")).status);
        assertEquals(NavigationStatus.ACTION_UNAVAILABLE,c.execute(NavigationRequest.of(NavigationRequest.Type.OPEN_RECENTS)).status);
    }
    @Test public void exactRecentTaskSelectionVerifiesTheDestination(){
        AutomationSessionController s=started();ForegroundAppTracker t=new ForegroundAppTracker();Fake f=new Fake(t);f.selection=RecentAppsController.Selection.SELECTED;
        NavigationResult result=create(s,f,t,100).execute(NavigationRequest.forApplication(NavigationRequest.Type.SWITCH_APP,"google.gmail"));
        assertEquals(NavigationStatus.SUCCESS,result.status);assertEquals("com.google.android.gm",result.packageName);assertEquals(13,result.windowId);
    }
    @Test public void backHomeAndCurrentAppPreserveSessionAndTrackIdentity(){
        AutomationSessionController s=started();ForegroundAppTracker t=new ForegroundAppTracker();t.update("com.google.android.youtube",5,"observer");Fake f=new Fake(t);NavigationController c=create(s,f,t,100);
        NavigationResult current=c.execute(NavigationRequest.of(NavigationRequest.Type.CURRENT_APP));
        assertTrue(current.current);assertEquals("com.google.android.youtube",current.packageName);assertEquals("youtube",current.applicationId);
        assertEquals(NavigationStatus.SUCCESS,c.execute(NavigationRequest.of(NavigationRequest.Type.BACK)).status);
        assertEquals(NavigationStatus.SUCCESS,c.execute(NavigationRequest.of(NavigationRequest.Type.HOME)).status);
        assertTrue(s.isSessionStarted());
    }
    @Test public void backNeverApprovesAnUnsavedWorkConfirmation(){
        AutomationSessionController s=started();ForegroundAppTracker t=new ForegroundAppTracker();t.update("com.example.editor",7,"p.agent.automation.debug");Fake f=new Fake(t);f.discardConfirmation=true;
        NavigationResult result=create(s,f,t,100).execute(NavigationRequest.of(NavigationRequest.Type.BACK));
        assertEquals(NavigationStatus.NEEDS_USER_INPUT,result.status);assertTrue(result.message.contains("did not approve"));assertTrue(s.isSessionStarted());
    }
    @Test public void stopAndDisconnectionInvalidateLaterRequests(){
        AutomationSessionController s=started();ForegroundAppTracker t=new ForegroundAppTracker();Fake f=new Fake(t);NavigationController c=create(s,f,t,10);
        s.stop();assertEquals(NavigationStatus.SESSION_INACTIVE,c.execute(NavigationRequest.of(NavigationRequest.Type.HOME)).status);
        s.start(true,true);f.connected=false;assertEquals(NavigationStatus.SERVICE_DISCONNECTED,c.execute(NavigationRequest.of(NavigationRequest.Type.BACK)).status);
    }
    @Test public void duplicateConcurrentOperationIsRejectedAndCancellationStopsPendingWait(){
        AutomationSessionController s=started();ForegroundAppTracker t=new ForegroundAppTracker();Fake f=new Fake(t);
        CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
        f.launchAccepted=true;
        AppLauncher blocking=new AppLauncher(CATALOG,new AppLauncher.Resolver(){
            public boolean isInstalledAndEnabled(String p){return true;}public boolean hasLauncherActivity(String p){return true;}
            public boolean launch(String p){entered.countDown();try{release.await(1,TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}return true;}
        });
        NavigationController c=new NavigationController(s,blocking,f,t,CATALOG,500);
        final NavigationResult[] result=new NavigationResult[1];Thread first=new Thread(()->result[0]=c.execute(NavigationRequest.forApplication(NavigationRequest.Type.LAUNCH_APP,"youtube")));
        first.start();try{assertTrue(entered.await(1,TimeUnit.SECONDS));}catch(InterruptedException e){throw new AssertionError(e);}
        assertEquals(NavigationStatus.BUSY,c.execute(NavigationRequest.of(NavigationRequest.Type.BACK)).status);
        c.cancel();release.countDown();try{first.join(1000);}catch(InterruptedException e){throw new AssertionError(e);}
        assertNotNull(result[0]);assertEquals(NavigationStatus.CANCELLED,result[0].status);
    }
    @Test public void foregroundTrackerExcludesObserverAndTracksFreshPackageOnly(){
        ForegroundAppTracker tracker=new ForegroundAppTracker();assertFalse(tracker.update("p.agent.automation.debug",2,"p.agent.automation.debug"));
        assertTrue(tracker.current().packageName.isEmpty());assertTrue(tracker.update("com.google.android.youtube",9,"p.agent.automation.debug"));
        assertEquals(9,tracker.current().windowId);assertTrue(tracker.current().observedAtMillis>0);
    }
    @Test public void unsupportedBackAndHomeAreNotReportedAsSuccess(){
        AutomationSessionController s=started();ForegroundAppTracker t=new ForegroundAppTracker();Fake f=new Fake(t);f.back=false;f.home=false;
        NavigationController c=create(s,f,t,10);
        assertEquals(NavigationStatus.ACTION_UNAVAILABLE,c.execute(NavigationRequest.of(NavigationRequest.Type.BACK)).status);
        assertEquals(NavigationStatus.ACTION_UNAVAILABLE,c.execute(NavigationRequest.of(NavigationRequest.Type.HOME)).status);
    }
    @Test public void pendingNavigationCannotResumeInAReplacementSession(){
        AutomationSessionController s=started();ForegroundAppTracker t=new ForegroundAppTracker();Fake f=new Fake(t);
        CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
        AppLauncher blocking=new AppLauncher(CATALOG,new AppLauncher.Resolver(){
            public boolean isInstalledAndEnabled(String p){return true;}public boolean hasLauncherActivity(String p){return true;}
            public boolean launch(String p){entered.countDown();try{release.await(1,TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}return true;}
        });
        NavigationController c=new NavigationController(s,blocking,f,t,CATALOG,500);final NavigationResult[] result=new NavigationResult[1];
        Thread worker=new Thread(()->result[0]=c.execute(NavigationRequest.forApplication(NavigationRequest.Type.LAUNCH_APP,"youtube")));worker.start();
        try{assertTrue(entered.await(1,TimeUnit.SECONDS));}catch(InterruptedException e){throw new AssertionError(e);}
        s.stop();s.start(true,true);release.countDown();try{worker.join(1000);}catch(InterruptedException e){throw new AssertionError(e);}
        assertNotNull(result[0]);assertEquals(NavigationStatus.CANCELLED,result[0].status);
    }
}
