package p.integrations;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import p.integrations.api.ActionRequest;
import p.integrations.api.ActionCapability;
import p.integrations.registry.ActionRegistry;
import p.integrations.validation.ActionValidator;
import p.integrations.validation.ValidationResult;

import static org.junit.Assert.*;

public final class AndroidIntentRegistryTest {
    private final ActionRegistry registry = ActionRegistry.androidIntentDefaults();
    private final ActionValidator validator = new ActionValidator(registry);

    @Test public void onlyImplementedIntentActionsAreAvailable() {
        for (String id : Arrays.asList("email.compose", "maps.directions", "browser.open_url", "phone.dial",
                "maps.search_places", "share.text", "share.document", "document.open"))
            assertEquals(id, ActionCapability.Availability.AVAILABLE, registry.find(id).capability.availability);
        for (String id : Arrays.asList("calendar.create_event", "gmail.create_draft", "gmail.search_messages", "gmail.send_message"))
            assertEquals(id, ActionCapability.Availability.PLANNED, registry.find(id).capability.availability);
    }

    @Test public void emailNormalizesRecipientsAndExplicitAttachmentSelection() {
        Map<String,Object> args = new LinkedHashMap<>();
        args.put("to", Arrays.asList(" person@example.com "));
        args.put("cc", Collections.emptyList()); args.put("bcc", Collections.emptyList());
        args.put("subject", "Application"); args.put("body", "\nReviewed draft\n\n");
        args.put("document_ids", Collections.singletonList(UUID.randomUUID().toString()));
        ValidationResult result = validate("email.compose", args);
        assertTrue(result.message, result.isValid());
        assertEquals("person@example.com", ((java.util.List<?>) result.action.request().arguments.get("to")).get(0));
        assertEquals("\nReviewed draft\n\n", result.action.request().arguments.get("body"));
    }

    @Test public void emailPlaceholderCannotBecomeRecipient() {
        Map<String,Object> args = new LinkedHashMap<>();
        args.put("to", Collections.singletonList("[NEEDED: recipient email]"));
        args.put("body", "Reviewed draft");
        assertFalse(validate("email.compose", args).isValid());
    }

    @Test public void rejectsUnknownFieldsAndInvalidTravelModes() {
        Map<String,Object> map = new LinkedHashMap<>(); map.put("destination", "Boston"); map.put("travel_mode", "teleport");
        assertFalse(validate("maps.directions", map).isValid());
        Map<String,Object> unknown = new LinkedHashMap<>(); unknown.put("url", "https://example.com"); unknown.put("package", "com.bad.app");
        assertFalse(validate("browser.open_url", unknown).isValid());
    }

    @Test public void browserIsHttpsOnlyAndDocumentIdsAreUuidBounded() {
        assertTrue(validate("browser.open_url", Collections.singletonMap("url", "https://example.com/path")).isValid());
        assertFalse(validate("browser.open_url", Collections.singletonMap("url", "intent://example.com")).isValid());
        assertFalse(validate("share.document", Collections.singletonMap("document_ids", Collections.singletonList("not-a-uuid"))).isValid());
        assertTrue(validate("share.document", Collections.singletonMap("document_ids", Collections.singletonList(UUID.randomUUID().toString()))).isValid());
    }

    @Test public void placeSearchRequiresQueryAndAllowsLocality() {
        assertTrue(validate("maps.search_places", Collections.singletonMap("query", "restaurants near me")).isValid());
        Map<String,Object> args = new LinkedHashMap<>(); args.put("query", "restaurants"); args.put("location", "Kovilpatti, Tamil Nadu");
        assertTrue(validate("maps.search_places", args).isValid());
        assertFalse(validate("maps.search_places", Collections.singletonMap("query", " ")).isValid());
        assertFalse(validate("maps.search_places", Collections.singletonMap("query", String.join("", Collections.nCopies(100, "restaurants ")))).isValid());
    }

    private ValidationResult validate(String id, Map<String,?> args) {
        return validator.validate(ActionRequest.create(ActionRequest.CURRENT_SCHEMA_VERSION, id, args, Collections.emptyList()), Collections.emptySet());
    }
}
