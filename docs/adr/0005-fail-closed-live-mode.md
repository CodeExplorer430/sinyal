# ADR 0005 — Live sending fails closed

Status: accepted. B0 has no live path at all.
Decision: A real transport is reachable only through a gateway that (1) is registered, (2) is armed for this session by an explicit user action, (3) passes a per-send confirmation showing provider, masked destination and cost warning. CI and tests wire only the simulator and injected doubles; the build has no HTTP dependency in B0 (`NoNetworkTest` asserts the module does not require `java.net.http` and that no connection is attempted).
Consequence: a provider without a verified adapter is shown as unavailable with a reason; success is never faked.
