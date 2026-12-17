package p;

import static org.junit.Assert.assertEquals;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import android.content.Context;
import android.content.SharedPreferences;
import p.security.SecretStore;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public final class MainActivitySmokeTest {
    @Test
    public void launchesIntoChat() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> assertEquals("ScreenAgent B", activity.getTitle()));
        }
    }

    @Test
    public void apiKeyIsEncryptedAtRestAndCanBeCleared() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        SecretStore store = new SecretStore();
        String key = "test-key-do-not-use";
        store.saveApiKey(context, key);
        assertEquals(key, store.getApiKey(context));
        SharedPreferences preferences = context.getSharedPreferences("screenagent.secure-settings", Context.MODE_PRIVATE);
        org.junit.Assert.assertNotEquals(key, preferences.getString("gemini-api-key", null));
        store.clearApiKey(context);
        assertEquals("", store.getApiKey(context));
    }
}
