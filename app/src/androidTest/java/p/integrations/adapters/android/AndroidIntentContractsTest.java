package p.integrations.adapters.android;

import android.content.ClipData;
import android.content.Intent;
import android.content.pm.ProviderInfo;
import android.net.Uri;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import p.integrations.api.ActionRequest;
import p.integrations.sharing.OutboundAttachmentManager;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class AndroidIntentContractsTest {
    @Test public void mapsUrlIsEncodedAndIntentUsesView() {
        Uri uri = MapsDirectionsAdapter.buildDirectionsUri("New York, NY", "10 Main St, Boston", "walking");
        assertEquals("1", uri.getQueryParameter("api"));
        assertEquals("New York, NY", uri.getQueryParameter("origin"));
        assertEquals("10 Main St, Boston", uri.getQueryParameter("destination"));
        assertEquals("walking", uri.getQueryParameter("travelmode"));
        assertEquals(Intent.ACTION_VIEW, MapsDirectionsAdapter.buildIntent(uri).getAction());
    }

    @Test public void browserAndDialerUseSafeAndroidActions() {
        assertEquals(Intent.ACTION_VIEW, BrowserAdapter.buildIntent("https://example.com").getAction());
        assertEquals("https", BrowserAdapter.buildIntent("https://example.com").getData().getScheme());
        assertThrows(IllegalArgumentException.class, () -> BrowserAdapter.buildIntent("javascript:alert(1)"));
        Intent dial = DialerAdapter.buildIntent("+1 (555) 010-2040");
        assertEquals(Intent.ACTION_DIAL, dial.getAction());
        assertEquals("tel", dial.getData().getScheme());
        assertEquals(Intent.ACTION_DIAL, IntentDispatcher.createHandoffIntent(dial, "Phone", false).getAction());
        assertEquals(Intent.ACTION_CHOOSER, IntentDispatcher.createHandoffIntent(dial, "Phone", true).getAction());
        assertThrows(IllegalArgumentException.class, () -> DialerAdapter.buildIntent("12abc"));
    }

    @Test public void humanReadableMapsDestinationsAndSearchQueriesEncodeCorrectly() {
        Uri named = MapsDirectionsAdapter.buildDirectionsUri(null, "Chennai International Airport", "driving");
        assertEquals("Chennai International Airport", named.getQueryParameter("destination"));
        Uri street = MapsDirectionsAdapter.buildDirectionsUri("Kovilpatti", "2nd Street, Kovilpatti, Tamil Nadu", "walking");
        assertEquals("2nd Street, Kovilpatti, Tamil Nadu", street.getQueryParameter("destination"));
        assertEquals("Kovilpatti", street.getQueryParameter("origin"));
        Uri nearMe = MapsPlaceSearchAdapter.buildSearchUri("petrol stations near me", "");
        assertEquals("petrol stations near me", nearMe.getQueryParameter("query"));
        Uri locality = MapsPlaceSearchAdapter.buildSearchUri("restaurants", "Kovilpatti, Tamil Nadu");
        assertEquals("restaurants near Kovilpatti, Tamil Nadu", locality.getQueryParameter("query"));
        assertEquals("1", locality.getQueryParameter("api"));
        assertThrows(IllegalArgumentException.class, () -> MapsPlaceSearchAdapter.buildSearchUri(" ", null));
    }

    @Test public void emailExtrasAreReviewContentAndNoRecipientsAreAllowed() {
        Map<String,Object> args = new LinkedHashMap<>();
        args.put("to", Collections.singletonList("person@example.com"));
        args.put("cc", Collections.singletonList("copy@example.com"));
        args.put("bcc", Collections.emptyList()); args.put("subject", "Subject"); args.put("body", "Reviewed body");
        ActionRequest request = ActionRequest.create(ActionRequest.CURRENT_SCHEMA_VERSION, "email.compose", args, Collections.emptyList());
        Intent email = EmailComposeAdapter.buildIntent(request, Collections.emptyList());
        assertEquals(Intent.ACTION_SENDTO, email.getAction());
        assertEquals("mailto", email.getData().getScheme());
        assertArrayEquals(new String[]{"person@example.com"}, email.getStringArrayExtra(Intent.EXTRA_EMAIL));
        assertArrayEquals(new String[]{"copy@example.com"}, email.getStringArrayExtra(Intent.EXTRA_CC));
        assertEquals("Subject", email.getStringExtra(Intent.EXTRA_SUBJECT));
        assertEquals("Reviewed body", email.getStringExtra(Intent.EXTRA_TEXT));
    }

    @Test public void emailSingleAndMultipleAttachmentIntentsGrantEveryReadUri() {
        Uri one = fileUri("outbound_share/a/1.pdf");
        Uri two = fileUri("outbound_share/a/2.txt");
        ActionRequest request = ActionRequest.create(ActionRequest.CURRENT_SCHEMA_VERSION, "email.compose",
                Collections.singletonMap("body", "Reviewed"), Collections.emptyList());
        OutboundAttachmentManager.StagedAttachment first = new OutboundAttachmentManager.StagedAttachment(one, new File("unused"), "one.pdf", "application/pdf", 11);
        OutboundAttachmentManager.StagedAttachment second = new OutboundAttachmentManager.StagedAttachment(two, new File("unused"), "two.txt", "text/plain", 12);
        Intent single = EmailComposeAdapter.buildIntent(request, Collections.singletonList(first));
        assertEquals(Intent.ACTION_SEND, single.getAction()); assertEquals("application/pdf", single.getType());
        assertEquals(one, single.getParcelableExtra(Intent.EXTRA_STREAM));
        assertTrue((single.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0);
        assertEquals(one, single.getClipData().getItemAt(0).getUri());
        Intent chooser = IntentDispatcher.createHandoffIntent(single, "Open email app", true);
        assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());
        assertTrue((chooser.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0);
        assertEquals(one, chooser.getClipData().getItemAt(0).getUri());
        Intent chooserTarget = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertNotNull(chooserTarget);
        assertEquals(one, chooserTarget.getParcelableExtra(Intent.EXTRA_STREAM));
        Intent multiple = EmailComposeAdapter.buildIntent(request, Arrays.asList(first, second));
        assertEquals(Intent.ACTION_SEND_MULTIPLE, multiple.getAction());
        assertEquals("application/octet-stream", multiple.getType());
        assertEquals(Arrays.asList(one, two), multiple.getParcelableArrayListExtra(Intent.EXTRA_STREAM));
        assertEquals(2, multiple.getClipData().getItemCount());
        Intent multipleChooser = IntentDispatcher.createHandoffIntent(multiple, "Open email app", true);
        assertEquals(2, multipleChooser.getClipData().getItemCount());
        assertEquals(two, multipleChooser.getClipData().getItemAt(1).getUri());
        OutboundAttachmentManager.StagedAttachment secondPdf = new OutboundAttachmentManager.StagedAttachment(two, new File("unused"), "two.pdf", "application/pdf", 12);
        Intent multiplePdf = EmailComposeAdapter.buildIntent(request, Arrays.asList(first, secondPdf));
        assertEquals(Intent.ACTION_SEND_MULTIPLE, multiplePdf.getAction());
        assertEquals("application/pdf", multiplePdf.getType());
    }

    @Test public void selectedDocumentIdsSurviveReviewedActionNormalization() {
        String id = "11111111-1111-4111-8111-111111111111";
        Map<String,Object> args = new LinkedHashMap<>();
        args.put("to", Collections.singletonList("person@example.com"));
        args.put("subject", "Reviewed"); args.put("body", "Edited body");
        args.put("document_ids", Collections.singletonList(id));
        ActionRequest request = ActionRequest.create(ActionRequest.CURRENT_SCHEMA_VERSION, "email.compose", args, Collections.emptyList());
        p.integrations.validation.ValidationResult result = new p.integrations.validation.ActionValidator(
                p.integrations.registry.ActionRegistry.androidIntentDefaults()).validate(request, Collections.emptySet());
        assertTrue(result.message, result.isValid());
        assertEquals(Collections.singletonList(id), result.action.request().arguments.get("document_ids"));
        Uri uri = fileUri("outbound_share/a/1.pdf");
        OutboundAttachmentManager.StagedAttachment attachment = new OutboundAttachmentManager.StagedAttachment(uri, new File("unused"), "resume.pdf", "application/pdf", 11);
        Intent email = EmailComposeAdapter.buildIntent(result.action.request(), Collections.singletonList(attachment));
        assertEquals(uri, email.getParcelableExtra(Intent.EXTRA_STREAM));
        assertEquals("Edited body", email.getStringExtra(Intent.EXTRA_TEXT));
        assertArrayEquals(new String[]{"person@example.com"}, email.getStringArrayExtra(Intent.EXTRA_EMAIL));
    }

    @Test public void pdfAndMixedAttachmentTypesResolveToGmailOnSupportedDevice() throws Exception {
        android.content.Context context = ApplicationProvider.getApplicationContext();
        try { context.getPackageManager().getPackageInfo("com.google.android.gm", 0); }
        catch (android.content.pm.PackageManager.NameNotFoundException noGmail) { return; }
        Uri one = Uri.parse("content://" + context.getPackageName() + ".fileprovider/outbound_share/a/1.pdf");
        Uri two = Uri.parse("content://" + context.getPackageName() + ".fileprovider/outbound_share/a/2.txt");
        OutboundAttachmentManager.StagedAttachment pdf = new OutboundAttachmentManager.StagedAttachment(one, new File("unused"), "one.pdf", "application/pdf", 11);
        OutboundAttachmentManager.StagedAttachment text = new OutboundAttachmentManager.StagedAttachment(two, new File("unused"), "two.txt", "text/plain", 12);
        ActionRequest request = ActionRequest.create(ActionRequest.CURRENT_SCHEMA_VERSION, "email.compose", Collections.emptyMap(), Collections.emptyList());
        android.content.Intent single = EmailComposeAdapter.buildIntent(request, Collections.singletonList(pdf));
        android.content.Intent mixed = EmailComposeAdapter.buildIntent(request, Arrays.asList(pdf, text));
        assertGmailCanResolve(context, single);
        assertGmailCanResolve(context, mixed);
        assertEquals("application/octet-stream",mixed.getType());
    }

    private static void assertGmailCanResolve(android.content.Context context, Intent intent) {
        assertTrue("Gmail should resolve " + intent.getType() + " email attachment intents", context.getPackageManager()
                .queryIntentActivities(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY).stream()
                .anyMatch(info -> "com.google.android.gm".equals(info.activityInfo.packageName)));
    }

    @Test public void editedEmailFieldsAreTheExactOutgoingReviewedValues() {
        Map<String,Object> fields = new LinkedHashMap<>();
        fields.put("to", Collections.singletonList("edited@example.com"));
        fields.put("cc", Collections.emptyList()); fields.put("bcc", Collections.emptyList());
        fields.put("subject", "Edited subject"); fields.put("body", "User edited this\n\nsecond paragraph");
        ActionRequest reviewed = ActionRequest.create(ActionRequest.CURRENT_SCHEMA_VERSION, "email.compose", fields, Collections.emptyList());
        Intent intent = EmailComposeAdapter.buildIntent(reviewed, Collections.emptyList());
        assertArrayEquals(new String[]{"edited@example.com"}, intent.getStringArrayExtra(Intent.EXTRA_EMAIL));
        assertEquals("Edited subject", intent.getStringExtra(Intent.EXTRA_SUBJECT));
        assertEquals("User edited this\n\nsecond paragraph", intent.getStringExtra(Intent.EXTRA_TEXT));
    }

    @Test public void multipleDocumentShareCarriesEveryUriAndTemporaryReadGrant() {
        Uri first = fileUri("outbound_share/a/1.pdf");
        Uri second = fileUri("outbound_share/a/2.txt");
        List<OutboundAttachmentManager.StagedAttachment> attachments = Arrays.asList(
                new OutboundAttachmentManager.StagedAttachment(first, new File("unused"), "first.pdf", "application/pdf", 10),
                new OutboundAttachmentManager.StagedAttachment(second, new File("unused"), "second.txt", "text/plain", 20));
        Intent intent = DocumentShareAdapter.buildIntent(attachments);
        assertEquals(Intent.ACTION_SEND_MULTIPLE, intent.getAction());
        assertTrue((intent.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0);
        assertEquals("*/*", intent.getType());
        assertEquals(Arrays.asList(first, second), intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM));
        ClipData clip = intent.getClipData();
        assertNotNull(clip); assertEquals(2, clip.getItemCount());
        assertEquals(first, clip.getItemAt(0).getUri()); assertEquals(second, clip.getItemAt(1).getUri());
    }

    @Test public void openAndTextIntentsUseReviewableSystemFlows() {
        Uri uri = fileUri("outbound_share/a/1.pdf");
        OutboundAttachmentManager.StagedAttachment file = new OutboundAttachmentManager.StagedAttachment(uri, new File("unused"), "report.pdf", "application/pdf", 3);
        Intent open = DocumentOpenAdapter.buildIntent(file);
        assertEquals(Intent.ACTION_VIEW, open.getAction()); assertEquals("application/pdf", open.getType());
        assertEquals(uri, open.getData()); assertTrue((open.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0);
        Intent share = TextShareAdapter.buildIntent("reviewed text\nsecond line");
        assertEquals(Intent.ACTION_SEND, share.getAction()); assertEquals("text/plain", share.getType());
        assertEquals("reviewed text\nsecond line", share.getStringExtra(Intent.EXTRA_TEXT));
    }

    @Test public void consumerAppIntentsUseValidatedHttpsAndNormalAndroidResolution() {
        ActionRequest search=ActionRequest.create(ActionRequest.CURRENT_SCHEMA_VERSION,"youtube.search_videos",
                Collections.singletonMap("query","Blender tutorials & basics"),Collections.emptyList());
        Intent searchIntent=ConsumerAppAdapter.buildIntent(ConsumerAppAdapter.buildUrl(search));
        assertEquals(Intent.ACTION_VIEW,searchIntent.getAction());
        assertEquals("www.youtube.com",searchIntent.getData().getHost());
        assertEquals("Blender tutorials & basics",searchIntent.getData().getQueryParameter("search_query"));
        assertTrue("no package is forced",searchIntent.getPackage()==null);
        android.content.Context context=ApplicationProvider.getApplicationContext();
        assertFalse("an Android HTTPS handler or browser should resolve a valid URL",context.getPackageManager()
                .queryIntentActivities(searchIntent,android.content.pm.PackageManager.MATCH_DEFAULT_ONLY).isEmpty());

        ActionRequest whatsapp=ActionRequest.create(ActionRequest.CURRENT_SCHEMA_VERSION,"whatsapp.prepare_message",
                new java.util.LinkedHashMap<String,Object>(){{put("phone_number","+1 (202) 555-0123");put("message","Hello there");}},Collections.emptyList());
        Uri wa=Uri.parse(ConsumerAppAdapter.buildUrl(whatsapp));
        assertEquals("wa.me",wa.getHost());assertEquals("12025550123",wa.getPathSegments().get(0));
        assertEquals("Hello there",wa.getQueryParameter("text"));
        Intent prepared=ConsumerAppAdapter.buildIntent(wa.toString());
        assertEquals(Intent.ACTION_VIEW,prepared.getAction());assertNull(prepared.getPackage());

        ActionRequest telegram=ActionRequest.create(ActionRequest.CURRENT_SCHEMA_VERSION,"telegram.prepare_share",
                new java.util.LinkedHashMap<String,Object>(){{put("url","https://example.com/a?b=c");put("text","Draft text");}},Collections.emptyList());
        Uri tg=Uri.parse(ConsumerAppAdapter.buildUrl(telegram));
        assertEquals("t.me",tg.getHost());assertEquals("https://example.com/a?b=c",tg.getQueryParameter("url"));assertEquals("Draft text",tg.getQueryParameter("text"));
    }

    @Test public void consumerTextSharingUsesSharesheetWithoutPublishing() {
        Intent youtube=TextShareAdapter.buildIntent(ConsumerLinkBuilder.youtubeVideoUrl(null,"abcdefghijk"));
        assertEquals(Intent.ACTION_SEND,youtube.getAction());assertEquals("text/plain",youtube.getType());
        assertEquals("https://www.youtube.com/watch?v=abcdefghijk",youtube.getStringExtra(Intent.EXTRA_TEXT));
        Intent instagram=TextShareAdapter.buildIntent(ConsumerLinkBuilder.instagramShareUrl("https://instagram.com/p/AbC_1234/"));
        assertEquals("https://www.instagram.com/p/AbC_1234/",instagram.getStringExtra(Intent.EXTRA_TEXT));
        Intent chooser=IntentDispatcher.createHandoffIntent(instagram,"Share Instagram link",true);
        assertEquals(Intent.ACTION_CHOOSER,chooser.getAction());
    }

    @Test public void whatsappAndTelegramDocumentSharingReuseFileProviderAndReadOnlyGrant() {
        Uri uri=fileUri("outbound_share/b/report.pdf");
        OutboundAttachmentManager.StagedAttachment attachment=new OutboundAttachmentManager.StagedAttachment(uri,new File("unused"),"report.pdf","application/pdf",20);
        Intent share=DocumentShareAdapter.buildIntent(Collections.singletonList(attachment));
        assertEquals(Intent.ACTION_SEND,share.getAction());assertEquals(uri,share.getParcelableExtra(Intent.EXTRA_STREAM));
        assertTrue((share.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0);assertEquals(uri,share.getClipData().getItemAt(0).getUri());
        Intent chooser=IntentDispatcher.createHandoffIntent(share,"Share selected document",true);
        assertEquals(Intent.ACTION_CHOOSER,chooser.getAction());assertEquals(uri,chooser.getClipData().getItemAt(0).getUri());
        assertTrue((chooser.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0);
    }

    @Test public void providerIsNonExportedAndGrantOnlyProviderAuthorityExists() throws Exception {
        android.content.Context context = ApplicationProvider.getApplicationContext();
        ProviderInfo info = context.getPackageManager().getProviderInfo(
                new android.content.ComponentName(context, p.integrations.sharing.ShareUriProvider.class), 0);
        assertFalse(info.exported);
        assertTrue(info.grantUriPermissions);
        assertEquals(context.getPackageName() + ".fileprovider", info.authority);
        assertNull(context.getPackageManager().resolveContentProvider("p.agent.fileprovider", 0));
    }

    private static Uri fileUri(String path) {
        android.content.Context context = ApplicationProvider.getApplicationContext();
        return Uri.parse("content://" + context.getPackageName() + ".fileprovider/" + path);
    }
}
