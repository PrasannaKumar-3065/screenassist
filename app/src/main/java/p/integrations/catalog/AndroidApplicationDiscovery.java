package p.integrations.catalog;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;

import p.integrations.registry.ActionRegistry;

import java.util.*;

/** Targeted package and intent queries. It never enumerates the installed-app inventory. */
public final class AndroidApplicationDiscovery {
    public enum Status { INSTALLED, NOT_INSTALLED, UNKNOWN, UNAVAILABLE }
    public static final class Snapshot {
        public final Map<String,Status> applications;
        public final Set<String> availableActions;
        Snapshot(Map<String,Status> apps,Set<String> actions){applications=Collections.unmodifiableMap(apps);availableActions=Collections.unmodifiableSet(actions);}
        public Status status(String applicationId){return applications.getOrDefault(applicationId,Status.UNKNOWN);}
    }
    private final Context context;
    private final PackageManager pm;
    public AndroidApplicationDiscovery(Context context){this.context=context.getApplicationContext();pm=this.context.getPackageManager();}

    public Snapshot discover(ApplicationCatalog catalog,ActionRegistry registry){
        LinkedHashMap<String,Status> states=new LinkedHashMap<>();
        for(ApplicationCatalog.Application app:catalog.applications())states.put(app.id,applicationStatus(app));
        LinkedHashSet<String> actions=new LinkedHashSet<>();
        for(ApplicationCatalog.Application app:catalog.applications())for(ApplicationCatalog.Capability capability:app.capabilities){
            if(registry.find(capability.actionId)==null)throw new IllegalStateException("Catalogue capability is absent from ActionRegistry: "+capability.actionId);
            if(registry.find(capability.actionId).capability.availability==p.integrations.api.ActionCapability.Availability.AVAILABLE&&isResolvable(app,capability.actionId))actions.add(capability.actionId);
        }
        return new Snapshot(states,actions);
    }
    private Status applicationStatus(ApplicationCatalog.Application app){
        if("android.device".equals(app.id))return p.automation.navigation.AutomationNavigationServiceManager.isAvailable()?Status.INSTALLED:Status.UNAVAILABLE;
        if("google.maps".equals(app.id)||"google.gmail".equals(app.id)||"google.calendar".equals(app.id)||"google.drive".equals(app.id)
                ||"youtube".equals(app.id)||"instagram".equals(app.id)||"whatsapp".equals(app.id)||"telegram".equals(app.id)||"swiggy".equals(app.id)||"zomato".equals(app.id))return knownPackageStatus(app);
        if(app.probe!=ApplicationCatalog.Probe.NONE){try{return canResolve(probe(app.probe))?Status.INSTALLED:knownPackageStatus(app);}catch(SecurityException e){return Status.UNKNOWN;}}
        return knownPackageStatus(app);
    }
    private Status knownPackageStatus(ApplicationCatalog.Application app){boolean unknown=false;for(String name:app.packages){try{PackageInfo info=pm.getPackageInfo(name,0);return info.applicationInfo!=null&&info.applicationInfo.enabled?Status.INSTALLED:Status.UNAVAILABLE;}catch(PackageManager.NameNotFoundException ignored){}catch(SecurityException hidden){unknown=true;}}return unknown?Status.UNKNOWN:Status.NOT_INSTALLED;}
    private boolean canResolve(Intent intent){try{return !pm.queryIntentActivities(intent,PackageManager.MATCH_DEFAULT_ONLY).isEmpty();}catch(SecurityException e){throw e;}}
    private boolean isResolvable(ApplicationCatalog.Application app,String actionId){
        if(actionId.startsWith("device."))return p.automation.navigation.AutomationNavigationServiceManager.isAvailable();
        if(actionId.endsWith(".share_video")||actionId.endsWith(".share_link")||actionId.endsWith(".share_text")||actionId.endsWith(".share_document")){
            if(applicationStatus(app)!=Status.INSTALLED)return false;
            return canResolve(actionProbe(actionId));
        }
        return canResolve(actionProbe(actionId));
    }
    private Intent probe(ApplicationCatalog.Probe probe){switch(probe){case HTTPS_VIEW:return new Intent(Intent.ACTION_VIEW,Uri.parse("https://example.invalid/"));case DIAL:return new Intent(Intent.ACTION_DIAL,Uri.parse("tel:5550100"));case MAPS_URL:return new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.google.com/maps/dir/?api=1&destination=Test"));case MAILTO:return new Intent(Intent.ACTION_SENDTO,Uri.parse("mailto:test@example.invalid"));case TEXT_SHARE:return new Intent(Intent.ACTION_SEND).setType("text/plain");default:return new Intent(Intent.ACTION_VIEW).setType("application/pdf");}}
    private Intent actionProbe(String id){switch(id){case "browser.open_url":return probe(ApplicationCatalog.Probe.HTTPS_VIEW);case "phone.dial":return probe(ApplicationCatalog.Probe.DIAL);case "maps.directions":case "maps.search_places":return probe(ApplicationCatalog.Probe.MAPS_URL);case "email.compose":return canResolve(probe(ApplicationCatalog.Probe.MAILTO))?probe(ApplicationCatalog.Probe.MAILTO):new Intent(Intent.ACTION_SEND).setType("application/pdf");case "share.text":case "youtube.share_video":case "instagram.share_link":case "whatsapp.share_text":return probe(ApplicationCatalog.Probe.TEXT_SHARE);case "share.document":case "whatsapp.share_document":case "telegram.share_document":return new Intent(Intent.ACTION_SEND).setType("application/pdf");case "document.open":return probe(ApplicationCatalog.Probe.PDF_VIEW);case "youtube.open_video":return consumerUrl("https://www.youtube.com/watch?v=abcdefghijk");case "youtube.open_channel":return consumerUrl("https://www.youtube.com/@screenagent");case "youtube.search_videos":return consumerUrl("https://www.youtube.com/results?search_query=screenagent");case "instagram.open_profile":return consumerUrl("https://www.instagram.com/instagram/");case "instagram.open_content":return consumerUrl("https://www.instagram.com/p/AbC_1234/");case "whatsapp.open_chat":case "whatsapp.prepare_message":return consumerUrl("https://wa.me/12025550123");case "telegram.open_link":case "telegram.open_chat":return consumerUrl("https://t.me/telegram");case "telegram.prepare_share":return consumerUrl("https://t.me/share/url?url=https%3A%2F%2Fexample.com");default:return new Intent("p.agent.UNSUPPORTED");}}
    private static Intent consumerUrl(String value){return new Intent(Intent.ACTION_VIEW,Uri.parse(value));}
}
