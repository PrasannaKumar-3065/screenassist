package p.integrations.adapters.android;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLEncoder;
import java.util.Locale;

/** Strict builders for public, documented HTTPS handoffs; never accepts an Intent or package name. */
public final class ConsumerLinkBuilder {
    private ConsumerLinkBuilder() {}

    public static String youtubeVideoUrl(String url, String videoId) {
        boolean hasUrl = present(url), hasId = present(videoId);
        if (hasUrl == hasId) throw invalid("Provide exactly one YouTube video URL or video ID.");
        String id = hasId ? videoId.trim() : youtubeVideoId(url);
        if (!id.matches("[A-Za-z0-9_-]{11}")) throw invalid("The YouTube video ID is invalid.");
        return "https://www.youtube.com/watch?v=" + id;
    }

    public static String youtubeVideoId(String value) {
        URI uri = https(value);
        String host = lower(uri.getHost());
        String path = uri.getPath();
        if ("youtu.be".equals(host) || "www.youtu.be".equals(host)) {
            String id = path == null ? "" : path.replaceFirst("^/", "");
            if (id.contains("/")) throw invalid("The YouTube URL is not a supported video link.");
            return checkedYoutubeId(id);
        }
        requireYoutubeHost(host);
        String[] segments = pathSegments(path);
        String id = null;
        if (segments.length == 1 && "watch".equals(segments[0])) id = queryValue(uri.getRawQuery(), "v");
        else if (segments.length == 2 && ("shorts".equals(segments[0]) || "live".equals(segments[0]))) id = segments[1];
        if (id == null) throw invalid("The YouTube URL is not a supported video link.");
        return checkedYoutubeId(id);
    }

    public static String youtubeChannelUrl(String url, String handle) {
        boolean hasUrl = present(url), hasHandle = present(handle);
        if (hasUrl == hasHandle) throw invalid("Provide exactly one YouTube channel URL or handle.");
        if (hasHandle) {
            String value = handle.trim();
            if (value.startsWith("@")) value = value.substring(1);
            if (!value.matches("[A-Za-z0-9._-]{3,30}")) throw invalid("The YouTube handle is invalid.");
            return "https://www.youtube.com/@" + value;
        }
        URI uri = https(url);
        requireYoutubeHost(lower(uri.getHost()));
        String[] segments = pathSegments(uri.getPath());
        boolean valid = segments.length == 1 && segments[0].matches("@[A-Za-z0-9._-]{3,30}")
                || segments.length == 2 && (("channel".equals(segments[0]) && segments[1].matches("UC[A-Za-z0-9_-]{20,64}"))
                || ("c".equals(segments[0]) || "user".equals(segments[0])) && segments[1].matches("[A-Za-z0-9._-]{1,100}"));
        if (!valid) throw invalid("The YouTube channel URL must use a supported handle, channel, custom, or legacy user path.");
        return "https://www.youtube.com/" + String.join("/", segments);
    }

    public static String youtubeSearchUrl(String query) {
        String value = requiredText(query, 300, "Search query");
        return "https://www.youtube.com/results?search_query=" + encode(value);
    }

    public static String instagramProfileUrl(String url, String username) {
        boolean hasUrl = present(url), hasUser = present(username);
        if (hasUrl == hasUser) throw invalid("Provide exactly one Instagram profile URL or username.");
        if (hasUser) return "https://www.instagram.com/" + instagramUsername(username) + "/";
        URI uri = https(url);
        requireInstagramHost(lower(uri.getHost()));
        String[] segments = pathSegments(uri.getPath());
        if (segments.length != 1) throw invalid("Provide an Instagram profile URL, not a post or feed URL.");
        return "https://www.instagram.com/" + instagramUsername(segments[0]) + "/";
    }

    public static String instagramContentUrl(String value) {
        URI uri = https(value);
        requireInstagramHost(lower(uri.getHost()));
        String[] segments = pathSegments(uri.getPath());
        if (segments.length != 2 || !("p".equals(segments[0]) || "reel".equals(segments[0]))
                || !segments[1].matches("[A-Za-z0-9_-]{4,30}"))
            throw invalid("Only public Instagram post and Reel links are supported.");
        return "https://www.instagram.com/" + segments[0] + "/" + segments[1] + "/";
    }

    public static String instagramShareUrl(String value) {
        URI uri = https(value);
        requireInstagramHost(lower(uri.getHost()));
        String[] segments = pathSegments(uri.getPath());
        if (segments.length == 1) return instagramProfileUrl(value, null);
        return instagramContentUrl(value);
    }

    public static String whatsappUrl(String phoneNumber, String message) {
        String phone = normalizedInternationalNumber(phoneNumber);
        String url = "https://wa.me/" + phone;
        if (message != null) url += "?text=" + encode(requiredText(message, 4000, "Message"));
        return url;
    }

    public static String telegramUsernameUrl(String username) {
        String value = username == null ? "" : username.trim();
        if (value.startsWith("@")) value = value.substring(1);
        if (!value.matches("[A-Za-z][A-Za-z0-9_]{4,31}") || isTelegramReserved(value)) throw invalid("The Telegram public username is invalid or reserved.");
        return "https://t.me/" + value;
    }

    public static String telegramPublicLink(String value) {
        URI uri = https(value);
        String host = lower(uri.getHost());
        if (!("t.me".equals(host) || "www.t.me".equals(host) || "telegram.me".equals(host) || "www.telegram.me".equals(host)))
            throw invalid("Only public Telegram t.me links are supported.");
        String[] segments = pathSegments(uri.getPath());
        if (segments.length == 1) {
            String normalized=telegramUsernameUrl(segments[0]);
            String query=uri.getRawQuery();
            if(query==null||query.isEmpty())return normalized;
            if("profile".equals(query))return normalized+"?profile";
            throw invalid("Only the documented Telegram profile flag is accepted on a username link.");
        }
        if (segments.length == 2 && segments[0].matches("[A-Za-z][A-Za-z0-9_]{4,31}") && !isTelegramReserved(segments[0])
                && segments[1].matches("[1-9][0-9]{0,11}")) {
            String normalized="https://t.me/" + segments[0] + "/" + segments[1];
            String query=uri.getRawQuery();
            if(query==null||query.isEmpty())return normalized;
            if(query.matches("(?:single|thread=[1-9][0-9]{0,11}|comment=[1-9][0-9]{0,11}|t=[0-9]{1,10}|task=[A-Za-z0-9_-]{1,64}|option=[A-Za-z0-9_-]{1,64})(?:&(?:single|thread=[1-9][0-9]{0,11}|comment=[1-9][0-9]{0,11}|t=[0-9]{1,10}|task=[A-Za-z0-9_-]{1,64}|option=[A-Za-z0-9_-]{1,64}))*"))return normalized+"?"+query;
            throw invalid("This Telegram message link contains unsupported query parameters.");
        }
        throw invalid("Only public Telegram username and message links are supported; private IDs and invite links are not accepted.");
    }

    public static String telegramShareUrl(String url, String text) {
        String sharedUrl = validatedHttps(url);
        String message = text == null ? "" : text.trim();
        if (message.length() > 4000) throw invalid("Prepared Telegram text is too long.");
        return "https://t.me/share/url?url=" + encode(sharedUrl) + (message.isEmpty() ? "" : "&text=" + encode(message));
    }

    public static String normalizedInternationalNumber(String value) {
        if (value == null) throw invalid("A full international phone number is required.");
        String input = value.trim();
        if (!input.matches("\\+[1-9][0-9 ()-]{5,24}")) throw invalid("Enter the phone number in full international format, starting with +.");
        String digits = input.substring(1).replaceAll("[ ()-]", "");
        if (digits.length() < 7 || digits.length() > 15) throw invalid("The international phone number length is invalid.");
        return digits;
    }

    public static String validatedHttps(String value) {
        URI uri = https(value);
        return uri.toASCIIString();
    }

    private static String instagramUsername(String value) {
        String username = value == null ? "" : value.trim();
        if (username.startsWith("@")) username = username.substring(1);
        if (!username.matches("[A-Za-z0-9._]{1,30}") || username.startsWith(".") || username.endsWith(".") || username.contains("..")
                || java.util.Arrays.asList("p", "reel", "reels", "tv", "stories", "explore", "accounts", "direct", "about").contains(username.toLowerCase(Locale.ROOT)))
            throw invalid("The Instagram username is not a supported profile name.");
        return username;
    }

    private static URI https(String value) {
        if (value == null || value.trim().isEmpty() || value.length() > 2048) throw invalid("A valid HTTPS link is required.");
        try {
            URI uri = new URI(value.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                    || uri.getPort() != -1 && (uri.getPort() < 1 || uri.getPort() > 65535)
                    || uri.getHost().length() > 253 || uri.getRawFragment() != null || uri.getRawPath() != null && uri.getRawPath().contains("\\"))
                throw invalid("A valid HTTPS link without credentials or fragments is required.");
            return uri;
        } catch (URISyntaxException e) { throw invalid("The link is malformed."); }
    }

    private static String encode(String value) {
        try { return URLEncoder.encode(value, "UTF-8").replace("+", "%20").replace("%7E", "~"); }
        catch (java.io.UnsupportedEncodingException impossible) { throw new AssertionError("UTF-8 is required by Android.",impossible); }
    }
    private static String queryValue(String query, String name) {
        if (query == null) return null;
        for (String field : query.split("&")) { String[] pair = field.split("=", 2); if (pair.length == 2 && name.equals(pair[0])) return pair[1]; }
        return null;
    }
    private static String[] pathSegments(String path) {
        if (path == null || path.isEmpty() || "/".equals(path)) return new String[0];
        String normalized = path.startsWith("/") ? path.substring(1) : path;
        if (normalized.endsWith("/")) normalized = normalized.substring(0, normalized.length() - 1);
        if (normalized.isEmpty() || normalized.contains("//") || normalized.contains("%2f") || normalized.contains("%2F")) return new String[0];
        return normalized.split("/", -1);
    }
    private static void requireYoutubeHost(String host) { if (!("youtube.com".equals(host) || "www.youtube.com".equals(host) || "m.youtube.com".equals(host))) throw invalid("Only YouTube video and channel URLs are supported."); }
    private static void requireInstagramHost(String host) { if (!("instagram.com".equals(host) || "www.instagram.com".equals(host))) throw invalid("Only Instagram HTTPS links are supported."); }
    private static String checkedYoutubeId(String id) { if (id == null || !id.matches("[A-Za-z0-9_-]{11}")) throw invalid("The YouTube video ID is invalid."); return id; }
    private static String requiredText(String value, int max, String label) { if (value == null || value.trim().isEmpty() || value.length() > max) throw invalid(label + " is required and must be within its limit."); return value.trim(); }
    private static boolean present(String value) { return value != null && !value.trim().isEmpty(); }
    private static String lower(String value) { return value == null ? "" : value.toLowerCase(Locale.ROOT); }
    private static boolean isTelegramReserved(String value){return java.util.Arrays.asList("share","joinchat","c","login","addemoji","addlist","addstickers","addtheme","auth","web","m").contains(value.toLowerCase(Locale.ROOT));}
    private static IllegalArgumentException invalid(String message) { return new IllegalArgumentException(message); }
}
