package p.automation.navigation;

import p.integrations.catalog.ApplicationCatalog;

/** Resolves and launches only package candidates owned by the application catalogue. */
public final class AppLauncher {
    public interface Resolver {
        boolean isInstalledAndEnabled(String packageName);
        boolean hasLauncherActivity(String packageName);
        boolean launch(String packageName);
    }
    public static final class Target {
        public final String id,name,packageName;
        private Target(String id,String name,String packageName){this.id=id;this.name=name;this.packageName=packageName;}
    }
    private final ApplicationCatalog catalog; private final Resolver resolver;
    public AppLauncher(ApplicationCatalog catalog,Resolver resolver){this.catalog=catalog;this.resolver=resolver;}
    public Target resolve(String applicationId) throws ResolveException {
        ApplicationCatalog.Application app=catalog.find(applicationId);
        if(app==null)throw new ResolveException(NavigationStatus.UNKNOWN_APPLICATION,"Unknown application catalogue ID.");
        boolean installed=false;
        for(String pkg:app.packages){
            if(!resolver.isInstalledAndEnabled(pkg))continue; installed=true;
            if(resolver.hasLauncherActivity(pkg))return new Target(app.id,app.name,pkg);
        }
        if(!installed)throw new ResolveException(NavigationStatus.APPLICATION_UNAVAILABLE,app.name+" is not installed or available.");
        throw new ResolveException(NavigationStatus.NO_LAUNCHER_ACTIVITY,app.name+" has no available launcher activity.");
    }
    public boolean launch(Target target){return target!=null&&resolver.launch(target.packageName);}
    public static final class ResolveException extends Exception {
        public final NavigationStatus status;
        ResolveException(NavigationStatus status,String message){super(message);this.status=status;}
    }
}
