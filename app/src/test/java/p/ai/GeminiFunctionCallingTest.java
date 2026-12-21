package p.ai;

import static org.junit.Assert.*;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import java.util.Collections;
import java.util.Arrays;
import p.integrations.registry.ActionRegistry;

public final class GeminiFunctionCallingTest {
    @Test public void declarationsComeOnlyFromAvailableRegistryAndHideDocumentIds() throws Exception {
        JSONArray declarations=GeminiClient.functionDeclarations(ActionRegistry.androidIntentDefaults());
        boolean email=false,planned=false;
        for(int i=0;i<declarations.length();i++) {
            JSONObject tool=declarations.getJSONObject(i);String name=tool.getString("name");
            if(name.equals("email.compose")) {
                email=true;JSONObject props=tool.getJSONObject("parameters").getJSONObject("properties");
                assertTrue(props.has("to"));assertTrue(props.has("attachment_requested"));assertTrue(props.has("attachment_hint"));
                assertFalse("Gemini must never receive arbitrary library ids",props.has("document_ids"));
            }
            if(name.startsWith("gmail.")||name.startsWith("calendar."))planned=true;
        }
        assertTrue(email);assertFalse(planned);
    }

    @Test public void deviceNavigationToolsUseStableCatalogueIdsAndRequireConfirmation() throws Exception {
        ActionRegistry registry=ActionRegistry.androidIntentDefaults();
        for(String id:new String[]{"device.launch_app","device.open_recents","device.switch_app","device.home","device.back","device.current_app"}){
            p.integrations.registry.ActionDefinition definition=registry.find(id);assertNotNull(definition);
            assertTrue(definition.capability.confirmationRequired);
            JSONObject declaration=null;JSONArray all=GeminiClient.functionDeclarations(registry);
            for(int i=0;i<all.length();i++)if(id.equals(all.getJSONObject(i).getString("name")))declaration=all.getJSONObject(i);
            assertNotNull("model declaration for "+id,declaration);
            JSONObject props=declaration.getJSONObject("parameters").getJSONObject("properties");
            assertFalse("arbitrary package names are never accepted",props.has("package_name"));
            if(id.endsWith("launch_app")||id.endsWith("switch_app")){
                assertTrue(props.has("application_id"));assertTrue(definition.arguments.containsKey("application_id"));
            }
        }
        try{GeminiClient.validateFunctionCall(new GeminiClient.FunctionCall("device.launch_app",
                new JSONObject().put("package_name","com.google.android.youtube"),"bad"),registry);fail("package names are not valid action arguments");}
        catch(java.io.IOException expected){assertFalse(expected.getMessage().isEmpty());}
    }

    @Test public void requestUsesAutoModeWithoutJsonMimeConstraint() throws Exception {
        JSONObject body=GeminiClient.functionRequestBody("question",ActionRegistry.androidIntentDefaults());
        assertEquals("AUTO",body.getJSONObject("toolConfig").getJSONObject("functionCallingConfig").getString("mode"));
        assertFalse(body.has("generationConfig"));
        assertTrue(body.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations").length()>0);
    }

    @Test public void explicitEmailComposeUsesAnyAndOnlyEmailCompose() throws Exception {
        JSONObject body=GeminiClient.emailComposeRequestBody("Prepare an email in Gmail",ActionRegistry.androidIntentDefaults());
        JSONObject config=body.getJSONObject("toolConfig").getJSONObject("functionCallingConfig");
        assertEquals("ANY",config.getString("mode"));
        assertEquals(1,config.getJSONArray("allowedFunctionNames").length());
        assertEquals("email.compose",config.getJSONArray("allowedFunctionNames").getString(0));
        JSONArray declarations=body.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations");
        assertEquals(1,declarations.length());assertEquals("email.compose",declarations.getJSONObject(0).getString("name"));
        JSONObject props=declarations.getJSONObject(0).getJSONObject("parameters").getJSONObject("properties");
        for(String name:new String[]{"to","cc","bcc","subject","body","attachment_requested","attachment_hint"})assertTrue("missing field "+name,props.has(name));
        assertFalse(props.has("document_ids"));assertFalse(body.has("generationConfig"));
    }

    @Test public void explicitEmailRouteRejectsProseInsteadOfCreatingAnAction() throws Exception {
        String prose="{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"[DRAFT] To: person@example.com\\nSubject: Hello\"}]}}]}";
        try(GeminiHttpFixtureTest.Fixture fixture=new GeminiHttpFixtureTest.Fixture(true,prose)) {
            try { new GeminiClient(fixture.endpoint(),1000,1000).generateEmailCompose("Prepare an email in Gmail","synthetic-key","gemini-3.8-flash",ActionRegistry.androidIntentDefaults(),new CancellationToken());
                fail("Plain text must not become a successful email tool call");
            } catch(java.io.IOException expected) { assertTrue(expected.getMessage().contains("structured email action")); }
            JSONObject sent=new JSONObject(fixture.requestBody.get());
            assertEquals("ANY",sent.getJSONObject("toolConfig").getJSONObject("functionCallingConfig").getString("mode"));
        }
    }

    @Test public void nativeEmailCallKeepsFieldsSeparatedAndFullProviderResponse() throws Exception {
        JSONObject args=new JSONObject().put("to",new JSONArray().put("person@example.com"))
                .put("cc",new JSONArray().put("copy@example.com")).put("bcc",new JSONArray())
                .put("subject","Application").put("body","Hello, I am applying.")
                .put("attachment_requested",true).put("attachment_hint","resume");
        JSONObject content=new JSONObject().put("role","model").put("parts",new JSONArray().put(new JSONObject()
                .put("functionCall",new JSONObject().put("name","email.compose").put("id","email-1").put("args",args))
                .put("thoughtSignature","keep-this")));
        JSONObject envelope=new JSONObject().put("candidates",new JSONArray().put(new JSONObject().put("content",content)
                .put("finishReason","STOP").put("safetyRatings",new JSONArray()))).put("modelVersion","fixture-model");
        try(GeminiHttpFixtureTest.Fixture fixture=new GeminiHttpFixtureTest.Fixture(true,envelope.toString())) {
            GeminiClient.ToolTurn turn=new GeminiClient(fixture.endpoint(),1000,1000).generateEmailCompose("Prepare application email for Gmail","synthetic-key","gemini-3.8-flash",ActionRegistry.androidIntentDefaults(),new CancellationToken());
            assertTrue(turn.hasProposals());assertEquals("email.compose",turn.calls.get(0).name);
            assertEquals("keep-this",turn.modelContent.getJSONArray("parts").getJSONObject(0).getString("thoughtSignature"));
            assertEquals("fixture-model",turn.providerResponse.getString("modelVersion"));
            p.integrations.api.ActionRequest request=GeminiClient.validateFunctionCall(turn.calls.get(0),ActionRegistry.androidIntentDefaults());
            assertEquals(Collections.singletonList("person@example.com"),request.arguments.get("to"));
            assertEquals(Collections.singletonList("copy@example.com"),request.arguments.get("cc"));
            assertEquals(Collections.emptyList(),request.arguments.get("bcc"));
            assertEquals("Application",request.arguments.get("subject"));
            assertEquals("Hello, I am applying.",request.arguments.get("body"));
            assertTrue(EmailComposeRequestRouter.hasBodyOnlyEmailContent(request));
            assertTrue(Boolean.TRUE.equals(request.arguments.get("attachment_requested")));
        }
    }

    @Test public void rawDraftAndHeaderTextCannotBeUsedAsStructuredEmailBody() throws Exception {
        p.integrations.api.ActionRequest raw=p.integrations.api.ActionRequest.create(
                p.integrations.api.ActionRequest.CURRENT_SCHEMA_VERSION,"email.compose",
                Collections.singletonMap("body","[DRAFT]\\nTo: person@example.com\\nSubject: Hi\\nBody text"),Collections.emptyList());
        assertFalse(EmailComposeRequestRouter.hasBodyOnlyEmailContent(raw));
        p.integrations.api.ActionRequest clean=p.integrations.api.ActionRequest.create(
                p.integrations.api.ActionRequest.CURRENT_SCHEMA_VERSION,"email.compose",
                Collections.singletonMap("body","Hello, this is the reviewed message."),Collections.emptyList());
        assertTrue(EmailComposeRequestRouter.hasBodyOnlyEmailContent(clean));
    }

    @Test public void reviewedAttachmentIdsAreAddedToApplicationOwnedPendingAction() throws Exception {
        ActionRegistry registry=ActionRegistry.androidIntentDefaults();
        GeminiClient.FunctionCall call=new GeminiClient.FunctionCall("email.compose",new JSONObject().put("body","Hello"),"call-attach");
        p.integrations.api.ActionRequest modelRequest=GeminiClient.validateFunctionCall(call,registry);
        assertEquals(Collections.emptyList(),modelRequest.arguments.get("to"));
        assertEquals(Collections.emptyList(),modelRequest.arguments.get("cc"));
        assertEquals(Collections.emptyList(),modelRequest.arguments.get("bcc"));
        assertEquals("",modelRequest.arguments.get("subject"));
        assertEquals(Boolean.FALSE,modelRequest.arguments.get("attachment_requested"));
        assertEquals("",modelRequest.arguments.get("attachment_hint"));
        String documentId="11111111-1111-4111-8111-111111111111";
        java.util.Map<String,Object> reviewed=new java.util.LinkedHashMap<>(modelRequest.arguments);
        reviewed.put("document_ids",Collections.singletonList(documentId));
        p.integrations.api.ActionRequest validated=new p.integrations.validation.ActionValidator(registry)
                .validate(p.integrations.api.ActionRequest.create(p.integrations.api.ActionRequest.CURRENT_SCHEMA_VERSION,"email.compose",reviewed,Collections.emptyList()),Collections.emptySet())
                .action.request();
        PendingAction pending=new PendingAction("email",new JSONObject().put("modelVersion","test"),
                new JSONObject().put("role","model"),Collections.singletonList(new PendingAction.Proposal(call.callId,modelRequest)),
                Collections.emptyList(),Collections.emptyList());
        PendingAction updated=pending.withReviewedProposal(0,validated);
        assertTrue("the provider proposal remains immutable",!pending.proposals.get(0).request.arguments.containsKey("document_ids"));
        assertEquals(Collections.singletonList(documentId),updated.proposals.get(0).request.arguments.get("document_ids"));
        assertEquals("test",updated.providerResponse.optString("modelVersion"));
    }

    @Test public void applicationOnlyEmailDocumentIdsAreRejectedEvenThoughAppCanAddThemLater() throws Exception {
        p.integrations.registry.ActionDefinition email=ActionRegistry.androidIntentDefaults().find("email.compose");
        assertFalse(GeminiClient.argumentsUseOnlyDeclaredFields(new JSONObject().put("body","Hi")
                .put("document_ids",new JSONArray().put("00000000-0000-0000-0000-000000000000")),email));
        assertTrue(GeminiClient.argumentsUseOnlyDeclaredFields(new JSONObject().put("body","Hi")
                .put("attachment_requested",true),email));
    }

    @Test public void actionContinuationAllowsUncitedHandoffStatusButStillRejectsFabricatedSources() {
        String valid="{\"type\":\"answer\",\"answer\":\"The compose screen was opened; the email was not sent.\",\"insufficient_evidence\":false,\"citations\":[],\"memory_ids\":[]}";
        GroundedAnswer answer=GroundedAnswer.parseActionContinuation(valid,Collections.emptyList(),Collections.emptyList());
        assertEquals("The compose screen was opened; the email was not sent.",answer.answer);
        String fabricated=valid.replace("\"citations\":[]","\"citations\":[\"not-a-real-chunk\"]");
        assertTrue(GroundedAnswer.parseActionContinuation(fabricated,Collections.emptyList(),Collections.emptyList()).insufficientEvidence);
    }

    @Test public void validatorRejectsUnknownMissingAndApplicationOnlyFunctionArguments() throws Exception {
        ActionRegistry registry=ActionRegistry.androidIntentDefaults();
        assertEquals("maps.search_places",GeminiClient.validateFunctionCall(new GeminiClient.FunctionCall(
                "maps.search_places",new JSONObject().put("query","coffee"),"c1"),registry).actionId);
        assertRejected(new GeminiClient.FunctionCall("unknown.action",new JSONObject(),"c2"),registry);
        assertRejected(new GeminiClient.FunctionCall("maps.directions",new JSONObject().put("origin","A"),"c3"),registry);
        assertRejected(new GeminiClient.FunctionCall("maps.search_places",new JSONObject().put("query","coffee").put("package","evil"),"c4"),registry);
        assertRejected(new GeminiClient.FunctionCall("email.compose",new JSONObject().put("body","Hi")
                .put("document_ids",new JSONArray().put("00000000-0000-0000-0000-000000000000")),"c5"),registry);
    }

    private static void assertRejected(GeminiClient.FunctionCall call,ActionRegistry registry) throws Exception {
        try { GeminiClient.validateFunctionCall(call,registry);fail("Proposal must be rejected: "+call.name); }
        catch(java.io.IOException expected) { assertNotNull(expected.getMessage()); }
    }

    @Test public void parsesNativeFunctionCallAndPreservesThoughtSignatureAndId() throws Exception {
        JSONObject modelContent=new JSONObject().put("role","model").put("parts",new JSONArray().put(
                new JSONObject().put("functionCall",new JSONObject().put("name","maps.search_places")
                        .put("args",new JSONObject().put("query","coffee near station")).put("id","call-23"))
                        .put("thoughtSignature","opaque-signature")));
        String envelope=new JSONObject().put("candidates",new JSONArray().put(new JSONObject().put("content",modelContent))).toString();
        try(GeminiHttpFixtureTest.Fixture fixture=new GeminiHttpFixtureTest.Fixture(true,envelope)) {
            GeminiClient.ToolTurn turn=new GeminiClient(fixture.endpoint(),1000,1000).generateWithFunctions(
                    "Find coffee", "synthetic-key", "gemini-3.8-flash",ActionRegistry.androidIntentDefaults(),new CancellationToken());
            assertTrue(turn.hasProposals());assertEquals(1,turn.calls.size());assertEquals("maps.search_places",turn.calls.get(0).name);
            assertEquals("call-23",turn.calls.get(0).callId);
            assertEquals("opaque-signature",turn.modelContent.getJSONArray("parts").getJSONObject(0).getString("thoughtSignature"));
            JSONObject sent=new JSONObject(fixture.requestBody.get());
            assertEquals("AUTO",sent.getJSONObject("toolConfig").getJSONObject("functionCallingConfig").getString("mode"));
            assertFalse(sent.has("generationConfig"));
        }
    }

    @Test public void continuationUsesRealGenerateContentHttpPathAndRetainsProviderTurn() throws Exception {
        String answer="{\"type\":\"answer\",\"answer\":\"Prepared only\",\"insufficient_evidence\":true,\"citations\":[],\"memory_ids\":[]}";
        String envelope=new JSONObject().put("candidates",new JSONArray().put(new JSONObject().put("content",new JSONObject().put("parts",new JSONArray().put(new JSONObject().put("text",answer)))))).toString();
        JSONObject modelContent=new JSONObject().put("role","model").put("parts",new JSONArray().put(
                new JSONObject().put("functionCall",new JSONObject().put("name","email.compose").put("args",new JSONObject().put("body","Draft")).put("id","call-1")).put("thoughtSignature","signature-kept")));
        GeminiClient.FunctionResult result=new GeminiClient.FunctionResult("email.compose","call-1",new JSONObject().put("status","HANDED_OFF").put("external_action_completed",false));
        try(GeminiHttpFixtureTest.Fixture fixture=new GeminiHttpFixtureTest.Fixture(true,envelope)) {
            String actual=new GeminiClient(fixture.endpoint(),1000,1000).continueAfterFunction("question",modelContent,
                    Collections.singletonList(result),"synthetic-key","gemini-3.8-flash",ActionRegistry.androidIntentDefaults(),new CancellationToken());
            assertEquals(answer,actual);
            JSONObject sent=new JSONObject(fixture.requestBody.get());JSONArray contents=sent.getJSONArray("contents");
            assertEquals("signature-kept",contents.getJSONObject(1).getJSONArray("parts").getJSONObject(0).getString("thoughtSignature"));
            JSONObject functionResponse=contents.getJSONObject(2).getJSONArray("parts").getJSONObject(0).getJSONObject("functionResponse");
            assertEquals("call-1",functionResponse.getString("id"));
            assertEquals("HANDED_OFF",functionResponse.getJSONObject("response").getString("status"));
        }
    }

    @Test public void continuationPreservesExactModelPartMetadataAndMatchesCallId() throws Exception {
        JSONObject part=new JSONObject().put("functionCall",new JSONObject().put("name","email.compose")
                .put("args",new JSONObject().put("body","Hello")).put("id","call-email"))
                .put("thoughtSignature","opaque-signature").put("vendorMetadata","preserve-me");
        JSONObject modelContent=new JSONObject().put("role","model").put("parts",new JSONArray().put(part)).put("finishReason","STOP");
        GeminiClient.FunctionResult result=new GeminiClient.FunctionResult("email.compose","call-email",
                new JSONObject().put("status","HANDED_OFF").put("external_action_completed",false));
        JSONObject body=GeminiClient.continuationBody("prepare email",modelContent,Collections.singletonList(result),ActionRegistry.androidIntentDefaults());
        JSONObject retained=body.getJSONArray("contents").getJSONObject(1);
        assertEquals("STOP",retained.getString("finishReason"));
        assertEquals("opaque-signature",retained.getJSONArray("parts").getJSONObject(0).getString("thoughtSignature"));
        assertEquals("preserve-me",retained.getJSONArray("parts").getJSONObject(0).getString("vendorMetadata"));
        JSONObject response=body.getJSONArray("contents").getJSONObject(2).getJSONArray("parts").getJSONObject(0).getJSONObject("functionResponse");
        assertEquals("call-email",response.getString("id"));assertEquals("email.compose",response.getString("name"));
    }

    @Test public void multiRoundHistoryRetainsExactProviderTurnsAndOrderedCallIds() throws Exception {
        JSONObject firstModel = new JSONObject().put("role", "model").put("parts", new JSONArray().put(
                new JSONObject().put("functionCall", new JSONObject().put("name", "device.home")
                        .put("args", new JSONObject()).put("id", "round-1-call"))
                        .put("thoughtSignature", "signature-round-1").put("providerOpaque", "keep-1")));
        JSONObject firstResponse = new JSONObject().put("role", "user").put("parts", new JSONArray().put(
                new JSONObject().put("functionResponse", new JSONObject().put("name", "device.home")
                        .put("id", "round-1-call").put("response", new JSONObject().put("status", "SUCCESS")))));
        JSONObject secondModel = new JSONObject().put("role", "model").put("parts", new JSONArray().put(
                new JSONObject().put("functionCall", new JSONObject().put("name", "device.current_app")
                        .put("args", new JSONObject()).put("id", "round-2-call"))
                        .put("thoughtSignature", "signature-round-2").put("providerOpaque", "keep-2")));
        JSONObject secondResponse = new JSONObject().put("role", "user").put("parts", new JSONArray().put(
                new JSONObject().put("functionResponse", new JSONObject().put("name", "device.current_app")
                        .put("id", "round-2-call").put("response", new JSONObject().put("status", "SUCCESS")))));
        java.util.List<JSONObject> history = Arrays.asList(new JSONObject().put("role", "user").put("parts", new JSONArray().put(new JSONObject().put("text", "task"))),
                firstModel, firstResponse, secondModel, secondResponse);
        JSONObject thirdRequest = GeminiClient.continuationBody(history,
                Collections.singletonList(new GeminiClient.FunctionResult("device.home", "round-3-call",
                        new JSONObject().put("status", "SUCCESS"))), ActionRegistry.androidIntentDefaults());
        JSONArray contents = thirdRequest.getJSONArray("contents");
        assertEquals(6, contents.length());
        assertEquals("signature-round-1", contents.getJSONObject(1).getJSONArray("parts").getJSONObject(0).getString("thoughtSignature"));
        assertEquals("keep-1", contents.getJSONObject(1).getJSONArray("parts").getJSONObject(0).getString("providerOpaque"));
        assertEquals("signature-round-2", contents.getJSONObject(3).getJSONArray("parts").getJSONObject(0).getString("thoughtSignature"));
        assertEquals("keep-2", contents.getJSONObject(3).getJSONArray("parts").getJSONObject(0).getString("providerOpaque"));
        JSONObject response = contents.getJSONObject(5).getJSONArray("parts").getJSONObject(0).getJSONObject("functionResponse");
        assertEquals("round-3-call", response.getString("id"));
        assertEquals("device.home", response.getString("name"));
    }
}
