package p.integrations.adapters.android;

import android.content.Intent;
import android.net.Uri;

import p.integrations.api.ActionResult;
import p.integrations.api.ExecutionContext;
import p.integrations.validation.ValidatedAction;

import java.net.URI;
import java.util.Collections;
import java.util.Set;

public final class BrowserAdapter extends AndroidAdapter {
    public BrowserAdapter(IntentDispatcher dispatcher) { super(dispatcher); }
    @Override public String adapterId() { return "android.browser"; }
    @Override public Set<String> supportedActionIds() { return Collections.singleton("browser.open_url"); }
    public static Uri validateUrl(String value) {
        try {
            if (value == null || value.length() > 2048) throw new IllegalArgumentException();
            URI uri = new URI(value.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                    || uri.getHost().length() > 253 || uri.getPort() > 65535 || uri.getPort() == 0) throw new IllegalArgumentException();
            return Uri.parse(uri.toASCIIString());
        } catch (Exception e) { throw new IllegalArgumentException("Only a valid HTTPS web address is supported."); }
    }
    @Override public ActionResult execute(ValidatedAction action, ExecutionContext context) {
        try { return launch(dispatcher, buildIntent(text(action.request(), "url")), "Open web address"); }
        catch (IllegalArgumentException e) { return ActionResult.of(ActionResult.Status.REJECTED, "Only a valid HTTPS web address can be opened."); }
    }
    public static Intent buildIntent(String value) { return new Intent(Intent.ACTION_VIEW, validateUrl(value)); }
}
