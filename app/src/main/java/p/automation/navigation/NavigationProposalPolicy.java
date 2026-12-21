package p.automation.navigation;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import p.integrations.api.ActionRequest;

/** Rejects duplicate identical device-navigation proposals before any user can execute them. */
public final class NavigationProposalPolicy {
    private NavigationProposalPolicy(){}
    public static boolean containsDuplicate(List<ActionRequest> requests){
        Set<String> seen=new HashSet<>();if(requests==null)return false;
        for(ActionRequest request:requests){if(request==null||!request.actionId.startsWith("device."))continue;
            String key=request.actionId+"\u0000"+request.arguments.toString();if(!seen.add(key))return true;
        }
        return false;
    }
}
