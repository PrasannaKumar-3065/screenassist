package p.integrations.catalog;

import android.content.Intent;
import android.content.pm.PackageManager;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.Collections;

import p.integrations.adapters.android.ConsumerAppAdapter;
import p.integrations.adapters.android.ConsumerLinkBuilder;
import p.integrations.adapters.android.DocumentShareAdapter;
import p.integrations.adapters.android.TextShareAdapter;
import p.integrations.api.ActionRequest;
import p.integrations.registry.ActionRegistry;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class ConsumerApplicationIntegrationInstrumentedTest {
    @Test public void testedHttpsDestinationsUseImplicitViewAndResolveWhereDeviceHasHandler() {
        android.content.Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        for(String url:Arrays.asList(
                "https://www.youtube.com/watch?v=abcdefghijk",
                "https://www.youtube.com/results?search_query=Blender",
                "https://www.instagram.com/example/",
                "https://www.instagram.com/p/AbC_1234/",
                "https://wa.me/12025550123",
                "https://t.me/public_channel",
                "https://t.me/share/url?url=https%3A%2F%2Fexample.com")) {
            Intent intent=ConsumerAppAdapter.buildIntent(url);
            assertEquals(Intent.ACTION_VIEW,intent.getAction());assertEquals("https",intent.getData().getScheme());assertNull(intent.getPackage());
            assertFalse("HTTPS must resolve to at least a browser or app: "+url,context.getPackageManager()
                    .queryIntentActivities(intent,PackageManager.MATCH_DEFAULT_ONLY).isEmpty());
        }
    }

    @Test public void consumerSharesheetConstructionUsesExistingContentAndDocumentPaths() {
        Intent text=TextShareAdapter.buildIntent("https://www.youtube.com/watch?v=abcdefghijk");
        assertEquals(Intent.ACTION_SEND,text.getAction());assertEquals("text/plain",text.getType());
        assertEquals(Intent.ACTION_CHOOSER,Intent.createChooser(text,"Share").getAction());

        android.content.Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.net.Uri uri=android.net.Uri.parse("content://"+context.getPackageName()+".fileprovider/outbound_share/test/report.pdf");
        p.integrations.sharing.OutboundAttachmentManager.StagedAttachment file=
                new p.integrations.sharing.OutboundAttachmentManager.StagedAttachment(uri,new java.io.File("unused"),"report.pdf","application/pdf",100);
        Intent document=DocumentShareAdapter.buildIntent(Collections.singletonList(file));
        assertEquals(Intent.ACTION_SEND,document.getAction());assertEquals("application/pdf",document.getType());
        assertEquals(uri,document.getParcelableExtra(Intent.EXTRA_STREAM));
        assertEquals(uri,document.getClipData().getItemAt(0).getUri());
        assertTrue((document.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0);
    }

    @Test public void consumerShareActionsRequireKnownAppButHttpsCanUseBrowserFallback() {
        android.content.Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        AndroidApplicationDiscovery.Snapshot snapshot=new AndroidApplicationDiscovery(context)
                .discover(ApplicationCatalog.defaults(),ActionRegistry.androidIntentDefaults());
        boolean whatsappInstalled=snapshot.status("whatsapp")==AndroidApplicationDiscovery.Status.INSTALLED;
        boolean telegramInstalled=snapshot.status("telegram")==AndroidApplicationDiscovery.Status.INSTALLED;
        if(!whatsappInstalled){assertFalse(snapshot.availableActions.contains("whatsapp.share_text"));assertFalse(snapshot.availableActions.contains("whatsapp.share_document"));}
        if(!telegramInstalled)assertFalse(snapshot.availableActions.contains("telegram.share_document"));
        assertTrue("available HTTPS resolver permits browser fallback",snapshot.availableActions.contains("youtube.search_videos"));
    }

    @Test public void numberAndLinksAreNeverForcedToNamedPackages() {
        ActionRequest request=ActionRequest.create(ActionRequest.CURRENT_SCHEMA_VERSION,"telegram.open_chat",
                Collections.singletonMap("username","public_channel"),Collections.emptyList());
        Intent intent=ConsumerAppAdapter.buildIntent(ConsumerAppAdapter.buildUrl(request));
        assertEquals("t.me",intent.getData().getHost());assertNull(intent.getPackage());
        assertEquals("12025550123",ConsumerLinkBuilder.normalizedInternationalNumber("+1 (202) 555-0123"));
    }
}
