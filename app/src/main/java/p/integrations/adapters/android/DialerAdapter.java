package p.integrations.adapters.android;

import android.content.Intent;
import android.net.Uri;

import p.integrations.api.ActionResult;
import p.integrations.api.ExecutionContext;
import p.integrations.validation.ValidatedAction;

import java.util.Collections;
import java.util.Set;

public final class DialerAdapter extends AndroidAdapter {
    public DialerAdapter(IntentDispatcher dispatcher) { super(dispatcher); }
    @Override public String adapterId() { return "android.dialer"; }
    @Override public Set<String> supportedActionIds() { return Collections.singleton("phone.dial"); }
    public static Uri dialUri(String value) {
        if (value == null || !value.matches("\\+?[0-9][0-9 ()-]{2,30}")) throw new IllegalArgumentException("Invalid phone number.");
        String digits = value.replaceAll("[^0-9+]", "");
        return Uri.fromParts("tel", digits, null);
    }
    @Override public ActionResult execute(ValidatedAction action, ExecutionContext context) {
        try { return launchDirect(dispatcher, buildIntent(text(action.request(), "phone_number")), "Open phone dialer"); }
        catch (IllegalArgumentException e) { return ActionResult.of(ActionResult.Status.REJECTED, "Check the phone number."); }
    }
    public static Intent buildIntent(String number) { return new Intent(Intent.ACTION_DIAL, dialUri(number)); }
}
