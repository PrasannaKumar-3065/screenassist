package p.integrations.catalog;

import org.junit.Test;
import p.integrations.registry.ActionRegistry;
import java.util.*;
import static org.junit.Assert.*;

public class ApplicationCatalogTest {
    @Test public void catalogueRoundTripsAndListsAllRequestedApps() throws Exception {
        ApplicationCatalog source=ApplicationCatalog.defaults();
        ApplicationCatalog copy=ApplicationCatalog.fromJson(source.toJson());
        assertEquals(14,copy.applications().size());
        for(String id:Arrays.asList("android.browser","android.phone","google.maps","google.gmail","google.calendar","google.drive","youtube","instagram","whatsapp","telegram","swiggy","zomato"))assertNotNull(copy.find(id));
        assertEquals("google.gmail",copy.applications().stream().filter(a->a.capabilities.stream().anyMatch(c->c.actionId.equals("email.compose"))).findFirst().get().id);
        assertEquals(6,copy.find("android.device").capabilities.size());
    }
    @Test public void duplicateApplicationsAndCapabilitiesAreRejected(){
        ApplicationCatalog.Application a=ApplicationCatalog.defaults().find("youtube");
        try{ApplicationCatalog.builder().add(a).add(a).build();fail();}catch(IllegalArgumentException expected){}
        ApplicationCatalog.Capability c=new ApplicationCatalog.Capability("youtube.open","Open",ApplicationCatalog.CapabilityStatus.PLANNED,ApplicationCatalog.Verification.UNVERIFIED,"","Not implemented.");
        ApplicationCatalog.Application one=new ApplicationCatalog.Application("one.app","One","Test",Collections.emptyList(),Collections.singletonList("test"),Collections.emptyList(),ApplicationCatalog.Probe.NONE,Collections.singletonList(c),"");
        ApplicationCatalog.Application two=new ApplicationCatalog.Application("two.app","Two","Test",Collections.emptyList(),Collections.singletonList("test"),Collections.emptyList(),ApplicationCatalog.Probe.NONE,Collections.singletonList(c),"");
        try{ApplicationCatalog.builder().add(one).add(two).build();fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void testedStatusRequiresEvidenceAndPlannedRegistryToolsNeverBecomeExecutable(){
        try{new ApplicationCatalog.Capability("youtube.open","Open",ApplicationCatalog.CapabilityStatus.TESTED,ApplicationCatalog.Verification.UNVERIFIED,"","");fail();}catch(IllegalArgumentException expected){}
        ActionRegistry all=ActionRegistry.androidIntentDefaults();
        ActionRegistry none=all.availableSubset(Collections.emptySet());assertTrue(none.definitions().isEmpty());
        ActionRegistry filtered=all.availableSubset(Collections.singleton("browser.open_url"));
        assertNotNull(filtered.find("browser.open_url"));assertNull(filtered.find("calendar.create_event"));assertEquals(1,filtered.definitions().size());
    }
    @Test public void consumerCatalogReferencesExecutableRegistrySchemas(){
        ActionRegistry registry=ActionRegistry.androidIntentDefaults();
        for(String appId:Arrays.asList("youtube","instagram","whatsapp","telegram")){
            ApplicationCatalog.Application app=ApplicationCatalog.defaults().find(appId);assertNotNull(app);
            assertFalse("IE-3 app has capabilities",app.capabilities.isEmpty());
            for(ApplicationCatalog.Capability capability:app.capabilities){
                assertNotNull("registry contains "+capability.actionId,registry.find(capability.actionId));
                assertFalse("catalog records argument schema for "+capability.actionId,capability.argumentSchema.isEmpty());
                assertTrue("explicit confirmation is required",registry.find(capability.actionId).capability.confirmationRequired);
            }
        }
        try{ApplicationCatalog copy=ApplicationCatalog.fromJson(ApplicationCatalog.defaults().toJson());
            assertEquals("video_url?: HTTPS YouTube video URL XOR video_id: 11-character video ID",copy.find("youtube").capabilities.get(0).argumentSchema);
        }catch(org.json.JSONException e){fail(e.getMessage());}
    }
}
