package p.integrations;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import p.ai.GeminiClient;
import p.integrations.api.ActionCapability;
import p.integrations.api.ActionRequest;
import p.integrations.policy.ActionRisk;
import p.integrations.registry.ActionRegistry;
import p.integrations.validation.ActionValidator;
import p.integrations.validation.ValidationResult;

import java.util.Collections;
import java.util.Set;

import static org.junit.Assert.*;

public final class ConsumerCapabilityRegistryTest {
    @Test public void screenInspectionIsAutomationOnlyAndReadOnly(){
        ActionRegistry standard=ActionRegistry.androidIntentDefaults();
        ActionRegistry automation=ActionRegistry.automationTaskDefaults();
        assertNull(standard.find("screen.inspect"));
        assertNotNull(automation.find("screen.inspect"));
        assertEquals(ActionRisk.EXTERNAL_READ,automation.find("screen.inspect").capability.risk);
        assertTrue(automation.find("screen.inspect").arguments.isEmpty());
        assertFalse(automation.definitions().containsKey("screen.tap_element"));
        assertFalse(automation.definitions().containsKey("screen.type_text"));
        assertFalse(automation.definitions().containsKey("screen.scroll"));
    }
    private static final Set<String> IDS = new java.util.LinkedHashSet<>(java.util.Arrays.asList(
            "youtube.open_video","youtube.open_channel","youtube.search_videos","youtube.share_video",
            "instagram.open_profile","instagram.open_content","instagram.share_link",
            "whatsapp.open_chat","whatsapp.prepare_message","whatsapp.share_text","whatsapp.share_document",
            "telegram.open_link","telegram.open_chat","telegram.prepare_share","telegram.share_document"));

    @Test public void everyConsumerCapabilityIsImplementedConfirmedAndRegistryBacked(){
        ActionRegistry registry=ActionRegistry.androidIntentDefaults();
        for(String id:IDS){
            assertNotNull("registered schema: "+id,registry.find(id));
            assertEquals(ActionCapability.Availability.AVAILABLE,registry.find(id).capability.availability);
            assertTrue("explicit confirmation required: "+id,registry.find(id).capability.confirmationRequired);
            assertEquals(ActionRisk.NAVIGATION,registry.find(id).capability.risk);
        }
        assertNull("unknown and deferred actions must not execute",registry.find("swiggy.place_order"));
        assertNull("OAuth remains out of scope",registry.find("instagram.oauth"));
    }

    @Test public void geminiSeesOnlyResolvedAvailableConsumerToolsAndNoPackages() throws Exception {
        ActionRegistry defaults=ActionRegistry.androidIntentDefaults();
        ActionRegistry resolved=defaults.availableSubset(Collections.singleton("youtube.search_videos"));
        JSONArray tools=GeminiClient.functionDeclarations(resolved);
        assertEquals(1,tools.length());assertEquals("youtube.search_videos",tools.getJSONObject(0).getString("name"));
        assertFalse(tools.getJSONObject(0).toString().contains("package"));
        assertTrue(GeminiClient.functionDeclarations(defaults).length()>=IDS.size());
    }

    @Test public void schemaEnforcesRequiredFieldsLimitsAndInternationalWhatsAppNumbers(){
        ActionRegistry registry=ActionRegistry.androidIntentDefaults();ActionValidator validator=new ActionValidator(registry);
        assertTrue(valid(validator,"youtube.search_videos",Collections.singletonMap("query","Blender tutorials")));
        assertFalse(valid(validator,"youtube.search_videos",Collections.emptyMap()));
        assertTrue(valid(validator,"whatsapp.open_chat",Collections.singletonMap("phone_number","+919876543210")));
        assertFalse(valid(validator,"whatsapp.open_chat",Collections.singletonMap("phone_number","9876543210")));
        assertTrue(valid(validator,"telegram.prepare_share",new java.util.LinkedHashMap<String,Object>(){{put("url","https://example.com/article");put("text","Draft");}}));
        assertFalse(valid(validator,"telegram.prepare_share",Collections.singletonMap("url","http://example.com/article")));
        assertFalse(valid(validator,"instagram.open_content",new java.util.LinkedHashMap<String,Object>(){{put("url","https://instagram.com/p/abcd/");put("package","com.example");}}));
    }

    private static boolean valid(ActionValidator validator,String action,java.util.Map<String,?> args){
        ValidationResult result=validator.validate(ActionRequest.create(ActionRequest.CURRENT_SCHEMA_VERSION,action,args,Collections.emptyList()),Collections.emptySet());
        return result.isValid();
    }
}
