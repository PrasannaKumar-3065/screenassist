package p.integrations.adapters.android;

import org.junit.Test;
import static org.junit.Assert.*;

public final class ConsumerLinkBuilderTest {
    @Test public void mutuallyExclusiveDestinationsAndUnsupportedTelegramReservedPathsAreRejected(){
        p.integrations.api.ActionRequest both=p.integrations.api.ActionRequest.create(p.integrations.api.ActionRequest.CURRENT_SCHEMA_VERSION,"youtube.open_video",
                new java.util.LinkedHashMap<String,Object>(){{put("video_url","https://youtu.be/abcdefghijk");put("video_id","abcdefghijk");}},java.util.Collections.emptyList());
        rejects(()->ConsumerAppAdapter.buildUrl(both));
        rejects(()->ConsumerLinkBuilder.telegramPublicLink("https://t.me/share"));
        rejects(()->ConsumerLinkBuilder.telegramPublicLink("https://t.me/public_channel?start=payload"));
    }
    @Test public void youtubeAcceptsKnownSharedVideoUrlFormsAndCanonicalizes(){
        assertEquals("https://www.youtube.com/watch?v=abcdefghijk",ConsumerLinkBuilder.youtubeVideoUrl(null,"abcdefghijk"));
        assertEquals("https://www.youtube.com/watch?v=abcdefghijk",ConsumerLinkBuilder.youtubeVideoUrl("https://youtu.be/abcdefghijk?t=20",null));
        assertEquals("abcdefghijk",ConsumerLinkBuilder.youtubeVideoId("https://www.youtube.com/shorts/abcdefghijk"));
        assertEquals("abcdefghijk",ConsumerLinkBuilder.youtubeVideoId("https://m.youtube.com/watch?v=abcdefghijk"));
    }
    @Test public void youtubeSearchIsUtf8EncodedAndChannelsAreNarrowlyValidated(){
        assertEquals("https://www.youtube.com/results?search_query=Blender%20%26%20%C3%A9",ConsumerLinkBuilder.youtubeSearchUrl("Blender & é"));
        assertEquals("https://www.youtube.com/@creator.handle",ConsumerLinkBuilder.youtubeChannelUrl(null,"@creator.handle"));
        assertEquals("https://www.youtube.com/channel/UC0123456789012345678901",ConsumerLinkBuilder.youtubeChannelUrl("https://youtube.com/channel/UC0123456789012345678901",null));
        assertEquals("https://www.youtube.com/c/Creator",ConsumerLinkBuilder.youtubeChannelUrl("https://www.youtube.com/c/Creator/",null));
    }
    @Test public void instagramProfilesPostsAndReelsAreSupportedAndOtherRoutesRejected(){
        assertEquals("https://www.instagram.com/user.name/",ConsumerLinkBuilder.instagramProfileUrl(null,"@user.name"));
        assertEquals("https://www.instagram.com/user.name/",ConsumerLinkBuilder.instagramProfileUrl("https://instagram.com/user.name/",null));
        assertEquals("https://www.instagram.com/p/AbC_1234/",ConsumerLinkBuilder.instagramContentUrl("https://www.instagram.com/p/AbC_1234/?igsh=tracking"));
        assertEquals("https://www.instagram.com/reel/AbC_1234/",ConsumerLinkBuilder.instagramContentUrl("https://instagram.com/reel/AbC_1234/"));
        rejects(()->ConsumerLinkBuilder.instagramContentUrl("https://instagram.com/explore/"));
        rejects(()->ConsumerLinkBuilder.instagramProfileUrl(null,"../name"));
    }
    @Test public void whatsappRequiresInternationalNumberAndEncodesPreparedText(){
        assertEquals("https://wa.me/919876543210",ConsumerLinkBuilder.whatsappUrl("+91 98765-43210",null));
        assertEquals("https://wa.me/12025550123?text=Hello%20%26%20thanks%21",ConsumerLinkBuilder.whatsappUrl("+1 (202) 555-0123","Hello & thanks!"));
        rejects(()->ConsumerLinkBuilder.whatsappUrl("202-555-0123",null));
        rejects(()->ConsumerLinkBuilder.whatsappUrl("+00123456789",null));
    }
    @Test public void telegramAcceptsPublicUsernameAndMessageLinksButRejectsPrivateInvitePaths(){
        assertEquals("https://t.me/public_channel",ConsumerLinkBuilder.telegramUsernameUrl("@public_channel"));
        assertEquals("https://t.me/public_channel/123?single",ConsumerLinkBuilder.telegramPublicLink("https://t.me/public_channel/123?single"));
        assertEquals("https://t.me/share/url?url=https%3A%2F%2Fexample.com%2Fa%3Fx%3D1&text=Hello%20world",ConsumerLinkBuilder.telegramShareUrl("https://example.com/a?x=1","Hello world"));
        rejects(()->ConsumerLinkBuilder.telegramPublicLink("https://t.me/c/123/456"));
        rejects(()->ConsumerLinkBuilder.telegramPublicLink("https://t.me/+invitehash"));
        rejects(()->ConsumerLinkBuilder.telegramPublicLink("http://t.me/public_channel"));
    }
    @Test public void allActionsRejectWrongHostsUserInfoAndUnsupportedSchemes(){
        rejects(()->ConsumerLinkBuilder.youtubeVideoUrl("https://youtube.com.evil.example/watch?v=abcdefghijk",null));
        rejects(()->ConsumerLinkBuilder.youtubeVideoUrl("https://user@youtube.com/watch?v=abcdefghijk",null));
        rejects(()->ConsumerLinkBuilder.instagramShareUrl("javascript:alert(1)"));
        rejects(()->ConsumerLinkBuilder.instagramShareUrl("https://instagram.com.evil.example/user/"));
        rejects(()->ConsumerLinkBuilder.telegramShareUrl("https://user@site.example/x","hello"));
    }
    private static void rejects(Runnable action){try{action.run();fail("Expected input rejection");}catch(IllegalArgumentException expected){assertNotNull(expected.getMessage());}}
}
