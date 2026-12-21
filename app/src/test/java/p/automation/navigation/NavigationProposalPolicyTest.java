package p.automation.navigation;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import p.integrations.api.ActionRequest;
import static org.junit.Assert.*;

public final class NavigationProposalPolicyTest {
    private ActionRequest request(String id,String app){return ActionRequest.create(ActionRequest.CURRENT_SCHEMA_VERSION,id,
            app==null?Collections.emptyMap():Collections.singletonMap("application_id",app),Collections.emptyList());}
    @Test public void rejectsIdenticalDeviceNavigationBeforeExecution(){
        assertTrue(NavigationProposalPolicy.containsDuplicate(Arrays.asList(request("device.launch_app","youtube"),request("device.launch_app","youtube"))));
        assertFalse(NavigationProposalPolicy.containsDuplicate(Arrays.asList(request("device.launch_app","youtube"),request("device.launch_app","google.gmail"))));
    }
    @Test public void doesNotTreatNonDeviceRequestsAsNavigationDuplicates(){
        assertFalse(NavigationProposalPolicy.containsDuplicate(Arrays.asList(request("email.compose",null),request("email.compose",null))));
    }
}
