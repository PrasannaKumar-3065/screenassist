package p.integrations;

import org.junit.Test;

import java.util.Collections;

import p.integrations.api.ActionRequest;
import p.integrations.api.JsonValues;
import p.integrations.planning.ActionResponseParser;
import p.integrations.registry.ActionRegistry;
import p.integrations.validation.ActionValidator;
import p.integrations.validation.ValidationResult;

import static org.junit.Assert.*;

public final class ActionResponseParserTest {
    private final ActionResponseParser parser = new ActionResponseParser();

    @Test public void parsesValidProposalAndCreatesAppOwnedExecutionId() {
        String json = "{\"schema_version\":1,\"action_id\":\"browser.open_url\",\"arguments\":{\"url\":\"https://example.org/path\"},\"source_references\":[]}";
        ActionRequest request = parser.parse(json).toRequest();
        assertEquals("browser.open_url", request.actionId);
        assertEquals("https://example.org/path", request.arguments.get("url"));
        assertNotNull(java.util.UUID.fromString(request.executionId));
    }

    @Test public void rejectsMalformedJson() {
        assertThrows(IllegalArgumentException.class, () -> parser.parse("{\"schema_version\":1"));
    }

    @Test public void rejectsDuplicateObjectKeys() {
        String json = "{\"schema_version\":1,\"action_id\":\"browser.open_url\",\"arguments\":{\"url\":\"https://a.test\",\"url\":\"https://b.test\"}}";
        assertThrows(IllegalArgumentException.class, () -> parser.parse(json));
    }

    @Test public void rejectsUnknownProposalFields() {
        String json = "{\"schema_version\":1,\"action_id\":\"browser.open_url\",\"arguments\":{},\"class_name\":\"arbitrary.Type\"}";
        assertThrows(IllegalArgumentException.class, () -> parser.parse(json));
    }

    @Test public void rejectsNullSourceReferenceCollection() {
        String json = "{\"schema_version\":1,\"action_id\":\"browser.open_url\",\"arguments\":{\"url\":\"https://example.org\"},\"source_references\":null}";
        assertThrows(IllegalArgumentException.class, () -> parser.parse(json));
    }

    @Test public void unsupportedSchemaVersionFailsValidation() {
        ActionRequest request = parser.parse("{\"schema_version\":9,\"action_id\":\"browser.open_url\",\"arguments\":{\"url\":\"https://example.org\"}}")
                .toRequest();
        ValidationResult result = new ActionValidator(ActionRegistry.plannedDefaults())
                .validate(request, Collections.emptySet());
        assertEquals(ValidationResult.Code.UNSUPPORTED_VERSION, result.code);
    }

    @Test public void rejectsOversizedResponse() {
        String json = "{" + repeat(' ', ActionResponseParser.MAX_RESPONSE_CHARS) + "}";
        assertThrows(IllegalArgumentException.class, () -> parser.parse(json));
    }

    @Test public void rejectsExcessiveJsonNesting() {
        String json = "{\"schema_version\":1,\"action_id\":\"test.action\",\"arguments\":{\"value\":"
                + repeat('[', 10) + "0" + repeat(']', 10) + "}}";
        assertThrows(IllegalArgumentException.class, () -> parser.parse(json));
    }

    @Test public void immutableRequestDefensivelyCopiesNestedValues() {
        java.util.Map<String, Object> nested = new java.util.LinkedHashMap<>();
        nested.put("name", "before");
        java.util.Map<String, Object> arguments = new java.util.LinkedHashMap<>();
        arguments.put("payload", nested);
        ActionRequest request = new ActionRequest(1, "test.action", java.util.UUID.randomUUID().toString(), arguments, Collections.emptyList());
        nested.put("name", "after");
        assertEquals("before", ((java.util.Map<?, ?>) request.arguments.get("payload")).get("name"));
        assertThrows(UnsupportedOperationException.class, () -> ((java.util.Map<String, Object>) request.arguments.get("payload")).put("x", "y"));
    }

    @Test public void rejectsNonJsonJavaObjectsAndOverdeepArguments() {
        java.util.Map<String, Object> object = Collections.singletonMap("bad", new Object());
        assertThrows(IllegalArgumentException.class, () -> JsonValues.immutableObject(object));
        assertThrows(IllegalArgumentException.class, () -> JsonValues.immutableObject(Collections.singletonMap("bad", new java.util.concurrent.atomic.AtomicInteger(3))));
        Object nested = "end";
        for (int i = 0; i < JsonValues.MAX_DEPTH + 2; i++) nested = Collections.singletonList(nested);
        Object tooDeep = nested;
        assertThrows(IllegalArgumentException.class, () -> JsonValues.immutableObject(Collections.singletonMap("v", tooDeep)));
    }

    private static String repeat(char c, int count) {
        StringBuilder result = new StringBuilder(count);
        for (int i = 0; i < count; i++) result.append(c);
        return result.toString();
    }
}
