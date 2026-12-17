package p;
import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.nio.file.*;

public class Main extends Activity implements View.OnClickListener {
  LinearLayout root; TextView chat; EditText input; ScrollView scroll;
  void row(String... names) {
    LinearLayout r = new LinearLayout(this);
    for (String n : names) { Button b = new Button(this); b.setText(n); b.setOnClickListener(this); r.addView(b, new LinearLayout.LayoutParams(0, -2, 1)); }
    root.addView(r);
  }
  protected void onCreate(Bundle s) {
    super.onCreate(s);
    root = new LinearLayout(this); root.setOrientation(1); root.setPadding(20, 20, 20, 20); root.setFitsSystemWindows(true);
    row("Settings", "Upload", "Files");
    row("Overlay on", "Overlay off");
    chat = new TextView(this); chat.setTextSize(16); chat.setTextIsSelectable(true);
    scroll = new ScrollView(this); scroll.addView(chat); root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    input = new EditText(this); input.setHint("Message or task"); root.addView(input);
    row("Chat", "Do on phone");
    setContentView(root);
  }
  protected void onResume() { super.onResume(); refresh(); }
  void refresh() { chat.setText(Ai.history(this)); scroll.post(new Runnable() { public void run() { scroll.fullScroll(View.FOCUS_DOWN); }}); }
  void toast(String s) { Toast.makeText(this, s, 1).show(); }

  public void onClick(View v) {
    String b = ((Button) v).getText().toString();
    final String msg = input.getText().toString().trim();
    if (b.equals("Settings")) settings();
    else if (b.equals("Upload")) startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/pdf", "image/png", "image/jpeg", "text/*"}), 1);
    else if (b.equals("Files")) {
      String list = "";
      for (File f : Ai.docs(this).listFiles()) list += f.getName() + "\n";
      new AlertDialog.Builder(this).setTitle("Your documents").setMessage(list.isEmpty() ? "None yet" : list).setPositiveButton("Close", null)
        .setNegativeButton("Delete all", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { for (File f : Ai.docs(Main.this).listFiles()) f.delete(); }}).show();
    }
    else if (b.equals("Chat")) {
      if (msg.isEmpty()) return;
      input.setText(""); Ai.log(this, "You: " + msg); refresh();
      new Thread() { public void run() {
        try { Ai.log(Main.this, "AI: " + Ai.ask(Main.this, "You are the user's assistant. Use their documents when relevant.\nChat so far:\n" + Ai.history(Main.this), null, false)); }
        catch (Exception e) { Ai.log(Main.this, "Error: " + e.getMessage()); }
        runOnUiThread(new Runnable() { public void run() { refresh(); }});
      }}.start();
    }
    else if (!getSharedPreferences("c", 0).getBoolean("chat", false) && checkSelfPermission("android.permission.RECORD_AUDIO") != 0) requestPermissions(new String[]{"android.permission.RECORD_AUDIO"}, 2);
    else if (Agent.self == null) { toast("Turn on ScreenAgent here, then try again"); startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
    else if (b.equals("Overlay on")) Agent.self.on();
    else if (b.equals("Overlay off")) Agent.self.off();
    else if (!msg.isEmpty()) { input.setText(""); Agent.self.on(); moveTaskToBack(true); Agent.self.task(msg); }
  }

  void settings() {
    final SharedPreferences p = getSharedPreferences("c", 0);
    LinearLayout l = new LinearLayout(this); l.setOrientation(1);
    final EditText key = new EditText(this); key.setHint("Gemini API key"); key.setInputType(129); key.setText(p.getString("key", ""));
    final EditText model = new EditText(this); model.setText(p.getString("model", "gemini-3.8-flash"));
    final CheckBox chatMode = new CheckBox(this); chatMode.setText("Bubble opens chat box (unchecked: voice)"); chatMode.setChecked(p.getBoolean("chat", false));
    l.addView(key); l.addView(model); l.addView(chatMode);
    new AlertDialog.Builder(this).setTitle("Settings").setView(l).setPositiveButton("Save", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
      p.edit().putString("key", key.getText().toString().trim()).putString("model", model.getText().toString().trim()).putBoolean("chat", chatMode.isChecked()).apply();
      if (Agent.self != null) Agent.self.off();
      toast("Saved. Tap Overlay on"); }}).show();
  }

  protected void onActivityResult(int req, int res, Intent data) {
    if (res != RESULT_OK || data == null) return;
    Uri u = data.getData();
    try (Cursor c = getContentResolver().query(u, new String[]{"_display_name"}, null, null, null); InputStream in = getContentResolver().openInputStream(u)) {
      c.moveToFirst();
      String name = new File(c.getString(0)).getName();
      Files.copy(in, new File(Ai.docs(this), name).toPath(), StandardCopyOption.REPLACE_EXISTING);
      toast("Added " + name);
    } catch (Exception e) { toast("Upload failed: " + e.getMessage()); }
  }
}
