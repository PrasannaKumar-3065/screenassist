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
import java.nio.charset.StandardCharsets;

public final class GeminiClient implements LlmClient {
    public static final int CONNECT_TIMEOUT_MS=12000,READ_TIMEOUT_MS=45000,MAX_RESPONSE_BYTES=1_000_000,MAX_PROMPT_CHARS=20000;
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
        HttpURLConnection connection = (HttpURLConnection) new URL(endpoint,endpoint.getPath()+model+":generateContent").openConnection();
        connection.setConnectTimeout(connectTimeoutMs);
        connection.setReadTimeout(readTimeoutMs);
        Runnable cancel=connection::disconnect;token.onCancel(cancel);
        connection.setRequestMethod("POST");
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        connection.setRequestProperty("x-goog-api-key", apiKey);
        JSONObject body;
        try {
            body = new JSONObject().put("contents", new JSONArray().put(
                    new JSONObject().put("parts", new JSONArray().put(
                            new JSONObject().put("text", prompt))))).put("generationConfig",new JSONObject().put("responseMimeType","application/json"));
        } catch (JSONException e) {
            throw new IOException("Could not create Gemini request", e);
        }
        try {
            token.throwIfCancelled();
            try (OutputStream output = connection.getOutputStream()) {
                token.throwIfCancelled();
                output.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            token.throwIfCancelled();
            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            String response = readFully(stream,token);
            if (status < 200 || status >= 300) {
                throw apiError(status);
            }
            try {
                return new JSONObject(response).getJSONArray("candidates")
                        .getJSONObject(0).getJSONObject("content")
                        .getJSONArray("parts").getJSONObject(0).getString("text");
            } catch (JSONException e) {
                throw new IOException("Gemini returned an unexpected response", e);
            }
        } finally {
            token.remove(cancel);
            connection.disconnect();
        }
    }

    static IOException apiError(int status){if(status==401||status==403)return new IOException("Gemini rejected the API key. Check the key and project access.");if(status==429)return new IOException("Gemini quota or rate limit reached. Try again later.");if(status>=500)return new IOException("Gemini service is temporarily unavailable (HTTP "+status+").");return new IOException("Gemini request was rejected (HTTP "+status+").");}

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
