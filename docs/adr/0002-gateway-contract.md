# ADR 0002 — Gateway contract and injected boundaries

Status: accepted for B0. Amended by [ADR 0008](0008-live-authorization-and-allow-list.md) (what is checked before a live send), [ADR 0015](0015-outcome-evidence.md) (what each outcome claims) and [ADR 0021](0021-connection-test.md) (the connection test is a second, fixed request that cannot send).
Decision: `SmsGateway.send(SendRequest) -> SendOutcome` is the only way out. `SendRequest` is an immutable snapshot (recipient, body, estimate, profile, time from an injected `Clock`). `SendOutcome` carries a typed `DeliveryStatus` and a safe detail string. `ProviderRegistry` maps type to gateway; a type with no gateway is *unavailable*, never simulated. `SendService` owns one daemon thread, refuses a second send while one runs, never retries, and turns gateway exceptions into `UNKNOWN` without echoing exception text.
Boundaries for B1 (HTTP client, process runner, file storage) arrive as injected interfaces so tests use loopback fixtures and fakes.
Testability: single-flight logic is plain Java (`sendNow`); the JavaFX `Task` wrapper (`submit`) is exercised in the display lane.
