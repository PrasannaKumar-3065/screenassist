package p.integrations.adapters.android;

import android.content.Intent;
import android.net.Uri;

import p.integrations.api.ActionResult;
import p.integrations.validation.ValidatedAction;
import p.integrations.api.ExecutionContext;

import java.util.Collections;
import java.util.Set;

public final class MapsDirectionsAdapter extends AndroidAdapter {
    public MapsDirectionsAdapter(IntentDispatcher dispatcher) { super(dispatcher); }
    @Override public String adapterId() { return "android.maps-directions"; }
    @Override public Set<String> supportedActionIds() { return Collections.singleton("maps.directions"); }
    public static Uri buildDirectionsUri(String origin, String destination, String mode) {
        String safeMode = mode == null || mode.isEmpty() ? "driving" : mode.toLowerCase(java.util.Locale.ROOT);
        if (!(safeMode.equals("driving") || safeMode.equals("walking") || safeMode.equals("bicycling")
                || safeMode.equals("two-wheeler") || safeMode.equals("transit"))) throw new IllegalArgumentException("Unsupported travel mode.");
        if (destination == null || destination.trim().isEmpty()) throw new IllegalArgumentException("Destination is required.");
        Uri.Builder builder = Uri.parse("https://www.google.com/maps/dir/").buildUpon()
                .appendQueryParameter("api", "1").appendQueryParameter("destination", destination.trim())
                .appendQueryParameter("travelmode", safeMode);
        if (origin != null && !origin.trim().isEmpty()) builder.appendQueryParameter("origin", origin.trim());
        Uri uri = builder.build();
        if (uri.toString().length() > 2048) throw new IllegalArgumentException("Directions request is too long.");
        return uri;
    }
    @Override public ActionResult execute(ValidatedAction action, ExecutionContext context) {
        try {
            Uri uri = buildDirectionsUri(text(action.request(), "origin"), text(action.request(), "destination"), text(action.request(), "travel_mode"));
            return launch(dispatcher, buildIntent(uri), "Open directions");
        } catch (IllegalArgumentException e) { return ActionResult.of(ActionResult.Status.REJECTED, "Check the destination and travel mode."); }
    }
    public static Intent buildIntent(Uri directionsUri) { return new Intent(Intent.ACTION_VIEW, directionsUri); }
}
