package p.automation.navigation;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import p.automation.controller.AutomationSessionController;

/** Process bridge between the shared UI/action flow and the Automation-flavor accessibility service. */
public final class AutomationNavigationServiceManager {
    public interface Access { NavigationResult execute(NavigationRequest request); void cancel(); }
    private static volatile Access access;
    private static final CopyOnWriteArrayList<Runnable> listeners=new CopyOnWriteArrayList<>();
    private AutomationNavigationServiceManager(){}
    public static void attach(Access value){access=value;notifyListeners();}
    public static void detach(Access value){if(access==value){access=null;notifyListeners();}}
    public static boolean isAvailable(){return access!=null&&AutomationSessionController.getProcessController().isSessionStarted();}
    public static NavigationResult execute(NavigationRequest request){Access current=access;if(current==null)return NavigationResult.simple(NavigationStatus.SERVICE_DISCONNECTED,"Automation service is unavailable.");return current.execute(request);}
    public static void cancel(){Access current=access;if(current!=null)current.cancel();}
    public static void addListener(Runnable listener){if(listener!=null)listeners.addIfAbsent(listener);}
    public static void removeListener(Runnable listener){listeners.remove(listener);}
    private static void notifyListeners(){for(Runnable listener:listeners)listener.run();}
}
