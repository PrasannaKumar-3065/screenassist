package p.automation.service;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityButtonController;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.content.res.Configuration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.view.accessibility.AccessibilityEvent;
import android.view.WindowManager;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import p.automation.controller.AutomationSessionController;
import p.automation.nodes.AccessibilityNodeMapper;
import p.automation.nodes.ScreenNode;
import p.automation.nodes.NodeTraversalLimits;
import p.automation.screen.ScreenInspector;
import p.automation.screen.ScreenEventPolicy;
import p.automation.screen.ScreenObservationStatus;
import p.automation.screen.ScreenSnapshot;
import p.automation.screen.TargetWindowSelector;
import p.automation.navigation.AppLauncher;
import p.automation.navigation.AutomationNavigationServiceManager;
import p.automation.navigation.ForegroundAppTracker;
import p.automation.navigation.NavigationController;
import p.automation.navigation.NavigationRequest;
import p.automation.navigation.NavigationResult;
import p.automation.navigation.NavigationStatus;
import p.automation.navigation.RecentAppsController;
import p.automation.navigation.RecentTaskSelector;
import p.integrations.catalog.ApplicationCatalog;
import p.automation.workflow.AutomationTaskController;
import p.automation.workflow.AutomationTaskState;

/** Local bounded observer. It never performs node actions, gestures, screenshots, or network calls. */
public final class ScreenAgentAccessibilityService extends AccessibilityService
        implements AccessibilityServiceManager.ScreenAgentServiceAccess, AutomationNavigationServiceManager.Access {
    private final ExecutorService inspectionWorker=Executors.newSingleThreadExecutor(r -> {
        Thread t=new Thread(r,"screenagent-inspector");t.setDaemon(true);return t;
    });
    private final ExecutorService navigationWorker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"screenagent-navigation");t.setDaemon(true);return t;});
    private final ScheduledExecutorService inspectionWatchdog=Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t=new Thread(r,"screenagent-inspection-timeout");t.setDaemon(true);return t;
    });
    private final AtomicLong requestSequence=new AtomicLong();
    private volatile Future<?> pending;
    private volatile ScheduledFuture<?> pendingTimeout;
    private final Handler mainHandler=new Handler(Looper.getMainLooper());
    private AccessibilityButtonController accessibilityButtonController;
    private boolean buttonCallbackRegistered;
    private AccessibilityQuickActionPanel quickPanel;
    private ScreenObservationConsentOverlay observationConsentOverlay;
    private volatile AccessibilityServiceManager.ObservationConsentCallback pendingObservationConsent;
    private final ForegroundAppTracker foregroundTracker=new ForegroundAppTracker();
    private NavigationController navigationController;
    private p.automation.workflow.AutomationTaskListener taskPanelListener;
    private final ApplicationCatalog navigationCatalog=ApplicationCatalog.defaults();
    private final AccessibilityButtonController.AccessibilityButtonCallback accessibilityButtonCallback=
            new AccessibilityButtonController.AccessibilityButtonCallback() {
                @Override public void onClicked(AccessibilityButtonController controller) {
                    AccessibilityServiceManager.setAccessibilityButtonAvailable(
                            ScreenAgentAccessibilityService.this,true);
                    openQuickPanel();
                }
                @Override public void onAvailabilityChanged(AccessibilityButtonController controller,boolean available) {
                    AccessibilityServiceManager.setAccessibilityButtonAvailable(ScreenAgentAccessibilityService.this,available);
                }
            };

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        AccessibilityServiceManager.attachService(this);
        AccessibilityServiceManager.publishConnected(this, true, this);
        registerAccessibilityButton();
        configureNavigation();
        AutomationNavigationServiceManager.attach(this);
        taskPanelListener=(event,state,used)->mainHandler.post(this::updateQuickPanel);
        AutomationTaskController.getProcessController().addListener(taskPanelListener);
        trackForegroundApplication();
    }

    private void configureNavigation(){
        AppLauncher launcher=new AppLauncher(navigationCatalog,new AppLauncher.Resolver(){
            @Override public boolean isInstalledAndEnabled(String packageName){
                try{return getPackageManager().getApplicationInfo(packageName,0).enabled;}
                catch(PackageManager.NameNotFoundException|SecurityException missing){return false;}
            }
            @Override public boolean hasLauncherActivity(String packageName){return getPackageManager().getLaunchIntentForPackage(packageName)!=null;}
            @Override public boolean launch(String packageName){
                Intent intent=getPackageManager().getLaunchIntentForPackage(packageName);
                if(intent==null)return false;
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try{startActivity(intent);return true;}catch(RuntimeException failure){return false;}
            }
        });
        NavigationController.Platform platform=new NavigationController.Platform(){
            @Override public boolean openRecents(){return Boolean.TRUE.equals(callOnMain(()->performGlobalAction(GLOBAL_ACTION_RECENTS),false));}
            @Override public boolean globalBack(){return Boolean.TRUE.equals(callOnMain(()->performGlobalAction(GLOBAL_ACTION_BACK),false));}
            @Override public boolean globalHome(){return Boolean.TRUE.equals(callOnMain(()->performGlobalAction(GLOBAL_ACTION_HOME),false));}
            @Override public String currentPackage(){return foregroundTracker.current().packageName;}
            @Override public int currentWindowId(){return foregroundTracker.current().windowId;}
            @Override public boolean serviceConnected(){return AccessibilityServiceManager.getConnectedForNavigation();}
            @Override public boolean hasDiscardConfirmation(){return Boolean.TRUE.equals(callOnMain(ScreenAgentAccessibilityService.this::hasDiscardConfirmation,false));}
            @Override public RecentAppsController.Selection selectExactTask(AppLauncher.Target target,java.util.function.BooleanSupplier valid){
                long deadline=System.currentTimeMillis()+1200;
                do{
                    if(!valid.getAsBoolean())return RecentAppsController.Selection.CANCELLED;
                    RecentAppsController.Selection current=callOnMain(()->selectRecentTask(target,valid),RecentAppsController.Selection.MANUAL_SELECTION_REQUIRED);
                    if(current!=RecentAppsController.Selection.MANUAL_SELECTION_REQUIRED)return current;
                    if(!valid.getAsBoolean())return RecentAppsController.Selection.CANCELLED;
                    try{Thread.sleep(80);}catch(InterruptedException cancelled){Thread.currentThread().interrupt();return RecentAppsController.Selection.CANCELLED;}
                }while(System.currentTimeMillis()<deadline);
                return RecentAppsController.Selection.MANUAL_SELECTION_REQUIRED;
            }
        };
        navigationController=new NavigationController(AutomationSessionController.getProcessController(),launcher,platform,foregroundTracker,navigationCatalog);
    }

    private <T> T callOnMain(java.util.concurrent.Callable<T> operation,T fallback){
        if(Looper.myLooper()==Looper.getMainLooper())try{return operation.call();}catch(Exception e){return fallback;}
        FutureTask<T> task=new FutureTask<>(operation);mainHandler.post(task);
        try{return task.get(2,TimeUnit.SECONDS);}
        catch(Exception failure){task.cancel(true);return fallback;}
    }

    private RecentAppsController.Selection selectRecentTask(AppLauncher.Target target,java.util.function.BooleanSupplier valid){
        if(!valid.getAsBoolean())return RecentAppsController.Selection.CANCELLED;
        List<RecentTaskSelector.Candidate> candidates=recentTaskCandidates(target);
        RecentTaskSelector selector=new RecentTaskSelector();
        RecentTaskSelector.Decision decision=selector.select(candidates);
        if(decision.selection!=RecentAppsController.Selection.SELECTED)return decision.selection;
        if(!valid.getAsBoolean())return RecentAppsController.Selection.CANCELLED;
        List<RecentTaskSelector.Candidate> fresh=recentTaskCandidates(target);
        if(!selector.stillMatches(decision.candidate,fresh))return RecentAppsController.Selection.STALE;
        List<AccessibilityWindowInfo> windows=getWindows();
        if(windows==null)return RecentAppsController.Selection.STALE;
        for(AccessibilityWindowInfo window:windows){
            if(window==null||window.getId()!=decision.candidate.windowId)continue;
            AccessibilityNodeInfo root=window.getRoot();if(root==null)continue;
            AccessibilityNodeInfo clickable=findTaskCard(root,target,decision.candidate);
            root.recycle();
            if(clickable==null)return RecentAppsController.Selection.STALE;
            if(!valid.getAsBoolean()){clickable.recycle();return RecentAppsController.Selection.CANCELLED;}
            boolean clicked=clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK);clickable.recycle();
            return clicked?RecentAppsController.Selection.SELECTED:RecentAppsController.Selection.STALE;
        }
        return RecentAppsController.Selection.STALE;
    }

    /** Local safety check only. The snapshot stays on this call stack and is never published or sent to Gemini. */
    private boolean hasDiscardConfirmation(){
        AutomationSessionController controller=AutomationSessionController.getProcessController();
        if(!controller.isSessionStarted())return false;
        try{
            ScreenSnapshot snapshot=inspect(controller.getSessionId(),new AccessibilityServiceManager(this).getScreenGeneration(),null,false);
            for(ScreenNode node:snapshot.nodes){
                if(node.redacted)continue;
                String value=(node.text+" "+node.contentDescription).toLowerCase(java.util.Locale.ROOT);
                if(value.contains("discard changes")||value.contains("discard unsaved")||value.contains("unsaved changes")
                        ||value.contains("leave without saving")||value.contains("changes will be lost")
                        ||value.contains("changes may be lost")||value.contains("save changes before leaving"))return true;
            }
        }catch(RuntimeException unavailable){return true;/* Unknown UI state is treated as requiring the user's decision. */}
        return false;
    }

    private List<RecentTaskSelector.Candidate> recentTaskCandidates(AppLauncher.Target target){
        ArrayList<RecentTaskSelector.Candidate> result=new ArrayList<>();List<AccessibilityWindowInfo> windows=getWindows();
        if(windows==null)return result;
        for(AccessibilityWindowInfo window:windows){if(window==null)continue;AccessibilityNodeInfo root=window.getRoot();if(root==null)continue;
            java.util.ArrayDeque<AccessibilityNodeInfo> queue=new java.util.ArrayDeque<>();queue.add(root);int visited=0;
            while(!queue.isEmpty()&&visited++<200){AccessibilityNodeInfo node=queue.removeFirst();
                String text=node.getText()==null?"":node.getText().toString().trim();
                String desc=node.getContentDescription()==null?"":node.getContentDescription().toString().trim();
                boolean match=target.name.equalsIgnoreCase(text)||target.name.equalsIgnoreCase(desc)
                        ||target.packageName.equals(node.getPackageName()==null?"":node.getPackageName().toString());
                AccessibilityNodeInfo clickable=match?clickableAncestor(node):null;
                if(clickable!=null){Rect b=new Rect();clickable.getBoundsInScreen(b);String identity=clickable.getViewIdResourceName();
                    if(identity==null||identity.isEmpty())identity=clickable.getClassName()+"/"+b.flattenToString();
                    result.add(new RecentTaskSelector.Candidate(window.getId(),b.left,b.top,b.right,b.bottom,identity,clickable.isEnabled()));clickable.recycle();}
                for(int i=0;i<node.getChildCount()&&queue.size()<200;i++){AccessibilityNodeInfo child=node.getChild(i);if(child!=null)queue.addLast(child);}
                node.recycle();
            }
            for(AccessibilityNodeInfo remaining:queue)remaining.recycle();
        }
        return result;
    }

    private AccessibilityNodeInfo clickableAncestor(AccessibilityNodeInfo node){
        AccessibilityNodeInfo current=AccessibilityNodeInfo.obtain(node);
        for(int depth=0;current!=null&&depth<12;depth++){
            if(current.isClickable())return current;
            AccessibilityNodeInfo parent=current.getParent();current.recycle();current=parent;
        }
        if(current!=null)current.recycle();return null;
    }

    private AccessibilityNodeInfo findTaskCard(AccessibilityNodeInfo root,AppLauncher.Target target,RecentTaskSelector.Candidate expected){
        java.util.ArrayDeque<AccessibilityNodeInfo> queue=new java.util.ArrayDeque<>();queue.add(AccessibilityNodeInfo.obtain(root));int visited=0;AccessibilityNodeInfo found=null;
        while(!queue.isEmpty()&&visited++<200){AccessibilityNodeInfo node=queue.removeFirst();
            String text=node.getText()==null?"":node.getText().toString().trim();String desc=node.getContentDescription()==null?"":node.getContentDescription().toString().trim();
            if(target.name.equalsIgnoreCase(text)||target.name.equalsIgnoreCase(desc)||target.packageName.equals(node.getPackageName()==null?"":node.getPackageName().toString())){
                AccessibilityNodeInfo clickable=clickableAncestor(node);
                if(clickable!=null){Rect b=new Rect();clickable.getBoundsInScreen(b);String identity=clickable.getViewIdResourceName();if(identity==null||identity.isEmpty())identity=clickable.getClassName()+"/"+b.flattenToString();
                    RecentTaskSelector.Candidate actual=new RecentTaskSelector.Candidate(expected.windowId,b.left,b.top,b.right,b.bottom,identity,clickable.isEnabled());
                    if(expected.key().equals(actual.key())){if(found!=null){found.recycle();clickable.recycle();node.recycle();for(AccessibilityNodeInfo left:queue)left.recycle();return null;}found=clickable;}else clickable.recycle();}
            }
            for(int i=0;i<node.getChildCount()&&queue.size()<200;i++){AccessibilityNodeInfo child=node.getChild(i);if(child!=null)queue.addLast(child);}
            node.recycle();
        }
        for(AccessibilityNodeInfo left:queue)left.recycle();return found;
    }

    @Override public NavigationResult execute(NavigationRequest request){
        NavigationController controller=navigationController;
        if(controller==null)return NavigationResult.simple(NavigationStatus.SERVICE_DISCONNECTED,"Automation service is unavailable.");
        return controller.execute(request);
    }
    @Override public void cancel(){if(navigationController!=null)navigationController.cancel();}

    private void trackForegroundApplication(){
        List<AccessibilityWindowInfo> windows=getWindows();if(windows==null)return;
        for(AccessibilityWindowInfo window:windows){if(window==null||!window.isActive()
                ||window.getType()==AccessibilityWindowInfo.TYPE_INPUT_METHOD
                ||window.getType()==AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY)continue;
            AccessibilityNodeInfo root=window.getRoot();if(root==null)continue;
            String pkg=root.getPackageName()==null?"":root.getPackageName().toString();root.recycle();
            if(getPackageName().equals(pkg)){foregroundTracker.clear();return;}
            foregroundTracker.update(pkg,window.getId(),getPackageName());
            return;
        }
    }

    private void registerAccessibilityButton() {
        if(Build.VERSION.SDK_INT<26)return;
        AccessibilityServiceInfo info=getServiceInfo();
        if(info!=null && (info.flags&AccessibilityServiceInfo.FLAG_REQUEST_ACCESSIBILITY_BUTTON)==0) {
            info.flags|=AccessibilityServiceInfo.FLAG_REQUEST_ACCESSIBILITY_BUTTON;
            setServiceInfo(info);
        }
        accessibilityButtonController=getAccessibilityButtonController();
        if(accessibilityButtonController!=null && !buttonCallbackRegistered) {
            try {
                accessibilityButtonController.registerAccessibilityButtonCallback(accessibilityButtonCallback);
                buttonCallbackRegistered=true;
                AccessibilityServiceManager.setAccessibilityButtonAvailable(this,
                        accessibilityButtonController.isAccessibilityButtonAvailable());
            } catch(RuntimeException unavailable) {
                AccessibilityServiceManager.setAccessibilityButtonAvailable(this,false);
            }
        }
    }

    private void unregisterAccessibilityButton() {
        if(accessibilityButtonController!=null && buttonCallbackRegistered) {
            accessibilityButtonController.unregisterAccessibilityButtonCallback(accessibilityButtonCallback);
            buttonCallbackRegistered=false;
        }
        AccessibilityServiceManager.setAccessibilityButtonAvailable(this,false);
    }

    private void openQuickPanel() {
        AutomationSessionController controller=AutomationSessionController.getProcessController();
        if(quickPanel==null)quickPanel=new AccessibilityQuickActionPanel(this,new AccessibilityQuickActionPanel.Actions() {
            @Override public void pauseOrResume() {
                AutomationSessionController c=AutomationSessionController.getProcessController();
                AutomationTaskController tasks=AutomationTaskController.getProcessController();
                if(!tasks.isActive()){
                    if(quickPanel!=null)quickPanel.showMessage("No automation task is active to pause.",c.getState(),c.isInspectionPaused());
                    return;
                }
                if(c.isInspectionPaused())tasks.resumeTask();else tasks.pauseTask();
                new AccessibilityServiceManager(ScreenAgentAccessibilityService.this).clearSnapshot();
                updateQuickPanel();
            }
            @Override public void stop() {
                AutomationTaskController.getProcessController().stopForSession("Automation session stopped from the quick panel.");
                AutomationSessionController.getProcessController().stop();
                new AccessibilityServiceManager(ScreenAgentAccessibilityService.this).clearSnapshot();
                dismissQuickPanel();
            }
            @Override public void close() { dismissQuickPanel(); }
        });
        AccessibilityServiceStatus status=new AccessibilityServiceManager(this).getStatus();
        String pkg=foregroundTracker.current().packageName;
        try {
            quickPanel.showActions(applicationLabel(pkg),pkg,controller.getState(),controller.isInspectionPaused(),
                    status.accessibilityButtonAvailable,AutomationTaskController.getProcessController().isActive(),
                    AutomationTaskController.getProcessController().state(),AutomationTaskController.getProcessController().operationsUsed());
        } catch(RuntimeException unavailable) {
            quickPanel=null;
            android.widget.Toast.makeText(this,"ScreenAgent quick actions could not open on this device.",android.widget.Toast.LENGTH_LONG).show();
        }
    }

    private void updateQuickPanel() {
        if(quickPanel!=null && quickPanel.isShowing())quickPanel.updateSession(
                AutomationSessionController.getProcessController().getState(),
                AutomationSessionController.getProcessController().isInspectionPaused(),
                AutomationTaskController.getProcessController().isActive(),AutomationTaskController.getProcessController().state(),
                AutomationTaskController.getProcessController().operationsUsed());
    }

    private void dismissQuickPanel() {
        if(quickPanel!=null)quickPanel.dismiss();
    }

    private String applicationLabel(String packageName) {
        if(packageName==null||packageName.isEmpty())return "No eligible foreground application";
        try {
            android.content.pm.ApplicationInfo info=getPackageManager().getApplicationInfo(packageName,0);
            CharSequence label=getPackageManager().getApplicationLabel(info);
            return label==null?packageName:label.toString();
        } catch(android.content.pm.PackageManager.NameNotFoundException missing) { return packageName; }
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        int type=event.getEventType();
        String eventPackage=event.getPackageName()==null?"":event.getPackageName().toString();
        if(type==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED||type==AccessibilityEvent.TYPE_WINDOWS_CHANGED)
            {trackForegroundApplication();if(!getPackageName().contentEquals(eventPackage))mainHandler.post(this::updateQuickPanel);}
        if(ScreenEventPolicy.shouldInvalidateSnapshot(getPackageName(), eventPackage, type))
            AccessibilityServiceManager.publishRelevantScreenChange(); // Event payload is deliberately ignored.
    }

    @Override public void requestInspection(String sessionId,long generation,
                                            AccessibilityServiceManager.InspectionCallback callback) {
        requestInspectionInternal(sessionId,generation,callback,true);
    }

    @Override public void requestObservation(String sessionId,long generation,
                                             AccessibilityServiceManager.InspectionCallback callback) {
        requestInspectionInternal(sessionId,generation,callback,false);
    }

    @Override public void requestObservationConsent(String appLabel,AccessibilityServiceManager.ObservationConsentCallback callback) {
        mainHandler.post(()->{
            if(callback==null)return;
            if(!AutomationTaskController.getProcessController().isActive()
                    ||!AutomationSessionController.getProcessController().canInspect()){
                callback.onResult(AccessibilityServiceManager.ObservationConsentResult.UNAVAILABLE);return;
            }
            if(pendingObservationConsent!=null){callback.onResult(AccessibilityServiceManager.ObservationConsentResult.UNAVAILABLE);return;}
            pendingObservationConsent=callback;observationConsentOverlay=new ScreenObservationConsentOverlay(this);
            try{
                observationConsentOverlay.show(appLabel,new ScreenObservationConsentOverlay.Actions(){
                    @Override public void allow(){finishObservationConsent(AccessibilityServiceManager.ObservationConsentResult.ALLOWED);}
                    @Override public void deny(){finishObservationConsent(AccessibilityServiceManager.ObservationConsentResult.DENIED);}
                    @Override public void stop(){AutomationTaskController.getProcessController().cancelTask();finishObservationConsent(AccessibilityServiceManager.ObservationConsentResult.DENIED);}
                });
            }catch(RuntimeException unavailable){finishObservationConsent(AccessibilityServiceManager.ObservationConsentResult.UNAVAILABLE);}
        });
    }

    @Override public void cancelObservationConsent(){mainHandler.post(()->finishObservationConsent(AccessibilityServiceManager.ObservationConsentResult.DENIED));}

    private void finishObservationConsent(AccessibilityServiceManager.ObservationConsentResult result){
        if(Looper.myLooper()!=Looper.getMainLooper()){mainHandler.post(()->finishObservationConsent(result));return;}
        AccessibilityServiceManager.ObservationConsentCallback callback=pendingObservationConsent;
        if(callback==null)return;
        pendingObservationConsent=null;
        ScreenObservationConsentOverlay overlay=observationConsentOverlay;observationConsentOverlay=null;
        if(overlay!=null)overlay.dismiss();
        // Let the underlying app settle and deliver any window-change event before a fresh inspect call.
        mainHandler.postDelayed(()->callback.onResult(result),120);
    }

    @Override public String currentForegroundPackage() {
        ForegroundAppTracker.State current=foregroundTracker.current();
        return System.currentTimeMillis()-current.observedAtMillis<=5000?current.packageName:"";
    }

    private void requestInspectionInternal(String sessionId,long generation,
                                            AccessibilityServiceManager.InspectionCallback callback,
                                            boolean publishDiagnosticSnapshot) {
        if(AutomationSessionController.getProcessController().isInspectionPaused()) {
            callback.onResult(null,"Inspection is paused. Resume it from the quick-action panel.");return;
        }
        final long request=requestSequence.incrementAndGet();
        final AtomicBoolean delivered=new AtomicBoolean();
        final ScheduledFuture<?> timeout=inspectionWatchdog.schedule(() -> {
            if(requestSequence.compareAndSet(request,request+1)) {
                Future<?> task=pending;if(task!=null)task.cancel(true);
                if(delivered.compareAndSet(false,true))callback.onResult(null,"Screen inspection reached its 2 second time limit. Inspect again.");
            }
        },NodeTraversalLimits.DEFAULT.maxInspectionMillis,TimeUnit.MILLISECONDS);
        pendingTimeout=timeout;
        pending=inspectionWorker.submit(() -> {
            if(!stillCurrent(request,sessionId,generation)){timeout.cancel(false);return;}
            try {
                ScreenSnapshot snapshot=inspect(sessionId,generation,null,false);
                if(!stillCurrent(request,sessionId,generation)){timeout.cancel(false);return;}
                if(publishDiagnosticSnapshot&&AccessibilityServiceManager.publishSnapshot(snapshot)) {
                    timeout.cancel(false);if(delivered.compareAndSet(false,true))callback.onResult(snapshot,null);
                } else if(!publishDiagnosticSnapshot&&stillCurrent(request,sessionId,generation)) {
                    timeout.cancel(false);if(delivered.compareAndSet(false,true))callback.onResult(snapshot,null);
                } else { timeout.cancel(false);if(delivered.compareAndSet(false,true))callback.onResult(null,"The screen changed during inspection. Inspect again."); }
            } catch (SecurityException denied) {
                timeout.cancel(false);if(stillCurrent(request,sessionId,generation)&&delivered.compareAndSet(false,true))callback.onResult(null,"Android denied access to this window.");
            } catch (RuntimeException failure) {
                timeout.cancel(false);if(stillCurrent(request,sessionId,generation)&&delivered.compareAndSet(false,true))callback.onResult(null,"The active screen could not be inspected.");
            }
        });
    }

    @Override public void clearPendingInspections() {
        requestSequence.incrementAndGet();
        Future<?> task=pending;if(task!=null)task.cancel(true);pending=null;
        ScheduledFuture<?> timeout=pendingTimeout;if(timeout!=null)timeout.cancel(false);pendingTimeout=null;
    }

    private boolean stillCurrent(long request,String sessionId,long generation) {
        AutomationSessionController c=AutomationSessionController.getProcessController();
        return !Thread.currentThread().isInterrupted() && requestSequence.get()==request
                && c.isSessionStarted() && sessionId.equals(c.getSessionId())
                && AccessibilityServiceManager.isScreenGenerationCurrent(generation)
                && AccessibilityServiceManager.isServiceEnabled(this);
    }

    private ScreenSnapshot inspect(String sessionId,long generation,TargetWindowSelector.Candidate preferredTarget,
                                   boolean externalRequest) {
        ArrayList<ScreenInspector.WindowRoot> windows=new ArrayList<>();
        List<String> excludes=new ArrayList<>(AutomationSessionController.getProcessController().getExcludedPackages());
        int width=0,height=0;
        try {
            Point size=new Point(); ((WindowManager)getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealSize(size);
            width=Math.max(0,size.x);height=Math.max(0,size.y);
        } catch(RuntimeException ignored) { /* Device dimensions are optional metadata. */ }
        try {
            List<AccessibilityWindowInfo> available=getWindows();
            if(available!=null) {
                ArrayList<TargetWindowSelector.Candidate> candidates=new ArrayList<>();
                for(AccessibilityWindowInfo window:available) {
                    AccessibilityNodeInfo root=window.getRoot();if(root==null)continue;
                    String pkg=root.getPackageName()==null?"":root.getPackageName().toString();
                    boolean appWindow=window.getType()==AccessibilityWindowInfo.TYPE_APPLICATION;
                    candidates.add(new TargetWindowSelector.Candidate(window.getId(),pkg,appWindow,
                            window.isActive(),window.isFocused()));
                    root.recycle();
                }
                TargetWindowSelector.Candidate preferred=preferredTarget;
                TargetWindowSelector.Candidate selected=new TargetWindowSelector().select(candidates,
                        externalRequest?getPackageName():null,AutomationSessionController.getProcessController().getExcludedPackages(),
                        preferred==null?null:preferred.packageName,preferred==null?-1:preferred.windowId);
                if(selected!=null) {
                    for(AccessibilityWindowInfo window:available) {
                        if(window==null||windows.size()>=NodeTraversalLimits.DEFAULT.maxWindows
                                ||window.getId()!=selected.windowId
                                ||window.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION)continue;
                        AccessibilityNodeInfo root=window.getRoot();if(root==null)continue;
                        String pkg=root.getPackageName()==null?"":root.getPackageName().toString();
                        if(!selected.packageName.equals(pkg)){root.recycle();continue;}
                        Rect bounds=new Rect();window.getBoundsInScreen(bounds);
                        windows.add(new ScreenInspector.WindowRoot(window.getId(),pkg,
                                window.isActive()||window.getId()==selected.windowId,window.isFocused(),
                                bounds.left,bounds.top,bounds.right,bounds.bottom,new AndroidNode(root)));
                    }
                }
            }
        } catch(SecurityException denied) {
            if(windows.isEmpty()) throw denied;
        }
        if(windows.isEmpty())return new ScreenInspector(NodeTraversalLimits.DEFAULT).inspect(sessionId,generation,width,height,
                Collections.emptyList(),excludes);
        return new ScreenInspector(NodeTraversalLimits.DEFAULT).inspect(sessionId,generation,width,height,windows,excludes);
    }

    private static final class AndroidNode implements AccessibilityNodeMapper.NodeAccessor {
        private final AccessibilityNodeInfo node;
        AndroidNode(AccessibilityNodeInfo node){this.node=node;}
        public Object identityKey(){return node;}
        public CharSequence text(){return node.getText();} public CharSequence contentDescription(){return node.getContentDescription();}
        public CharSequence className(){return node.getClassName();} public CharSequence packageName(){return node.getPackageName();}
        public boolean password(){return node.isPassword();} public boolean editable(){return node.isEditable();}
        public boolean clickable(){return node.isClickable();} public boolean scrollable(){return node.isScrollable();}
        public boolean focused(){return node.isFocused();} public boolean enabled(){return node.isEnabled();}
        public boolean visibleToUser(){return node.isVisibleToUser();}
        public int windowId(){return node.getWindowId();}
        private Rect bounds(){Rect r=new Rect();node.getBoundsInScreen(r);return r;}
        public int left(){return bounds().left;} public int top(){return bounds().top;}
        public int right(){return bounds().right;} public int bottom(){return bounds().bottom;}
        public List<String> supportedActions(){
            ArrayList<String> result=new ArrayList<>();
            for(AccessibilityNodeInfo.AccessibilityAction action:node.getActionList()) {
                int id=action.getId();
                if(id==AccessibilityNodeInfo.ACTION_CLICK)result.add("click available");
                else if(id==AccessibilityNodeInfo.ACTION_LONG_CLICK)result.add("long click available");
                else if(id==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)result.add("scroll forward available");
                else if(id==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)result.add("scroll backward available");
                else if(id==AccessibilityNodeInfo.ACTION_FOCUS)result.add("focus available");
                else if(id==AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)result.add("accessibility focus available");
            }
            return result;
        }
        public int childCount(){return node.getChildCount();}
        public AccessibilityNodeMapper.NodeAccessor childAt(int index){AccessibilityNodeInfo child=node.getChild(index);return child==null?null:new AndroidNode(child);}
        public void release(){node.recycle();}
    }

    @Override public void onInterrupt() {
        finishObservationConsent(AccessibilityServiceManager.ObservationConsentResult.UNAVAILABLE);
        AutomationTaskController.getProcessController().stopForSession("Accessibility service was interrupted.");
        if(navigationController!=null)navigationController.serviceDisconnected();
        AccessibilityServiceManager.publishInterrupted(this, this);
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // No configuration-specific capability is enabled in this lifecycle-only milestone.
        AccessibilityServiceManager.publishConfigurationChanged();
    }

    @Override public boolean onUnbind(android.content.Intent intent) {
        finishObservationConsent(AccessibilityServiceManager.ObservationConsentResult.UNAVAILABLE);
        AutomationTaskController.getProcessController().stopForSession("Accessibility service disconnected.");
        if(taskPanelListener!=null)AutomationTaskController.getProcessController().removeListener(taskPanelListener);
        unregisterAccessibilityButton();dismissQuickPanel();
        if(navigationController!=null)navigationController.serviceDisconnected();
        AutomationNavigationServiceManager.detach(this);
        clearPendingInspections(); AccessibilityServiceManager.detachService(this);
        AccessibilityServiceManager.publishConnected(this, false, this);
        return super.onUnbind(intent);
    }

    @Override public void onDestroy() {
        finishObservationConsent(AccessibilityServiceManager.ObservationConsentResult.UNAVAILABLE);
        AutomationTaskController.getProcessController().stopForSession("Accessibility service stopped.");
        if(taskPanelListener!=null)AutomationTaskController.getProcessController().removeListener(taskPanelListener);
        unregisterAccessibilityButton();dismissQuickPanel();
        if(navigationController!=null)navigationController.serviceDisconnected();
        AutomationNavigationServiceManager.detach(this);
        clearPendingInspections(); inspectionWorker.shutdownNow();navigationWorker.shutdownNow();inspectionWatchdog.shutdownNow();
        AccessibilityServiceManager.detachService(this);
        AccessibilityServiceManager.publishConnected(this, false, this);
        super.onDestroy();
    }
}
