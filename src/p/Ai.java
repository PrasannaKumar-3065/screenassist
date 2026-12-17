package p;
import android.content.Context;
import android.util.Base64;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.Scanner;
import org.json.*;

class Ai {
  static File docs(Context c) { File d = new File(c.getFilesDir(), "docs"); d.mkdirs(); return d; }
  static synchronized void log(Context c, String s) {
    try (FileOutputStream o = c.openFileOutput("chat.txt", Context.MODE_APPEND)) { o.write((s + "\n\n").getBytes("UTF-8")); } catch (IOException e) {}
  }
  static String history(Context c) {
    try { String s = new String(Files.readAllBytes(new File(c.getFilesDir(), "chat.txt").toPath()), "UTF-8");
      return s.substring(Math.max(0, s.length() - 6000)); } catch (IOException e) { return ""; }
  }
  static JSONObject blob(String mime, byte[] data) throws JSONException {
    return new JSONObject().put("inline_data", new JSONObject().put("mime_type", mime).put("data", Base64.encodeToString(data, Base64.NO_WRAP)));
  }
  static String ask(Context c, String prompt, byte[] shot, boolean json) throws Exception {
    JSONArray parts = new JSONArray().put(new JSONObject().put("text", prompt));
    for (File f : docs(c).listFiles()) {
      String n = f.getName().toLowerCase();
      String mime = n.endsWith(".pdf") ? "application/pdf" : n.endsWith(".png") ? "image/png" : n.endsWith(".jpg") || n.endsWith(".jpeg") ? "image/jpeg" : "text/plain";
      parts.put(new JSONObject().put("text", "User document: " + f.getName())).put(blob(mime, Files.readAllBytes(f.toPath())));
    }
    if (shot != null) parts.put(new JSONObject().put("text", "Current screen:")).put(blob("image/jpeg", shot));
    JSONObject body = new JSONObject().put("contents", new JSONArray().put(new JSONObject().put("parts", parts)));
    if (json) body.put("generationConfig", new JSONObject().put("responseMimeType", "application/json"));
    android.content.SharedPreferences p = c.getSharedPreferences("c", 0);
    HttpURLConnection h = (HttpURLConnection) new URL("https://generativelanguage.googleapis.com/v1beta/models/" + p.getString("model", "gemini-3.8-flash") + ":generateContent").openConnection();
    h.setConnectTimeout(15000); h.setReadTimeout(90000); h.setDoOutput(true);
    h.setRequestProperty("Content-Type", "application/json");
    h.setRequestProperty("x-goog-api-key", p.getString("key", ""));
    try (OutputStream o = h.getOutputStream()) { o.write(body.toString().getBytes("UTF-8")); }
    int code = h.getResponseCode();
    String res = new Scanner(code == 200 ? h.getInputStream() : h.getErrorStream(), "UTF-8").useDelimiter("\\A").next();
    if (code != 200) throw new IOException("Gemini " + code + " " + new JSONObject(res).getJSONObject("error").optString("message"));
    JSONArray out = new JSONObject(res).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts");
    String text = "";
    for (int i = 0; i < out.length(); i++) text += out.getJSONObject(i).optString("text");
    return text;
  }
}
