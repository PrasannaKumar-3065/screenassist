package p.integrations.adapters.android;

import android.content.Intent;
import android.net.Uri;

import p.integrations.api.ActionResult;
import p.integrations.api.ExecutionContext;
import p.integrations.validation.ValidatedAction;

import java.util.Collections;
import java.util.Set;

/** Opens a textual Google Maps search; it does not geocode or rank nearby places. */
public final class MapsPlaceSearchAdapter extends AndroidAdapter {
    public MapsPlaceSearchAdapter(IntentDispatcher dispatcher) { super(dispatcher); }
    @Override public String adapterId() { return "android.maps-search"; }
    @Override public Set<String> supportedActionIds() { return Collections.singleton("maps.search_places"); }

    public static Uri buildSearchUri(String query, String location) {
        if (query == null || query.trim().isEmpty()) throw new IllegalArgumentException("Search query is required.");
        String search = query.trim();
        if (search.length() > 512) throw new IllegalArgumentException("Search query is too long.");
        if (location != null && !location.trim().isEmpty()) search += " near " + location.trim();
        Uri uri = Uri.parse("https://www.google.com/maps/search/").buildUpon()
                .appendQueryParameter("api", "1").appendQueryParameter("query", search).build();
        if (uri.toString().length() > 2048) throw new IllegalArgumentException("Maps search is too long.");
        return uri;
    }

    @Override public ActionResult execute(ValidatedAction action, ExecutionContext context) {
        try { return launch(dispatcher, new Intent(Intent.ACTION_VIEW, buildSearchUri(text(action.request(), "query"), text(action.request(), "location"))), "Search in Maps"); }
        catch (IllegalArgumentException e) { return ActionResult.of(ActionResult.Status.REJECTED, "Check the place search query and locality."); }
    }
}
