# Integration Engine IE-0 — architecture foundation

## Status and scope

IE-0 introduced Java contracts, validation, policy, registry metadata, an in-memory coordinator/state machine, and unit tests. IE-1 now adds a separately authorized Android intent adapter layer; this file describes the IE-0 foundation, while [IE-1](INTEGRATION_ENGINE_IE1.md) documents the actual Android handoffs.

The existing product plan places integrations and general tool execution in deferred Direction C. IE-0 is a foundation-only architectural step authorized separately; it does not change Direction B's user-controlled product boundary. Any executable integration phase still requires product and policy review.

## Package layout

```text
p.integrations.api
  ActionRequest, ActionResult, ActionCapability, ActionSourceReference
  ActionExecutor, IntegrationAdapter, ExecutionContext, AdapterValidation
  JsonValues
p.integrations.planning
  ActionProposal, ActionResponseParser
p.integrations.registry
  ActionDefinition, ActionRegistry, ArgumentSpec
p.integrations.validation
  ActionValidator, ArgumentValidator, ValidationResult, ValidatedAction
p.integrations.policy
  ActionPolicy, ConfirmationPolicy, ActionRisk
p.integrations.execution
  IntegrationCoordinator, ExecutionState, ExecutionStateMachine
```

The request and adapter contracts use only Java types. `ValidatedAction` can only be constructed inside the validator package after schema and source checks pass. The strict proposal reader rejects unknown fields, duplicate JSON keys, malformed JSON, unsupported value types, oversized structures, excessive nesting, and oversized responses.

## Current registry

`ActionRegistry.plannedDefaults()` records these stable identifiers with schemas and risk metadata, all in `PLANNED` state:

| Identifier | Risk | Authorization / confirmation |
|---|---|---|
| `email.compose` | Navigation | Explicit user request and confirmation |
| `maps.directions` | Navigation | Explicit user request and confirmation |
| `browser.open_url` | Navigation | HTTPS-only URL, explicit user request and confirmation |
| `phone.dial` | Navigation | Bounded phone-number format, explicit user request and confirmation |
| `share.text` | Navigation | Explicit user request and confirmation |
| `share.document` | Navigation | UUID document reference, explicit user request and confirmation |
| `document.open` | Navigation | UUID document reference, explicit user request and confirmation |
| `calendar.create_event` | External write | `calendar.events.write` and exact confirmation |
| `gmail.create_draft` | External write | `gmail.compose` and exact confirmation |
| `gmail.search_messages` | External read | `gmail.readonly` |
| `gmail.send_message` | External write | `gmail.send` and exact confirmation |

None has an adapter in the production registry. The model can propose only an identifier; it cannot register capabilities, adapters, classes, packages, intents, URLs, or permissions. Unknown identifiers are rejected, and known planned identifiers return `UNAVAILABLE`.

## Validation, policy, and execution

- Arguments are restricted to copied, immutable JSON-compatible primitives, maps, and lists with bounded string length, collection size, nesting depth, and total node count.
- Action schemas reject missing and unknown fields, validate declared types and formats, and normalize strings before policy checks.
- URLs for the planned browser capability must use HTTPS, have a host, and contain no user-info credentials.
- Source references are UUID-identified provenance references, and each must be in the exact locally supplied allowlist.
- Navigation requires an explicit user-request fact; external reads require the declared authorization scope; external writes require a single-use confirmation fingerprint bound to the normalized action, arguments, and sources. Changed arguments invalidate the prior confirmation. Destructive actions are denied regardless of model instructions or confirmation.
- Execution accepts `ValidatedAction`, not raw model data. A `HANDED_OFF` result is terminal and never implies completion by the receiving application.
- The default registry contains no available production capability. Test-only mock adapters exercise coordinator behavior.

`ExecutionContext` is an app-internal contract, not a security boundary against hostile code running inside the app process. A future confirmation UI must mint a confirmation only from its actual positive user-interaction callback and must display the exact normalized action and arguments.

## Tests

The `p.integrations` JVM tests cover strict parsing, duplicate JSON keys, immutable request data, registry behavior, schema/version/type/size/depth checks, URL and provenance validation, authorization, risk denial, exact confirmation invalidation, cancelled requests, duplicate executions, unavailable adapters/capabilities, validated adapter input, legal state transitions, and the `HANDED_OFF` terminal state. The existing repository test suites remain separate and do not use real documents, memories, or credentials.

## Future-phase constraints

Before IE-1, decide whether integrations remain deferred Direction C or become a formally revised product scope. For each future action, specify destinations/scopes, data sent, authorization UX, exact confirmation copy, error semantics, and external handoff guarantees. No action should be enabled just by changing `PLANNED` to `AVAILABLE`; an adapter, integration-specific validation, policy review, tests, and user-facing review flow are required.
