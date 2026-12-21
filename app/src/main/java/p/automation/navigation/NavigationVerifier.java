package p.automation.navigation;

/** Verifies navigation using foreground package transitions, never by trusting an intent result alone. */
public final class NavigationVerifier {
    public static final long DEFAULT_TIMEOUT_MILLIS=4000;
    private final ForegroundAppTracker tracker;
    private final long timeoutMillis;
    public NavigationVerifier(ForegroundAppTracker tracker){this(tracker,DEFAULT_TIMEOUT_MILLIS);}
    public NavigationVerifier(ForegroundAppTracker tracker,long timeoutMillis){this.tracker=tracker;this.timeoutMillis=timeoutMillis;}
    public NavigationResult await(String expectedPackage,String applicationId,String displayName,
                                  long priorGeneration,java.util.function.BooleanSupplier valid) {
        try {
            ForegroundAppTracker.State state=tracker.awaitPackageAfter(expectedPackage,priorGeneration,timeoutMillis,valid);
            if(state==null)return NavigationResult.simple(valid.getAsBoolean()?NavigationStatus.TIMEOUT:NavigationStatus.CANCELLED,
                    "Android did not confirm the requested foreground application.");
            return new NavigationResult(NavigationStatus.SUCCESS,"Foreground application verified.",state.packageName,
                    applicationId,displayName,state.windowId,state.observedAtMillis,true);
        } catch(InterruptedException interrupted){Thread.currentThread().interrupt();return NavigationResult.simple(NavigationStatus.CANCELLED,"Navigation was cancelled.");}
    }
    public NavigationResult awaitAny(long priorGeneration,java.util.function.BooleanSupplier valid) {
        try {
            ForegroundAppTracker.State state=tracker.awaitGenerationAfter(priorGeneration,timeoutMillis,valid);
            if(state==null)return NavigationResult.simple(valid.getAsBoolean()?NavigationStatus.TIMEOUT:NavigationStatus.CANCELLED,
                    "Android did not confirm a foreground window transition.");
            return new NavigationResult(NavigationStatus.SUCCESS,"Android navigation transition observed.",state.packageName,
                    "","",state.windowId,state.observedAtMillis,true);
        } catch(InterruptedException interrupted){Thread.currentThread().interrupt();return NavigationResult.simple(NavigationStatus.CANCELLED,"Navigation was cancelled.");}
    }
}
