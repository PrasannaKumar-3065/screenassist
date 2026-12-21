package p;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.Intent;
import p.security.SecretStore;
import p.ai.GeminiClient;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public final class MainActivitySmokeTest {
    @Test
    public void launchesIntoChat() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> assertEquals(activity.getResources().getBoolean(p.agent.R.bool.automation_edition)
                    ? "ScreenAgent Automation" : "ScreenAgent B", activity.getTitle()));
        }
    }

    @Test public void automationEditionShowsPersistentStopAndExplicitSettingsEntry() {
        Context context = ApplicationProvider.getApplicationContext();
        if (!context.getResources().getBoolean(p.agent.R.bool.automation_edition)) return;
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                android.view.ViewGroup root = (android.view.ViewGroup) activity.getWindow().getDecorView();
                android.widget.Button stop = findButton(root, "Stop session");
                assertEquals("Stop control must be exposed through the app UI", "Stop the current automation session",
                        stop.getContentDescription());
                findButton(root, "Automation Settings").performClick();
                assertTrue(containsText(root, "Screen text and screenshots are not sent to Gemini."));
                assertTrue(containsText(root, "Enabling the service does not start a session."));
                findButton(root, "Chat").performClick();
                assertTrue("Stop remains available after leaving Automation Settings",
                        findButton(root, "Stop session").getVisibility() == android.view.View.VISIBLE);
            });
        }
    }

    @Test public void receivesUserSharedTextInReviewContext() {
        Intent share = new Intent(Intent.ACTION_SEND).setClassName(targetPackageName(), "p.MainActivity").setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "A deliberately shared sample link: https://example.test/page");
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(share)) {
            long deadline = System.currentTimeMillis() + 3000;
            String received = "";
            while (System.currentTimeMillis() < deadline && received.isEmpty()) {
                java.util.concurrent.atomic.AtomicReference<String> value = new java.util.concurrent.atomic.AtomicReference<>("");
                scenario.onActivity(activity -> {
                    try {
                        java.lang.reflect.Field context = MainActivity.class.getDeclaredField("sharedContext");
                        context.setAccessible(true);
                        value.set((String) context.get(activity));
                    } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
                });
                received = value.get();
                if (received.isEmpty()) try { Thread.sleep(50); } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new AssertionError(e); }
            }
            assertEquals("A deliberately shared sample link: https://example.test/page", received);
        }
    }

    @Test public void actionSendMultipleRetainsImageOrderAndActualBytes() throws Exception {
        android.net.Uri red = fixtureUri("red.png");
        android.net.Uri blue = fixtureUri("blue.png");
        Intent share = new Intent(Intent.ACTION_SEND_MULTIPLE).setClassName(targetPackageName(), "p.MainActivity")
                .setType("image/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, new java.util.ArrayList<>(java.util.Arrays.asList(red, blue)))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(share)) {
            long deadline = System.currentTimeMillis() + 4000;
            java.util.List<GeminiClient.ImagePart> images = java.util.Collections.emptyList();
            while (System.currentTimeMillis() < deadline && images.size() < 2) {
                java.util.concurrent.atomic.AtomicReference<java.util.List<GeminiClient.ImagePart>> value = new java.util.concurrent.atomic.AtomicReference<>(java.util.Collections.emptyList());
                scenario.onActivity(activity -> {
                    try { java.lang.reflect.Field f = MainActivity.class.getDeclaredField("sharedImages"); f.setAccessible(true); value.set((java.util.List<GeminiClient.ImagePart>) f.get(activity)); }
                    catch (ReflectiveOperationException e) { throw new AssertionError(e); }
                });
                images = value.get();
                if (images.size() < 2) Thread.sleep(50);
            }
            assertEquals(2, images.size());
            assertEquals("image/png", images.get(0).mimeType);
            assertEquals("image/png", images.get(1).mimeType);
            org.junit.Assert.assertNotEquals(java.util.Arrays.toString(images.get(0).bytes), java.util.Arrays.toString(images.get(1).bytes));
        }
    }

    @Test public void actionSendReadsGrantedUriFromClipDataWhenStreamExtraIsAbsent() throws Exception {
        android.net.Uri red=fixtureUri("red.png");
        android.content.ClipData clip=new android.content.ClipData("shared image",new String[]{"image/png"},new android.content.ClipData.Item(red));
        Intent share=new Intent(Intent.ACTION_SEND).setClassName(targetPackageName(),"p.MainActivity").setType("image/png")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        share.setClipData(clip);
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(share)){
            long deadline=System.currentTimeMillis()+4000;
            int images=0;
            while(System.currentTimeMillis()<deadline&&images==0){
                java.util.concurrent.atomic.AtomicInteger count=new java.util.concurrent.atomic.AtomicInteger();
                scenario.onActivity(activity->{try{java.lang.reflect.Field f=MainActivity.class.getDeclaredField("sharedImages");f.setAccessible(true);count.set(((java.util.List<?>)f.get(activity)).size());}catch(ReflectiveOperationException e){throw new AssertionError(e);}});
                images=count.get();if(images==0)Thread.sleep(50);
            }
            assertEquals("The ClipData URI stream should be read while its temporary grant is active.",1,images);
        }
    }

    @Test
    public void apiKeyIsEncryptedAtRestAndCanBeCleared() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        SecretStore store = new SecretStore();
        SharedPreferences preferences = context.getSharedPreferences("screenagent.secure-settings", Context.MODE_PRIVATE);
        String previousKey = store.getApiKey(context);
        String key = "test-key-do-not-use";
        try {
            store.saveApiKey(context, key);
            assertEquals(key, store.getApiKey(context));
            org.junit.Assert.assertNotEquals(key, preferences.getString("gemini-api-key", null));
            store.clearApiKey(context);
            assertEquals("", store.getApiKey(context));
        } finally {
            store.clearApiKey(context);
            if (!previousKey.isEmpty()) store.saveApiKey(context, previousKey);
        }
    }

    @Test public void savedKeySurvivesNavigationAndSettingsExplainsBlankField() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        SecretStore store = new SecretStore(); String previousKey = store.getApiKey(context); store.saveApiKey(context, "synthetic-test-secret");
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                android.view.ViewGroup root = (android.view.ViewGroup) activity.findViewById(android.R.id.content).getRootView();
                findButton(root, "Settings").performClick();
                assertEquals(true, store.hasApiKey(context));
                assertEquals(true, containsText(root, "Gemini API key is saved securely on this device. The key is never shown here."));
                assertEquals(true, containsText(root, "Leave it blank to keep the saved key"));
                findButton(root, "Chat").performClick();
                findButton(root, "Settings").performClick();
                assertEquals(true, store.hasApiKey(context));
            });
        } finally { store.clearApiKey(context); if (!previousKey.isEmpty()) store.saveApiKey(context, previousKey); }
    }

    @Test public void mergedManifestExportsOnlyTheUserFacingActivityAndNoSensitivePermissions() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        android.content.pm.PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(),
                android.content.pm.PackageManager.GET_ACTIVITIES | android.content.pm.PackageManager.GET_SERVICES
                        | android.content.pm.PackageManager.GET_PROVIDERS | android.content.pm.PackageManager.GET_RECEIVERS
                        | android.content.pm.PackageManager.GET_PERMISSIONS);
        java.util.List<String> exported = new java.util.ArrayList<>();
        if (info.activities != null) for (android.content.pm.ActivityInfo activity : info.activities) if (activity.exported) exported.add(activity.name);
        assertEquals(java.util.Collections.singletonList("p.MainActivity"), exported);
        boolean automation = context.getPackageName().startsWith("p.agent.automation");
        boolean automationServiceFound = false;
        if (info.services != null) for (android.content.pm.ServiceInfo service : info.services) {
            if ("p.automation.service.ScreenAgentAccessibilityService".equals(service.name)) {
                automationServiceFound = true;
                assertEquals(automation, service.exported);
                if (automation) assertEquals("android.permission.BIND_ACCESSIBILITY_SERVICE", service.permission);
            } else {
                assertFalse(service.name + " must not be exported", service.exported);
            }
        }
        assertEquals("Service must be registered only in the automation flavor", automation, automationServiceFound);
        if (info.providers != null) for (android.content.pm.ProviderInfo provider : info.providers) assertFalse(provider.name + " must not be exported", provider.exported);
        if (info.receivers != null) for (android.content.pm.ActivityInfo receiver : info.receivers) assertFalse(receiver.name + " must not be exported", receiver.exported);
        String[] requested = info.requestedPermissions == null ? new String[0] : info.requestedPermissions;
        for (String permission : requested) {
            assertFalse("Unexpected sensitive/device-control permission: " + permission,
                    permission.contains("RECORD_AUDIO") || permission.contains("FOREGROUND_SERVICE")
                            || permission.contains("MEDIA_PROJECTION")
                            || permission.contains("MANAGE_EXTERNAL_STORAGE") || permission.contains("SYSTEM_ALERT_WINDOW"));
        }
        assertTrue(java.util.Arrays.asList(requested).contains(android.Manifest.permission.INTERNET));
    }

    private static android.widget.Button findButton(android.view.ViewGroup parent, String label) {
        for (int i=0;i<parent.getChildCount();i++) { android.view.View child=parent.getChildAt(i); if(child instanceof android.widget.Button && label.contentEquals(((android.widget.Button)child).getText())) return (android.widget.Button)child; if(child instanceof android.view.ViewGroup) try { return findButton((android.view.ViewGroup)child,label); } catch (AssertionError ignored) {} }
        throw new AssertionError("Button not found: " + label);
    }

    private static String targetPackageName() {
        return ApplicationProvider.getApplicationContext().getPackageName();
    }

    private static android.net.Uri fixtureUri(String name) {
        String testPackage = InstrumentationRegistry.getInstrumentation().getContext().getPackageName();
        return android.net.Uri.parse("content://" + testPackage + ".sharetest/" + name);
    }
    private static boolean containsText(android.view.ViewGroup parent, String expected) {
        for(int i=0;i<parent.getChildCount();i++){android.view.View child=parent.getChildAt(i);if(child instanceof android.widget.TextView && ((android.widget.TextView)child).getText().toString().contains(expected))return true;if(child instanceof android.view.ViewGroup && containsText((android.view.ViewGroup)child,expected))return true;}return false;
    }
}
