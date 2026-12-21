package p.ai;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.ConnectException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.LinkedHashMap;

import p.integrations.registry.ActionDefinition;
import p.integrations.registry.ActionRegistry;
import p.integrations.registry.ArgumentSpec;
import p.integrations.api.ActionRequest;
import p.integrations.validation.ActionValidator;
import p.integrations.validation.ValidationResult;

public final class GeminiClient implements LlmClient {
    public static final int CONNECT_TIMEOUT_MS=12000,READ_TIMEOUT_MS=45000,MAX_RESPONSE_BYTES=1_000_000,MAX_PROMPT_CHARS=20000;
    public static final int MAX_IMAGE_PARTS=5;
    public static final long MAX_IMAGE_BYTES=10L*1024L*1024L;
    public static final int MAX_FUNCTION_CALLS=4, MAX_FUNCTION_RESPONSE_CHARS=4000;
    public static final int MAX_FUNCTION_REQUEST_BYTES=1_100_000;
    private final URL endpoint;
    private final int connectTimeoutMs,readTimeoutMs;
    public GeminiClient(){this(defaultEndpoint(),CONNECT_TIMEOUT_MS,READ_TIMEOUT_MS);}
    GeminiClient(URL endpoint){this(endpoint,CONNECT_TIMEOUT_MS,READ_TIMEOUT_MS);}
    GeminiClient(URL endpoint,int connectTimeoutMs,int readTimeoutMs){this.endpoint=endpoint;this.connectTimeoutMs=connectTimeoutMs;this.readTimeoutMs=readTimeoutMs;}
    private static URL defaultEndpoint(){try{return new URL("https://generativelanguage.googleapis.com/v1beta/models/");}catch(java.net.MalformedURLException e){throw new IllegalStateException(e);}}
    @Override
    public String generate(String prompt, String apiKey, String model) throws IOException {
        return generate(prompt,apiKey,model,new CancellationToken());
    }
    @Override
    public String generate(String prompt, String apiKey, String model,CancellationToken token) throws IOException {
        if(prompt.length()>MAX_PROMPT_CHARS)throw new IOException("Question and excerpts exceed the context limit.");
        JSONObject body;
        try { body = requestBody(prompt, java.util.Collections.emptyList()); }
        catch (JSONException e) { throw new IOException("Could not create Gemini request", e); }
        return perform(body, apiKey, model, token);
    }

    public String generateWithImages(String prompt, String apiKey, String model, List<ImagePart> images, CancellationToken token) throws IOException {
        if (prompt.length() > MAX_PROMPT_CHARS) throw new IOException("Question and shared context exceed the context limit.");
        JSONObject body;
        try { body = requestBody(prompt, images); }
        catch (JSONException e) { throw new IOException("Could not create Gemini image request", e); }
        return perform(body, apiKey, model, token);
    }

    /** Sends registry-derived declarations in AUTO mode. The full model Content is retained for continuation. */
    public ToolTurn generateWithFunctions(String prompt, String apiKey, String model,
                                          ActionRegistry registry, CancellationToken token) throws IOException {
        if (prompt == null || prompt.length() > MAX_PROMPT_CHARS) throw new IOException("Question and context exceed the limit.");
        try {
            JSONObject body = functionRequestBody(prompt, registry);
            JSONObject response = performResponse(body, apiKey, model, token);
            JSONObject content = response.getJSONArray("candidates").getJSONObject(0).getJSONObject("content");
            ArrayList<JSONObject> history = copyContents(body.getJSONArray("contents"));
            history.add(new JSONObject(content.toString()));
            List<FunctionCall> calls = parseFunctionCalls(content);
            if (!calls.isEmpty()) return ToolTurn.proposed(response, content, calls, history);
            String text = responseText(content);
            if (text.isEmpty()) throw new IOException("Gemini returned neither a response nor a supported function call.");
            return ToolTurn.text(text, history);
        } catch (JSONException e) { throw new IOException("Gemini returned an unexpected function-calling response.", e); }
    }

    /** Continues an automation conversation while retaining every exact Gemini Content turn. */
    public ToolTurn continueWithFunctionTurn(ToolTurn previous, List<FunctionResult> results,
                                             String apiKey, String model, ActionRegistry registry,
                                             CancellationToken token) throws IOException {
        if (previous == null || !previous.hasProposals() || results == null
                || results.size() != previous.calls.size() || results.isEmpty())
            throw new IOException("Gemini function results do not match the previous model turn.");
        try {
            JSONObject body = continuationBody(previous.history, results, registry);
            JSONObject response = performResponse(body, apiKey, model, token);
            JSONObject content = response.getJSONArray("candidates").getJSONObject(0).getJSONObject("content");
            ArrayList<JSONObject> history = copyContents(body.getJSONArray("contents"));
            history.add(new JSONObject(content.toString()));
            List<FunctionCall> calls = parseFunctionCalls(content);
            if (!calls.isEmpty()) return ToolTurn.proposed(response, content, calls, history);
            String text = responseText(content);
            if (text.isEmpty()) throw new IOException("Gemini returned an empty continuation response.");
            return ToolTurn.text(text, history);
        } catch (JSONException e) { throw new IOException("Gemini returned an unexpected continuation response.", e); }
    }

    /** Forces the explicitly requested external email-composition route to its single structured action. */
    public ToolTurn generateEmailCompose(String prompt, String apiKey, String model,
                                         ActionRegistry registry, CancellationToken token) throws IOException {
        if (prompt == null || prompt.length() > MAX_PROMPT_CHARS) throw new IOException("Email request and context exceed the limit.");
        try {
            JSONObject body = emailComposeRequestBody(prompt, registry);
            JSONObject response = performResponse(body, apiKey, model, token);
            JSONObject candidate = response.getJSONArray("candidates").getJSONObject(0);
            JSONObject content = candidate.getJSONObject("content");
            List<FunctionCall> calls = parseFunctionCalls(content);
            if (calls.size() != 1 || !"email.compose".equals(calls.get(0).name))
                throw new IOException("Gemini did not return the required structured email action. Retry or cancel; no email was opened.");
            ArrayList<JSONObject> history = new ArrayList<>();
            history.add(new JSONObject().put("role","user").put("parts",new JSONArray().put(new JSONObject().put("text",prompt))));
            history.add(new JSONObject(content.toString()));
            return ToolTurn.proposed(response, content, calls, history);
        } catch (JSONException e) { throw new IOException("Gemini returned an invalid structured email response. Retry or cancel; no email was opened.", e); }
    }

    static JSONObject functionRequestBody(String prompt, ActionRegistry registry) throws JSONException, IOException {
        JSONObject body=requestBody(prompt,java.util.Collections.emptyList());
        // JSON MIME-constrained output conflicts with native function calling on GenerateContent.
        body.remove("generationConfig");
        JSONArray declarations=functionDeclarations(registry);
        if(declarations.length()>0){
            body.put("tools",new JSONArray().put(new JSONObject().put("functionDeclarations",declarations)));
            body.put("toolConfig",new JSONObject().put("functionCallingConfig",new JSONObject().put("mode","AUTO")));
        }
        ensureFunctionRequestBound(body);
        return body;
    }

    static JSONObject emailComposeRequestBody(String prompt, ActionRegistry registry) throws JSONException, IOException {
        JSONObject body = requestBody(prompt, java.util.Collections.emptyList());
        body.remove("generationConfig");
        ActionDefinition email = registry == null ? null : registry.find("email.compose");
        if (email == null || email.capability.availability != p.integrations.api.ActionCapability.Availability.AVAILABLE)
            throw new IOException("Structured email composition is not available.");
        JSONArray all = functionDeclarations(registry);
        JSONArray onlyEmail = new JSONArray();
        for (int i = 0; i < all.length(); i++) {
            JSONObject declaration = all.getJSONObject(i);
            if ("email.compose".equals(declaration.optString("name"))) onlyEmail.put(declaration);
        }
        if (onlyEmail.length() != 1) throw new IOException("Structured email declaration is unavailable.");
        body.put("tools", new JSONArray().put(new JSONObject().put("functionDeclarations", onlyEmail)));
        body.put("toolConfig", new JSONObject().put("functionCallingConfig",
                new JSONObject().put("mode", "ANY").put("allowedFunctionNames", new JSONArray().put("email.compose"))));
        ensureFunctionRequestBound(body);
        return body;
    }

    /** Continues the exact model turn after application execution; thought signatures stay in modelContent. */
    public String continueAfterFunction(String prompt, JSONObject originalModelContent,
                                        List<FunctionResult> results, String apiKey, String model,
                                        ActionRegistry registry, CancellationToken token) throws IOException {
        if (prompt == null || prompt.length() > MAX_PROMPT_CHARS || originalModelContent == null
                || results == null || results.isEmpty() || results.size() > MAX_FUNCTION_CALLS)
            throw new IOException("Gemini continuation exceeds the safe request limits.");
        try {
            JSONObject body = continuationBody(prompt, originalModelContent, results, registry);
            JSONObject response = performResponse(body, apiKey, model, token);
            JSONObject content = response.getJSONArray("candidates").getJSONObject(0).getJSONObject("content");
            if (!parseFunctionCalls(content).isEmpty()) throw new IOException("Gemini proposed another action; it must be reviewed separately.");
            String text = responseText(content);
            if (text.isEmpty()) throw new IOException("Gemini returned an empty continuation response.");
            return text;
        } catch (JSONException e) { throw new IOException("Gemini returned an unexpected continuation response.", e); }
    }

    static JSONObject continuationBody(String prompt, JSONObject originalModelContent,
                                       List<FunctionResult> results, ActionRegistry registry) throws JSONException, IOException {
            JSONObject priorModelTurn = new JSONObject(originalModelContent.toString());
            if (!priorModelTurn.has("role")) priorModelTurn.put("role", "model");
            JSONArray contents = new JSONArray()
                    .put(new JSONObject().put("role", "user").put("parts", new JSONArray().put(new JSONObject().put("text", prompt))))
                    .put(priorModelTurn);
            JSONArray responseParts = new JSONArray();
            int responseChars = 0;
            for (FunctionResult result : results) {
                if (result == null || result.name == null || !result.name.matches("[A-Za-z_][A-Za-z0-9_.-]{0,63}"))
                    throw new IOException("Gemini continuation contains an invalid function result.");
                String payload = result.response == null ? "{}" : result.response.toString();
                responseChars += payload.length();
                if (responseChars > MAX_FUNCTION_RESPONSE_CHARS) throw new IOException("Function results exceed the safe response limit.");
                JSONObject functionResponse = new JSONObject().put("name", result.name)
                        .put("response", result.response == null ? new JSONObject() : result.response);
                if (result.callId != null && !result.callId.isEmpty()) functionResponse.put("id", result.callId);
                responseParts.put(new JSONObject().put("functionResponse", functionResponse));
            }
            contents.put(new JSONObject().put("role", "user").put("parts", responseParts));
            JSONObject body = new JSONObject().put("contents", contents)
                    .put("generationConfig", new JSONObject());
            JSONArray declarations = functionDeclarations(registry);
            if (declarations.length() > 0) {
                body.put("tools", new JSONArray().put(new JSONObject().put("functionDeclarations", declarations)));
                body.put("toolConfig", new JSONObject().put("functionCallingConfig", new JSONObject().put("mode", "AUTO")));
            }
            ensureFunctionRequestBound(body);
            return body;
    }

    static JSONObject continuationBody(List<JSONObject> previousContents,List<FunctionResult> results,
                                       ActionRegistry registry) throws JSONException,IOException {
        if(previousContents==null||previousContents.size()<2||results==null||results.isEmpty()||results.size()>MAX_FUNCTION_CALLS)
            throw new IOException("Gemini continuation exceeds the safe request limits.");
        JSONArray contents=new JSONArray();int requestChars=0;
        for(JSONObject item:previousContents){if(item==null)throw new IOException("Gemini conversation history is incomplete.");JSONObject copy=new JSONObject(item.toString());requestChars+=copy.toString().length();if(requestChars>MAX_FUNCTION_REQUEST_BYTES)throw new IOException("Gemini conversation history exceeds the safe size limit.");contents.put(copy);}
        JSONArray responseParts=new JSONArray();int responseChars=0;
        for(FunctionResult result:results){
            if(result==null||result.name==null||!result.name.matches("[A-Za-z_][A-Za-z0-9_.-]{0,63}"))throw new IOException("Gemini continuation contains an invalid function result.");
            String payload=result.response==null?"{}":result.response.toString();responseChars+=payload.length();
            if(responseChars>MAX_FUNCTION_RESPONSE_CHARS)throw new IOException("Function results exceed the safe response limit.");
            JSONObject functionResponse=new JSONObject().put("name",result.name).put("response",result.response==null?new JSONObject():new JSONObject(result.response.toString()));
            if(result.callId!=null&&!result.callId.isEmpty())functionResponse.put("id",result.callId);
            responseParts.put(new JSONObject().put("functionResponse",functionResponse));
        }
        contents.put(new JSONObject().put("role","user").put("parts",responseParts));
        JSONObject body=new JSONObject().put("contents",contents).put("generationConfig",new JSONObject());
        JSONArray declarations=functionDeclarations(registry);
        if(declarations.length()>0)body.put("tools",new JSONArray().put(new JSONObject().put("functionDeclarations",declarations)))
                .put("toolConfig",new JSONObject().put("functionCallingConfig",new JSONObject().put("mode","AUTO")));
        ensureFunctionRequestBound(body);return body;
    }

    private static ArrayList<JSONObject> copyContents(JSONArray contents)throws JSONException{
        ArrayList<JSONObject> copy=new ArrayList<>();for(int i=0;i<contents.length();i++)copy.add(new JSONObject(contents.getJSONObject(i).toString()));return copy;
    }

    private static void ensureFunctionRequestBound(JSONObject body) throws IOException {
        if(body.toString().getBytes(StandardCharsets.UTF_8).length>MAX_FUNCTION_REQUEST_BYTES)
            throw new IOException("Gemini function request exceeds the safe size limit.");
    }

    public static JSONArray functionDeclarations(ActionRegistry registry) throws JSONException {
        JSONArray declarations = new JSONArray();
        if (registry == null) return declarations;
        for (ActionDefinition definition : registry.definitions().values()) {
            if (definition.capability.availability != p.integrations.api.ActionCapability.Availability.AVAILABLE) continue;
            JSONObject properties = new JSONObject();
            JSONArray required = new JSONArray();
            for (Map.Entry<String, ArgumentSpec> entry : definition.arguments.entrySet()) {
                ArgumentSpec spec = entry.getValue();
                if (!spec.modelVisible) continue;
                JSONObject property = new JSONObject().put("type", geminiType(spec.type));
                if (!spec.description.isEmpty()) property.put("description", spec.description);
                if (spec.type == ArgumentSpec.Type.ARRAY)
                    property.put("items", new JSONObject().put("type", geminiType(spec.itemType == null ? ArgumentSpec.Type.STRING : spec.itemType)));
                properties.put(entry.getKey(), property);
                if (spec.required) required.put(entry.getKey());
            }
            JSONObject parameters = new JSONObject().put("type", "OBJECT").put("properties", properties);
            if (required.length() > 0) parameters.put("required", required);
            declarations.put(new JSONObject().put("name", definition.capability.actionId)
                    .put("description", definition.capability.description).put("parameters", parameters));
        }
        return declarations;
    }

    public static boolean argumentsUseOnlyDeclaredFields(JSONObject arguments, ActionDefinition definition) throws JSONException {
        JSONArray keys=arguments.names();if(keys==null)return true;
        for(int i=0;i<keys.length();i++) {
            ArgumentSpec spec=definition.arguments.get(keys.getString(i));
            if(spec==null||!spec.modelVisible)return false;
        }
        return true;
    }

    public static ActionRequest validateFunctionCall(FunctionCall call,ActionRegistry registry) throws IOException {
        if(call==null||registry==null)throw new IOException("Action proposal is missing.");
        ActionDefinition definition=registry.find(call.name);
        if(definition==null||definition.capability.availability!=p.integrations.api.ActionCapability.Availability.AVAILABLE)
            throw new IOException("Action proposal is not available.");
        try {
            if(!argumentsUseOnlyDeclaredFields(call.arguments,definition))throw new IOException("Action proposal contains an application-only field.");
            JSONObject normalizedArguments = new JSONObject(call.arguments.toString());
            if ("email.compose".equals(call.name)) {
                if (!normalizedArguments.has("to")) normalizedArguments.put("to", new JSONArray());
                if (!normalizedArguments.has("cc")) normalizedArguments.put("cc", new JSONArray());
                if (!normalizedArguments.has("bcc")) normalizedArguments.put("bcc", new JSONArray());
                if (!normalizedArguments.has("subject")) normalizedArguments.put("subject", "");
                if (!normalizedArguments.has("attachment_requested")) normalizedArguments.put("attachment_requested", false);
                if (!normalizedArguments.has("attachment_hint")) normalizedArguments.put("attachment_hint", "");
            }
            ActionRequest raw=ActionRequest.create(ActionRequest.CURRENT_SCHEMA_VERSION,call.name,argumentsAsMap(normalizedArguments),java.util.Collections.emptyList());
            ValidationResult validation=new ActionValidator(registry).validate(raw,java.util.Collections.emptySet());
            if(!validation.isValid())throw new IOException("Action proposal arguments were rejected.");
            return validation.action.request();
        } catch(JSONException|IllegalArgumentException e) { throw new IOException("Action proposal is malformed.",e); }
    }

    private static String geminiType(ArgumentSpec.Type type) {
        switch (type) {
            case INTEGER: return "INTEGER";
            case NUMBER: return "NUMBER";
            case BOOLEAN: return "BOOLEAN";
            case OBJECT: return "OBJECT";
            case ARRAY: return "ARRAY";
            case STRING: default: return "STRING";
        }
    }

    private static List<FunctionCall> parseFunctionCalls(JSONObject content) throws JSONException, IOException {
        ArrayList<FunctionCall> calls = new ArrayList<>();
        JSONArray parts = content.getJSONArray("parts");
        for (int i = 0; i < parts.length(); i++) {
            JSONObject call = parts.getJSONObject(i).optJSONObject("functionCall");
            if (call == null) continue;
            if (calls.size() >= MAX_FUNCTION_CALLS) throw new IOException("Gemini proposed too many actions in one response.");
            String name = call.optString("name", "");
            JSONObject args = call.optJSONObject("args");
            if (!name.matches("[A-Za-z_][A-Za-z0-9_.-]{0,63}") || args == null)
                throw new IOException("Gemini returned a malformed action proposal.");
            String id = call.optString("id", "");
            calls.add(new FunctionCall(name, args, id.isEmpty() ? null : id));
        }
        return calls;
    }

    private static String responseText(JSONObject content) throws JSONException {
        JSONArray parts = content.getJSONArray("parts");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < parts.length(); i++) out.append(parts.getJSONObject(i).optString("text", ""));
        return out.toString();
    }

    public static Map<String,Object> argumentsAsMap(JSONObject object) throws JSONException {
        LinkedHashMap<String,Object> values=new LinkedHashMap<>();
        JSONArray names=object.names();
        if(names==null)return values;
        for(int i=0;i<names.length();i++) {
            String name=names.getString(i);Object value=object.get(name);
            if(value instanceof JSONObject)value=argumentsAsMap((JSONObject)value);
            else if(value instanceof JSONArray){JSONArray array=(JSONArray)value;ArrayList<Object> items=new ArrayList<>();for(int j=0;j<array.length();j++){Object item=array.get(j);if(item instanceof JSONObject)item=argumentsAsMap((JSONObject)item);else if(item==JSONObject.NULL)item=null;items.add(item);}value=items;}
            else if(value==JSONObject.NULL)value=null;
            values.put(name,value);
        }
        return values;
    }

    public static final class FunctionCall {
        public final String name, callId;
        public final JSONObject arguments;
        public FunctionCall(String name, JSONObject arguments, String callId) { this.name=name;this.arguments=arguments;this.callId=callId; }
    }
    public static final class FunctionResult {
        public final String name, callId;
        public final JSONObject response;
        public FunctionResult(String name, String callId, JSONObject response) { this.name=name;this.callId=callId;this.response=response; }
    }
    public static final class ToolTurn {
        public final String text;
        public final JSONObject modelContent;
        public final List<FunctionCall> calls;
        public final JSONObject providerResponse;
        private final List<JSONObject> history;
        private ToolTurn(String text, JSONObject response, JSONObject content, List<FunctionCall> calls,List<JSONObject> history) { this.text=text;this.providerResponse=response;this.modelContent=content;this.calls=java.util.Collections.unmodifiableList(new ArrayList<>(calls));this.history=Collections.unmodifiableList(new ArrayList<>(history)); }
        static ToolTurn text(String text,List<JSONObject> history) { return new ToolTurn(text,null,null,java.util.Collections.emptyList(),history); }
        static ToolTurn proposed(JSONObject response, JSONObject content, List<FunctionCall> calls,List<JSONObject> history) { return new ToolTurn(null,response,content,calls,history); }
        public static ToolTurn textResponse(String text){return text(text,Collections.emptyList());}
        public static ToolTurn proposal(JSONObject content,List<FunctionCall> calls){return proposed(null,content,calls,Collections.emptyList());}
        public boolean hasProposals() { return !calls.isEmpty(); }
    }

    public static final class ImagePart {
        public final String mimeType;
        public final byte[] bytes;
        public ImagePart(String mimeType, byte[] bytes) { this.mimeType = mimeType; this.bytes = bytes.clone(); }
    }

    static JSONObject requestBody(String prompt, List<ImagePart> images) throws JSONException, IOException {
        if (prompt == null || prompt.length() > MAX_PROMPT_CHARS) throw new IOException("Question and context exceed the limit.");
        if (images == null || images.size() > MAX_IMAGE_PARTS) throw new IOException("At most 5 images can be sent in one request.");
        JSONArray parts = new JSONArray().put(new JSONObject().put("text", prompt));
        long totalImageBytes = 0;
        for (ImagePart image : images) {
            if (image == null || image.bytes == null) throw new IOException("An image attachment is invalid.");
            totalImageBytes += image.bytes.length;
            if (totalImageBytes > MAX_IMAGE_BYTES) throw new IOException("Image attachments exceed the 10 MiB request limit.");
            if (!("image/jpeg".equals(image.mimeType) || "image/png".equals(image.mimeType) || "image/webp".equals(image.mimeType) || "image/gif".equals(image.mimeType))) throw new IOException("Unsupported image MIME type.");
            parts.put(new JSONObject().put("inlineData", new JSONObject().put("mimeType", image.mimeType)
                    .put("data", Base64.getEncoder().encodeToString(image.bytes))));
        }
        return new JSONObject().put("contents", new JSONArray().put(new JSONObject().put("parts", parts)))
                .put("generationConfig", new JSONObject().put("responseMimeType", "application/json"));
    }

    /** Converts Gemini's structured visual-analysis JSON into readable chat text. */
    public static String formatImageResponse(String raw) throws IOException {
        final JSONObject object;
        try { object = new JSONObject(raw); }
        catch (JSONException e) { throw new IOException("Gemini returned malformed image analysis.", e); }
        StringBuilder answer = new StringBuilder();
        String summary = object.optString("summary", object.optString("answer", "")).trim();
        if (!summary.isEmpty()) answer.append(summary);
        for (int i = 1; i <= 5; i++) {
            JSONObject image = object.optJSONObject("image_" + i);
            if (image == null) continue;
            String description = image.optString("description", "").trim();
            if (!description.isEmpty()) {
                if (answer.length() > 0) answer.append("\n");
                answer.append("Image ").append(i).append(": ").append(description);
            }
        }
        if (answer.length() == 0) throw new IOException("Gemini response did not include an answer or image description.");
        return answer.toString();
    }

    private String perform(JSONObject body, String apiKey, String model, CancellationToken token) throws IOException {
        JSONObject response = performResponse(body, apiKey, model, token);
        try {
            return response.getJSONArray("candidates").getJSONObject(0).getJSONObject("content")
                    .getJSONArray("parts").getJSONObject(0).getString("text");
        } catch (JSONException e) { throw new IOException("Gemini returned an unexpected response", e); }
    }

    private JSONObject performResponse(JSONObject body, String apiKey, String model, CancellationToken token) throws IOException {
        validateApiKey(apiKey);
        validateModel(model);
        HttpURLConnection connection = (HttpURLConnection) new URL(endpoint,endpoint.getPath()+model+":generateContent").openConnection();
        connection.setConnectTimeout(connectTimeoutMs);
        connection.setReadTimeout(readTimeoutMs);
        Runnable cancel=connection::disconnect;token.onCancel(cancel);
        connection.setRequestMethod("POST");
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        connection.setRequestProperty("x-goog-api-key", apiKey);
        try {
            token.throwIfCancelled();
            byte[] requestBytes=body.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(requestBytes.length);
            try (OutputStream output = connection.getOutputStream()) {
                token.throwIfCancelled();
                output.write(requestBytes);
            }
            token.throwIfCancelled();
            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            String response = readFully(stream,token);
            if (status < 200 || status >= 300) {
                throw apiError(status);
            }
            try { return new JSONObject(response); }
            catch (JSONException e) { throw new IOException("Gemini returned an unexpected response", e); }
        } finally {
            token.remove(cancel);
            connection.disconnect();
        }
    }

    static IOException apiError(int status){if(status==401||status==403)return new IOException("Gemini rejected the API key. Check the key and project access.");if(status==429)return new IOException("Gemini quota or rate limit reached. Try again later.");if(status>=500)return new IOException("Gemini service is temporarily unavailable (HTTP "+status+").");return new IOException("Gemini request was rejected (HTTP "+status+").");}

    public static String userMessage(Throwable error) {
        if (hasCause(error, SocketTimeoutException.class)) return "Gemini request timed out. Check your connection and try again.";
        if (hasCause(error, UnknownHostException.class) || hasCause(error, ConnectException.class)
                || hasCause(error, SocketException.class)) return "Could not reach Gemini. Check your internet connection and try again.";
        String message = error == null ? null : error.getMessage();
        if (message == null || message.trim().isEmpty()) return "Gemini request failed. Please try again.";
        return message;
    }

    private static boolean hasCause(Throwable error, Class<?> expected) {
        for (Throwable current = error; current != null; current = current.getCause())
            if (expected.isInstance(current)) return true;
        return false;
    }

    public static void validateModel(String model) throws IOException {
        if (model == null || !model.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,127}"))
            throw new IOException("Gemini model name is invalid.");
    }

    private static void validateApiKey(String apiKey) throws IOException {
        if (apiKey == null || apiKey.isEmpty() || apiKey.length() > 512
                || apiKey.indexOf('\r') >= 0 || apiKey.indexOf('\n') >= 0)
            throw new IOException("Gemini API key is missing or invalid.");
    }

    private static String readFully(InputStream input,CancellationToken token) throws IOException {
        if (input == null) return "";
        try (InputStream stream = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = stream.read(buffer)) != -1) {token.throwIfCancelled();if(output.size()+count>MAX_RESPONSE_BYTES)throw new IOException("Gemini response exceeded the size limit.");output.write(buffer, 0, count);}
            token.throwIfCancelled();
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }
}
