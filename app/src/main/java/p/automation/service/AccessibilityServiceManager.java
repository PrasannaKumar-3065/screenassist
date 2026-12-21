package p.automation.service;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.Context;
import android.provider.Settings;
import android.view.accessibility.AccessibilityManager;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import p.automation.controller.AutomationSessionController;
import p.automation.screen.ScreenSnapshot;
import p.automation.screen.ScreenSnapshotStore;

/** Reads system enablement and receives lightweight lifecycle signals from the service. */
public final class AccessibilityServiceManager {
    public interface Listener { void onAccessibilityServiceStatusChanged(); }

    private static final CopyOnWriteArrayList<Listener> LISTENERS = new CopyOnWriteArrayList<>();
    private static volatile boolean connected;
    private static volatile boolean interrupted;
    private static volatile boolean accessibilityButtonAvailable;
    private static volatile long lastConnectionChangeMillis;
    private static volatile long lastWindowTransitionMillis;
    private static final ScreenSnapshotStore SNAPSHOTS = new ScreenSnapshotStore();
    private static volatile ScreenAgentServiceAccess serviceAccess;

    public interface InspectionCallback { void onResult(ScreenSnapshot snapshot, String error); }
    public enum ObservationConsentResult { ALLOWED, DENIED, UNAVAILABLE }
    public interface ObservationConsentCallback { void onResult(ObservationConsentResult result); }
    public interface ScreenAgentServiceAccess {
        void requestInspection(String sessionId, long generation, InspectionCallback callback);
        void requestObservation(String sessionId, long generation, InspectionCallback callback);
        void requestObservationConsent(String appLabel, ObservationConsentCallback callback);
        void cancelObservationConsent();
        String currentForegroundPackage();
        void clearPendingInspections();
    }

    private final Context appContext;

    public AccessibilityServiceManager(Context context) {
        appContext = context.getApplicationContext();
    }

    public AccessibilityServiceStatus getStatus() {
        boolean enabled = isServiceEnabled(appContext);
        boolean isConnected = connected && serviceAccess != null;
        boolean isInterrupted = interrupted;
        if (!enabled) {
            isConnected = false;
            isInterrupted = false;
        }
        return new AccessibilityServiceStatus(enabled, isConnected, isInterrupted, enabled&&accessibilityButtonAvailable,
                lastConnectionChangeMillis, lastWindowTransitionMillis);
    }

    public void addListener(Listener listener) {
        if (listener != null) LISTENERS.addIfAbsent(listener);
    }

    public void removeListener(Listener listener) { LISTENERS.remove(listener); }

    public ScreenSnapshot getCurrentSnapshot() {
        AutomationSessionController controller=AutomationSessionController.getProcessController();
        if(!controller.canInspect())return null;
        return SNAPSHOTS.current(controller.getSessionId());
    }

    public long getScreenGeneration() { return SNAPSHOTS.generation(); }
    public static long currentScreenGeneration() { return SNAPSHOTS.generation(); }
    public boolean isObservationGenerationCurrent(String sessionId,long generation) {
        AutomationSessionController controller=AutomationSessionController.getProcessController();
        return controller.isSessionStarted()&&controller.getState()==p.automation.controller.AutomationSessionState.READY
                &&sessionId!=null&&sessionId.equals(controller.getSessionId())&&SNAPSHOTS.generation()==generation
                &&connected&&!interrupted&&isServiceEnabled(appContext);
    }
    public static boolean getConnectedForNavigation() { return connected && serviceAccess != null; }

    public void requestInspection(InspectionCallback callback) {
        AutomationSessionController controller=AutomationSessionController.getProcessController();
        if(!controller.isSessionStarted()) { callback.onResult(null,"Start an active session before inspecting the screen."); return; }
        if(controller.isInspectionPaused()) { callback.onResult(null,"Inspection is paused. Resume it from the quick-action panel."); return; }
        ScreenAgentServiceAccess access=serviceAccess;
        if(access==null) { callback.onResult(null,"Accessibility service is unavailable."); return; }
        if(!connected || interrupted) { callback.onResult(null,"Accessibility service is disconnected."); return; }
        access.requestInspection(controller.getSessionId(),SNAPSHOTS.generation(),callback);
    }

    /** Returns one fresh current-window snapshot without publishing it to the diagnostic snapshot store. */
    public void requestObservation(InspectionCallback callback) {
        AutomationSessionController controller=AutomationSessionController.getProcessController();
        if(!controller.isSessionStarted()||controller.getState()!=p.automation.controller.AutomationSessionState.READY) {
            callback.onResult(null,"Start an active, ready session before observing the screen.");return;
        }
        ScreenAgentServiceAccess access=serviceAccess;
        if(access==null||!connected||interrupted||!isServiceEnabled(appContext)) {
            callback.onResult(null,"Accessibility service is unavailable.");return;
        }
        access.requestObservation(controller.getSessionId(),SNAPSHOTS.generation(),callback);
    }

    public void requestObservationConsent(String appLabel,ObservationConsentCallback callback) {
        AutomationSessionController controller=AutomationSessionController.getProcessController();
        ScreenAgentServiceAccess access=serviceAccess;
        if(callback==null)return;
        if(!controller.isSessionStarted()||controller.getState()!=p.automation.controller.AutomationSessionState.READY
                ||access==null||!connected||interrupted||!isServiceEnabled(appContext)){
            callback.onResult(ObservationConsentResult.UNAVAILABLE);return;
        }
        access.requestObservationConsent(appLabel,callback);
    }

    public void cancelObservationConsent(){ScreenAgentServiceAccess access=serviceAccess;if(access!=null)access.cancelObservationConsent();}

    public String currentForegroundPackage() {
        ScreenAgentServiceAccess access=serviceAccess;
        return access==null||!connected||interrupted?"":access.currentForegroundPackage();
    }

    public boolean isObservationCurrent(ScreenSnapshot snapshot) {
        AutomationSessionController controller=AutomationSessionController.getProcessController();
        return snapshot!=null&&controller.isSessionStarted()&&controller.getState()==p.automation.controller.AutomationSessionState.READY
                &&controller.getSessionId().equals(snapshot.sessionId)&&SNAPSHOTS.generation()==snapshot.screenGeneration
                &&connected&&!interrupted&&isServiceEnabled(appContext);
    }

    public void cancelPendingObservation() {
        ScreenAgentServiceAccess access=serviceAccess;if(access!=null)access.clearPendingInspections();
    }

    public void clearSnapshot() { invalidateSnapshot(true); }

    public boolean isCurrent(ScreenSnapshot snapshot) { return snapshot!=null && snapshot==getCurrentSnapshot(); }

    static void attachService(ScreenAgentServiceAccess access) { serviceAccess=access; }
    static void setAccessibilityButtonAvailable(ScreenAgentServiceAccess source,boolean available) {
        ScreenAgentServiceAccess current=serviceAccess;
        if(available && current!=source)return;
        if(!available && current!=null && current!=source)return;
        accessibilityButtonAvailable=available;
        notifyListeners();
    }
    static void detachService(ScreenAgentServiceAccess access) { if(serviceAccess==access)serviceAccess=null; invalidateSnapshot(true); }

    static boolean publishSnapshot(ScreenSnapshot snapshot) {
        AutomationSessionController controller=AutomationSessionController.getProcessController();
        if(!controller.canInspect() || !connected || interrupted
                || !SNAPSHOTS.publish(snapshot,controller.getSessionId())) return false;
        notifyListeners(); return true;
    }

    static boolean isScreenGenerationCurrent(long value) { return SNAPSHOTS.generation()==value; }

    private static void invalidateSnapshot(boolean incrementGeneration) {
        if(incrementGeneration)SNAPSHOTS.invalidate();else SNAPSHOTS.clearWithoutGenerationChange();
        ScreenAgentServiceAccess access=serviceAccess;
        if(access!=null)access.clearPendingInspections();
        notifyListeners();
    }

    public static boolean isServiceEnabled(Context context) {
        ComponentName expected = new ComponentName(context.getPackageName(),
                "p.automation.service.ScreenAgentAccessibilityService");
        if (Settings.Secure.getInt(context.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 0) != 1)
            return false;
        String configuredServices = Settings.Secure.getString(context.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (settingContainsComponent(configuredServices, expected.flattenToString())) return true;

        // Some OEMs omit services from the secure setting but still report them through AccessibilityManager.
        AccessibilityManager manager = (AccessibilityManager) context.getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (manager == null) return false;
        List<AccessibilityServiceInfo> enabled = manager.getEnabledAccessibilityServiceList(
                AccessibilityServiceInfo.FEEDBACK_ALL_MASK);
        for (AccessibilityServiceInfo info : enabled) {
            if (info.getResolveInfo() == null || info.getResolveInfo().serviceInfo == null) continue;
            ComponentName actual = new ComponentName(info.getResolveInfo().serviceInfo.packageName,
                    info.getResolveInfo().serviceInfo.name);
            if (expected.equals(actual)) return true;
        }
        return false;
    }

    public static boolean settingContainsComponent(String enabledServices, String expectedComponent) {
        if (enabledServices == null || enabledServices.isEmpty() || expectedComponent == null) return false;
        for (String component : enabledServices.split(":"))
            if (expectedComponent.equals(component.trim())) return true;
        return false;
    }

    static void publishConnected(Context context, boolean value, ScreenAgentServiceAccess source) {
        ScreenAgentServiceAccess current=serviceAccess;
        if(value) {
            if(current!=source)return;
            connected=true;
        } else {
            // A delayed unbind/destroy from an old service instance must not mark a newer bind disconnected.
            if(current!=null && current!=source)return;
            connected=false;
        }
        interrupted = false;
        lastConnectionChangeMillis = System.currentTimeMillis();
        if(value) { /* connection does not start a session */ }
        else invalidateSnapshot(true);
        publishToController(context);
        notifyListeners();
    }

    static void publishInterrupted(Context context, ScreenAgentServiceAccess source) {
        if(serviceAccess!=source)return;
        interrupted = true;
        lastConnectionChangeMillis = System.currentTimeMillis();
        invalidateSnapshot(true);
        publishToController(context);
        notifyListeners();
    }

    static void publishWindowTransition() {
        lastWindowTransitionMillis = System.currentTimeMillis();
        invalidateSnapshot(true);
        notifyListeners();
    }

    static void publishRelevantScreenChange() { invalidateSnapshot(true); }

    static void publishConfigurationChanged() { notifyListeners(); }

    private static void publishToController(Context context) {
        AutomationSessionController.getProcessController().onServiceStatus(
                isServiceEnabled(context), connected && serviceAccess != null, interrupted);
    }

    private static void notifyListeners() {
        for (Listener listener : LISTENERS) listener.onAccessibilityServiceStatusChanged();
    }
}
