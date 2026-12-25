# Repair round decision record

**Decision (2026-12-26, Miguel):** the repair round is accepted, up to commit `c700d85`. `main` moves forward to it.

1. **Quitting during a live send** ([ADR 0020](../adr/0020-quitting-during-a-live-send.md)): asking first stays. An entry that only says "unknown" is not good enough for the person who reads it. Changed as OWN-1 in [spec.md](../spec.md), "Optional round".
2. **Connection test** ([ADR 0021](../adr/0021-connection-test.md)): Jasmin gets one too, without giving up the rule that no password stands in an address (OWN-2).
3. **Error log** ([ADR 0022](../adr/0022-error-log.md)): confirmed.
4. All optional items of the audit that are still open are built now, on the branch `optional-round`. A plan for phase 1 of the [roadmap](../roadmap.md) follows after that.
5. **Push:** allowed for `main`, `repair-round` and the tag `classic-b2`. GitHub's secret scanner refused it because of an invented Twilio account number in a test. The owner chose to build first and push later.

**Not allowed by this decision:** hosted runs, releases, real providers, credentials, SMS or hardware, purchases.
