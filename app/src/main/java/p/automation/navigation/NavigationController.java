package p.automation.navigation;

import java.util.concurrent.locks.ReentrantLock;

import p.automation.controller.AutomationSessionController;
import p.integrations.catalog.ApplicationCatalog;

/** Serializes explicit navigation requests and requires the current user-started automation session. */
public final class NavigationController {
    public interface Platform extends RecentAppsController.Platform {
        String currentPackage(); int currentWindowId();
        boolean globalBack(); boolean globalHome(); boolean serviceConnected();
        default boolean hasDiscardConfirmation(){return false;}
    }
    private final AutomationSessionController session;private final AppLauncher launcher;
    private final Platform platform;private final RecentAppsController recents;
    private final ForegroundAppTracker tracker;private final NavigationVerifier verifier;
    private final ApplicationCatalog catalog;
    private final ReentrantLock operation=new ReentrantLock();
    private volatile long cancellationGeneration;
    public NavigationController(AutomationSessionController session,AppLauncher launcher,Platform platform,
                                ForegroundAppTracker tracker,ApplicationCatalog catalog){
        this(session,launcher,platform,tracker,catalog,NavigationVerifier.DEFAULT_TIMEOUT_MILLIS);
    }
    public NavigationController(AutomationSessionController session,AppLauncher launcher,Platform platform,
                                ForegroundAppTracker tracker,ApplicationCatalog catalog,long timeoutMillis){
        this.session=session;this.launcher=launcher;this.platform=platform;this.recents=new RecentAppsController(platform);
        this.tracker=tracker;this.verifier=new NavigationVerifier(tracker,timeoutMillis);this.catalog=catalog;
    }
    public NavigationResult execute(NavigationRequest request){
        if(request==null)return NavigationResult.simple(NavigationStatus.ACTION_FAILED,"Navigation request is missing.");
        if(!session.isSessionStarted())return NavigationResult.simple(NavigationStatus.SESSION_INACTIVE,"Start an AutomationSession before navigation.");
        if(!operation.tryLock())return NavigationResult.simple(NavigationStatus.BUSY,"Another navigation operation is already running.");
        long generation=cancellationGeneration;long sessionGeneration=session.getGeneration();String sessionId=session.getSessionId();long trackerGeneration=tracker.current().generation;
        try {
            if(!valid(generation,sessionGeneration,sessionId))return invalidResult();
            if(request.type==NavigationRequest.Type.CURRENT_APP){
                ForegroundAppTracker.State s=tracker.current();
                String appId="",name="";
                for(ApplicationCatalog.Application app:catalog.applications())if(app.packages.contains(s.packageName)){appId=app.id;name=app.name;break;}
                boolean fresh=!s.packageName.isEmpty()&&System.currentTimeMillis()-s.observedAtMillis<5000;
                return new NavigationResult(fresh?NavigationStatus.SUCCESS:NavigationStatus.ACTION_UNAVAILABLE,
                        fresh?"Current foreground application.":"No fresh foreground application observation is available.",
                        s.packageName,appId,name,s.windowId,s.observedAtMillis,fresh);
            }
            if(request.type==NavigationRequest.Type.LAUNCH_APP||request.type==NavigationRequest.Type.SWITCH_APP){
                final AppLauncher.Target target;
                try{target=launcher.resolve(request.applicationId);}catch(AppLauncher.ResolveException e){return NavigationResult.simple(e.status,e.getMessage());}
                if(request.type==NavigationRequest.Type.LAUNCH_APP){
                    if(!launcher.launch(target))return NavigationResult.simple(NavigationStatus.ACTION_FAILED,"Android could not launch "+target.name+".");
                }else{
                    RecentAppsController.Selection selected=recents.switchTo(target,()->valid(generation,sessionGeneration,sessionId));
                    if(selected==RecentAppsController.Selection.CANCELLED)return invalidResult();
                    if(selected==RecentAppsController.Selection.RECENTS_UNAVAILABLE)
                        return NavigationResult.simple(NavigationStatus.ACTION_UNAVAILABLE,"Android could not open Recent Apps on this device.");
                    if(selected==RecentAppsController.Selection.MANUAL_SELECTION_REQUIRED||selected==RecentAppsController.Selection.MISSING)
                        return NavigationResult.simple(NavigationStatus.MANUAL_SELECTION_REQUIRED,"Select the "+target.name+" task card in Android Recent Apps. ScreenAgent could not identify it safely.");
                    if(selected==RecentAppsController.Selection.STALE)return NavigationResult.simple(NavigationStatus.STALE_TASK,"The Recent Apps task changed. Select the application manually.");
                }
                return verifier.await(target.packageName,target.id,target.name,trackerGeneration,()->valid(generation,sessionGeneration,sessionId));
            }
            boolean accepted;
            switch(request.type){
                case OPEN_RECENTS: accepted=recents.open(); if(accepted)return verifier.awaitAny(trackerGeneration,()->valid(generation,sessionGeneration,sessionId)); break;
                case BACK:
                    accepted=platform.globalBack();
                    if(accepted){NavigationResult result=verifier.awaitAny(trackerGeneration,()->valid(generation,sessionGeneration,sessionId));
                        if(result.status==NavigationStatus.SUCCESS&&platform.hasDiscardConfirmation())
                            return NavigationResult.simple(NavigationStatus.NEEDS_USER_INPUT,"The app may discard unsaved work. Choose manually; ScreenAgent did not approve it.");
                        return result;
                    }
                    break;
                case HOME: accepted=platform.globalHome(); if(accepted)return verifier.awaitAny(trackerGeneration,()->valid(generation,sessionGeneration,sessionId)); break;
                default: return NavigationResult.simple(NavigationStatus.ACTION_FAILED,"Unsupported navigation request.");
            }
            return NavigationResult.simple(NavigationStatus.ACTION_UNAVAILABLE,"Android does not support this navigation action right now.");
        }finally{operation.unlock();}
    }
    public void cancel(){cancellationGeneration++;}
    public boolean isBusy(){return operation.isLocked();}
    public void serviceDisconnected(){cancel();tracker.clear();}
    private boolean valid(long generation,long sessionGeneration,String sessionId){return cancellationGeneration==generation
            &&session.isSessionStarted()&&session.getGeneration()==sessionGeneration
            &&sessionId!=null&&sessionId.equals(session.getSessionId())&&platform.serviceConnected();}
    private NavigationResult invalidResult(){return NavigationResult.simple(platform.serviceConnected()?NavigationStatus.CANCELLED:NavigationStatus.SERVICE_DISCONNECTED,"Navigation stopped because the session or service changed.");}
}
