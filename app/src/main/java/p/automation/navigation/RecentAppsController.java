package p.automation.navigation;

/** Narrow task-switching contract. Implementations may select only an exact validated task card. */
public final class RecentAppsController {
    public enum Selection { SELECTED, MANUAL_SELECTION_REQUIRED, MISSING, RECENTS_UNAVAILABLE, STALE, CANCELLED }
    public interface Platform {
        boolean openRecents();
        Selection selectExactTask(AppLauncher.Target target,java.util.function.BooleanSupplier valid);
    }
    private final Platform platform;
    public RecentAppsController(Platform platform){this.platform=platform;}
    public boolean open(){return platform.openRecents();}
    public Selection switchTo(AppLauncher.Target target,java.util.function.BooleanSupplier valid){
        if(!valid.getAsBoolean())return Selection.CANCELLED;
        if(!platform.openRecents())return Selection.RECENTS_UNAVAILABLE;
        if(!valid.getAsBoolean())return Selection.CANCELLED;
        Selection selected=platform.selectExactTask(target,valid);
        return valid.getAsBoolean()?selected:Selection.CANCELLED;
    }
}
