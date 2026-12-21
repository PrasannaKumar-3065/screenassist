package p.integrations.adapters.android;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import p.automation.navigation.AutomationNavigationServiceManager;
import p.automation.navigation.NavigationRequest;
import p.automation.navigation.NavigationResult;
import p.automation.navigation.NavigationStatus;
import p.integrations.api.ActionRequest;
import p.integrations.api.ActionResult;
import p.integrations.api.AdapterValidation;
import p.integrations.api.ExecutionContext;
import p.integrations.api.IntegrationAdapter;
import p.integrations.registry.ActionDefinition;
import p.integrations.validation.ValidatedAction;

/** Narrow dispatcher for the six user-confirmed device navigation capabilities. */
public final class AutomationNavigationAdapter implements IntegrationAdapter {
    private static final Set<String> IDS=Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "device.launch_app","device.open_recents","device.switch_app","device.home","device.back","device.current_app")));
    @Override public String adapterId(){return "automation-navigation";}
    @Override public Set<String> supportedActionIds(){return IDS;}
    @Override public AdapterValidation validate(ActionRequest request,ActionDefinition definition,ExecutionContext context){
        if(!IDS.contains(request.actionId))return AdapterValidation.rejected("Navigation action is not supported.");
        if(!AutomationNavigationServiceManager.isAvailable())return AdapterValidation.rejected("Start an AutomationSession before navigation.");
        return AdapterValidation.accepted();
    }
    @Override public ActionResult execute(ValidatedAction action,ExecutionContext context){
        String id=action.request().actionId;Map<String,Object> args=action.request().arguments;
        NavigationRequest request;
        if("device.launch_app".equals(id))request=NavigationRequest.forApplication(NavigationRequest.Type.LAUNCH_APP,String.valueOf(args.get("application_id")));
        else if("device.switch_app".equals(id))request=NavigationRequest.forApplication(NavigationRequest.Type.SWITCH_APP,String.valueOf(args.get("application_id")));
        else if("device.open_recents".equals(id))request=NavigationRequest.of(NavigationRequest.Type.OPEN_RECENTS);
        else if("device.home".equals(id))request=NavigationRequest.of(NavigationRequest.Type.HOME);
        else if("device.back".equals(id))request=NavigationRequest.of(NavigationRequest.Type.BACK);
        else request=NavigationRequest.of(NavigationRequest.Type.CURRENT_APP);
        NavigationResult result=AutomationNavigationServiceManager.execute(request);
        ActionResult.Status status;
        switch(result.status){
            case SUCCESS: status=ActionResult.Status.SUCCESS;break;
            case SESSION_INACTIVE: case SERVICE_DISCONNECTED: status=ActionResult.Status.UNAVAILABLE;break;
            case CANCELLED: status=ActionResult.Status.CANCELLED;break;
            case NEEDS_USER_INPUT: status=ActionResult.Status.NEEDS_USER_INPUT;break;
            case MANUAL_SELECTION_REQUIRED: status=ActionResult.Status.FAILED;break;
            case UNKNOWN_APPLICATION: case APPLICATION_UNAVAILABLE: case NO_LAUNCHER_ACTIVITY:
            case ACTION_UNAVAILABLE: case WRONG_DESTINATION: case TIMEOUT: case BUSY:
            case STALE_TASK: case ACTION_FAILED: default: status=ActionResult.Status.FAILED;break;
        }
        String message=result.message;
        if(result.current&&!result.packageName.isEmpty())message=message
                +(result.displayName.isEmpty()?"":" Application: "+result.displayName+".")
                +(result.applicationId.isEmpty()?"":" Catalogue ID: "+result.applicationId+".")
                +" Package: "+result.packageName+".";
        if("device.current_app".equals(id)&&!result.packageName.isEmpty())
            message=message+(result.displayName.isEmpty()?"":"\nApplication: "+result.displayName)
                    +"\nPackage: "+result.packageName+(result.applicationId.isEmpty()?"":"\nCatalogue ID: "+result.applicationId)
                    +"\nWindow: "+result.windowId+"\nObserved at: "+result.observedAtMillis+"\nCurrent: "+result.current;
        return ActionResult.of(status,message);
    }
}
