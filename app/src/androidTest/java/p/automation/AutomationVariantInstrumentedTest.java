package p.automation;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.view.accessibility.AccessibilityManager;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;

import p.automation.service.AccessibilityServiceManager;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public final class AutomationVariantInstrumentedTest {
    @Test public void variantApplicationIdentityAndAutomationResourceAreIsolated() {
        Context context = ApplicationProvider.getApplicationContext();
        boolean automation = context.getResources().getBoolean(p.agent.R.bool.automation_edition);
        assertEquals(automation ? "p.agent.automation.debug" : "p.agent.debug", context.getPackageName());
        assertEquals(automation, context.getPackageName().contains(".automation"));
        assertEquals(automation ? "ScreenAgent Automation" : "ScreenAgent B",
                context.getPackageManager().getApplicationLabel(context.getApplicationInfo()).toString());
    }

    @Test public void serviceIsSystemBoundAndDeclaresOnlyLifecycleCapabilities() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        PackageInfo packageInfo = context.getPackageManager().getPackageInfo(context.getPackageName(),
                PackageManager.GET_SERVICES | PackageManager.GET_META_DATA | PackageManager.GET_PERMISSIONS);
        ServiceInfo service = Arrays.stream(packageInfo.services)
                .filter(candidate -> "p.automation.service.ScreenAgentAccessibilityService".equals(candidate.name))
                .findFirst().orElse(null);
        boolean automation = context.getResources().getBoolean(p.agent.R.bool.automation_edition);
        assertEquals("The service must be registered only by the automation manifest", automation, service != null);
        if (service == null) return;
        assertTrue(service.exported);
        assertEquals("android.permission.BIND_ACCESSIBILITY_SERVICE", service.permission);
        assertEquals("ScreenAgent Automation", service.loadLabel(context.getPackageManager()).toString());
        assertNotNull(service.metaData);
        int xmlId = service.metaData.getInt(AccessibilityService.SERVICE_META_DATA, 0);
        assertTrue("Accessibility metadata must point to service XML", xmlId != 0);

        Resources serviceResources = context.getPackageManager().getResourcesForApplication(service.applicationInfo);
        try (XmlResourceParser parser = serviceResources.getXml(xmlId)) {
            while (parser.next() != org.xmlpull.v1.XmlPullParser.START_TAG
                    && parser.getEventType() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) { }
            assertEquals("accessibility-service", parser.getName());
            int descriptionId = parser.getAttributeResourceValue("http://schemas.android.com/apk/res/android",
                    "description", 0);
            assertTrue(descriptionId != 0);
            assertTrue(serviceResources.getText(descriptionId).toString().contains("explicitly request"));
            assertEquals(automation,parser.getAttributeBooleanValue("http://schemas.android.com/apk/res/android",
                    "canRetrieveWindowContent", false));
            int flags=parser.getAttributeIntValue("http://schemas.android.com/apk/res/android","accessibilityFlags",0);
            assertEquals(automation,(flags & AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS)!=0);
            assertEquals(automation,(flags & AccessibilityServiceInfo.FLAG_REQUEST_ACCESSIBILITY_BUTTON)!=0);
            int eventTypes=parser.getAttributeIntValue("http://schemas.android.com/apk/res/android","accessibilityEventTypes",0);
            int requiredEvents=android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                    | android.view.accessibility.AccessibilityEvent.TYPE_WINDOWS_CHANGED
                    | android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                    | android.view.accessibility.AccessibilityEvent.TYPE_VIEW_SCROLLED;
            assertEquals(automation,automation ? (eventTypes & requiredEvents)==requiredEvents : eventTypes==0);
            assertFalse(parser.getAttributeBooleanValue("http://schemas.android.com/apk/res/android",
                    "canPerformGestures", true));
            assertFalse(parser.getAttributeBooleanValue("http://schemas.android.com/apk/res/android",
                    "canTakeScreenshot", true));
            assertFalse(parser.getAttributeBooleanValue("http://schemas.android.com/apk/res/android",
                    "isAccessibilityTool", false));
        }

        String[] permissions = packageInfo.requestedPermissions == null
                ? new String[0] : packageInfo.requestedPermissions;
        assertTrue(Arrays.asList(permissions).contains("android.permission.INTERNET"));
        for (String permission : permissions) {
            assertFalse(permission, permission.contains("RECORD_AUDIO")
                    || permission.contains("FOREGROUND_SERVICE")
                    || permission.contains("SYSTEM_ALERT_WINDOW")
                    || permission.contains("MEDIA_PROJECTION")
                    || permission.contains("POST_NOTIFICATIONS")
                    || permission.contains("QUERY_ALL_PACKAGES"));
        }
    }

    @Test public void inspectorIsExplicitAndAvailableOnlyInAutomationEdition() {
        Context context=ApplicationProvider.getApplicationContext();
        boolean automation=context.getResources().getBoolean(p.agent.R.bool.automation_edition);
        androidx.test.core.app.ActivityScenario<p.MainActivity> scenario=androidx.test.core.app.ActivityScenario.launch(p.MainActivity.class);
        try {
            if(automation)androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Automation Settings"))
                    .perform(androidx.test.espresso.action.ViewActions.click());
            else androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Settings"))
                    .perform(androidx.test.espresso.action.ViewActions.click());
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Open Screen Inspector"))
                    .check(automation ? androidx.test.espresso.assertion.ViewAssertions.matches(
                            androidx.test.espresso.matcher.ViewMatchers.isDisplayed())
                            : androidx.test.espresso.assertion.ViewAssertions.doesNotExist());
            if(automation) {
                androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Open Screen Inspector")).perform(
                        androidx.test.espresso.action.ViewActions.click());
                androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Inspect current screen"))
                        .check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.isDisplayed()));
                androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Inspect current screen")).perform(
                        androidx.test.espresso.action.ViewActions.click());
                androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Start an active session before inspecting."))
                        .check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.isDisplayed()));
            }
        } finally { scenario.close(); }
    }

    @Test public void navigationTaskStatusAndTimelineAreChatOnlyAutomationControls() {
        Context context=ApplicationProvider.getApplicationContext();
        boolean automation=context.getResources().getBoolean(p.agent.R.bool.automation_edition);
        androidx.test.core.app.ActivityScenario<p.MainActivity> scenario=androidx.test.core.app.ActivityScenario.launch(p.MainActivity.class);
        try {
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Stop task"))
                    .check(automation ? androidx.test.espresso.assertion.ViewAssertions.matches(
                            androidx.test.espresso.matcher.ViewMatchers.isDisplayed())
                            : androidx.test.espresso.assertion.ViewAssertions.doesNotExist());
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Show activity timeline"))
                    .check(automation ? androidx.test.espresso.assertion.ViewAssertions.matches(
                            androidx.test.espresso.matcher.ViewMatchers.isDisplayed())
                            : androidx.test.espresso.assertion.ViewAssertions.doesNotExist());
        } finally { scenario.close(); }
    }

    @Test public void navigationCatalogAndToolSchemasAreScopedToAutomationEdition() {
        Context context=ApplicationProvider.getApplicationContext();
        boolean automation=context.getResources().getBoolean(p.agent.R.bool.automation_edition);
        p.integrations.catalog.ApplicationCatalog catalog=p.integrations.catalog.ApplicationCatalog.defaults(automation);
        assertEquals(automation,catalog.find("android.device")!=null);
        p.integrations.registry.ActionRegistry registry=p.integrations.registry.ActionRegistry.androidIntentDefaults();
        for(String id:new String[]{"device.launch_app","device.open_recents","device.switch_app","device.home","device.back","device.current_app"}){
            p.integrations.registry.ActionDefinition definition=registry.find(id);assertNotNull(definition);
            assertTrue("navigation retains the default confirmation rule outside a started Automation task",definition.capability.confirmationRequired);
        }
        if(!automation){
            assertFalse("standard edition does not expose automation navigation",new p.integrations.catalog.AndroidApplicationDiscovery(context)
                    .discover(catalog,registry).availableActions.stream().anyMatch(id->id.startsWith("device.")));
        }
    }

    @Test public void liveInspectionRequiresExplicitSessionAndReturnsLocalSnapshot() {
        Context context=ApplicationProvider.getApplicationContext();
        boolean automation=context.getResources().getBoolean(p.agent.R.bool.automation_edition);
        if(!automation)return;
        org.junit.Assume.assumeTrue("Accessibility service must be explicitly enabled by the device owner",
                AccessibilityServiceManager.isServiceEnabled(context));
        AccessibilityServiceManager manager=new AccessibilityServiceManager(context);
        long deadline=android.os.SystemClock.uptimeMillis()+2500;
        while(!manager.getStatus().connected && android.os.SystemClock.uptimeMillis()<deadline)
            android.os.SystemClock.sleep(50);
        org.junit.Assume.assumeTrue("Accessibility service is enabled but has not connected",manager.getStatus().connected);

        p.automation.controller.AutomationSessionController controller=
                p.automation.controller.AutomationSessionController.getProcessController();
        try(androidx.test.core.app.ActivityScenario<p.MainActivity> scenario=
                    androidx.test.core.app.ActivityScenario.launch(p.MainActivity.class)) {
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Start session"))
                    .perform(androidx.test.espresso.action.ViewActions.click());
            assertTrue("Session must start only through the visible Start session button",controller.isSessionStarted());
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Screen Inspector"))
                    .perform(androidx.test.espresso.action.ViewActions.click());
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Inspect current screen"))
                    .perform(androidx.test.espresso.action.ViewActions.click());
            p.automation.screen.ScreenSnapshot snapshot=null;
            long snapshotDeadline=android.os.SystemClock.uptimeMillis()+5000;
            while(snapshot==null && android.os.SystemClock.uptimeMillis()<snapshotDeadline) {
                snapshot=manager.getCurrentSnapshot();
                if(snapshot==null)android.os.SystemClock.sleep(50);
            }
            assertNotNull("Explicit inspector request should publish a local snapshot",snapshot);
            assertEquals(context.getPackageName(),snapshot.activePackage);
            assertTrue("ScreenAgent's own visible UI should expose semantic nodes",snapshot.nodeCount>0);
            assertTrue(manager.isCurrent(snapshot));
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Stop session"))
                    .perform(androidx.test.espresso.action.ViewActions.click());
            assertFalse(controller.isSessionStarted());
            org.junit.Assert.assertNull("Stop must invalidate the observation",manager.getCurrentSnapshot());
        } finally {
            controller.stop();manager.clearSnapshot();
        }
    }

    @Test public void enabledDetectionMatchesTheSystemAccessibilityServiceList() {
        Context context = ApplicationProvider.getApplicationContext();
        ComponentName expected=new ComponentName(context.getPackageName(),
                "p.automation.service.ScreenAgentAccessibilityService");
        boolean globalEnabled=android.provider.Settings.Secure.getInt(context.getContentResolver(),
                android.provider.Settings.Secure.ACCESSIBILITY_ENABLED,0)==1;
        String configured=android.provider.Settings.Secure.getString(context.getContentResolver(),
                android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        boolean configuredForApp=AccessibilityServiceManager.settingContainsComponent(configured,expected.flattenToString());
        AccessibilityManager systemManager = (AccessibilityManager) context.getSystemService(Context.ACCESSIBILITY_SERVICE);
        boolean listed = systemManager.getEnabledAccessibilityServiceList(
                android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK).stream()
                .anyMatch(info -> info.getResolveInfo() != null && info.getResolveInfo().serviceInfo != null
                        && new ComponentName(info.getResolveInfo().serviceInfo.packageName,
                        info.getResolveInfo().serviceInfo.name).equals(new ComponentName(context.getPackageName(),
                        "p.automation.service.ScreenAgentAccessibilityService")));
        boolean expectedEnabled=globalEnabled && (configuredForApp || listed);
        assertEquals(expectedEnabled, AccessibilityServiceManager.isServiceEnabled(context));
    }
}
