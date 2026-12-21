package p.integrations.catalog;

import android.content.pm.PackageManager;
import android.widget.Button;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import p.MainActivity;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class ApplicationCatalogInstrumentedTest {
    @Test public void integrationScreenShowsCatalogAndScopedPackageDiscovery(){
        android.content.Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        try{String[] permissions=context.getPackageManager().getPackageInfo(context.getPackageName(),PackageManager.GET_PERMISSIONS).requestedPermissions;
            if(permissions!=null)for(String permission:permissions)assertNotEquals("android.permission.QUERY_ALL_PACKAGES",permission);
        }catch(PackageManager.NameNotFoundException e){fail("Target app package must be queryable.");}
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->{Button integrations=findButton(activity.getWindow().getDecorView(),"Integrations");assertNotNull(integrations);integrations.performClick();});
            waitForText(scenario,"Browser");
            scenario.onActivity(activity->{View root=activity.findViewById(android.R.id.content);for(String name:new String[]{"Browser","Phone","Google Maps","Gmail","Google Calendar","Google Drive","YouTube","Instagram","WhatsApp","Telegram","Swiggy","Zomato"})assertTrue("catalogue includes "+name,containsText(root,name));assertTrue(containsText(root,"PLANNED"));assertTrue(containsText(root,"No app-specific ScreenAgent action is currently implemented."));});
        }
    }
    private static boolean containsText(View view,String text){if(view instanceof TextView&&((TextView)view).getText().toString().contains(text))return true;if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++)if(containsText(group.getChildAt(i),text))return true;}return false;}
    private static void waitForText(ActivityScenario<MainActivity> scenario,String text){long deadline=android.os.SystemClock.uptimeMillis()+10000;while(android.os.SystemClock.uptimeMillis()<deadline){java.util.concurrent.atomic.AtomicBoolean found=new java.util.concurrent.atomic.AtomicBoolean();scenario.onActivity(activity->found.set(containsText(activity.findViewById(android.R.id.content),text)));if(found.get())return;InstrumentationRegistry.getInstrumentation().waitForIdleSync();android.os.SystemClock.sleep(50);}fail("Catalogue did not render "+text);}
    private static Button findButton(View view,String text){if(view instanceof Button&&text.contentEquals(((Button)view).getText()))return(Button)view;if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++){Button found=findButton(group.getChildAt(i),text);if(found!=null)return found;}}return null;}
}
