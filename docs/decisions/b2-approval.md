# Gate B2 decision record

**Decision (2026-12-24, Miguel):** Gate B2 accepted, first local commit and tag allowed.

| Accepted item | Value |
|---|---|
| Source, excluding `docs/checkpoint.md` | `a368ada597d69c9d02a647d834f6a5f779b593f48655ac168490586a3c08802e` |
| Commit and tag | `cf7eaf3`, `classic-b2` |

An audit of the whole project followed on 2026-12-25: 137 items, 50 of them necessary. The map is private. Its items are named `CODE-`, `UI-`, `REQ-`, `PROV-`, `TEST-` and `BUILD-` in [spec.md](../spec.md), "Repair round".

**Decided on 2026-12-25 (Miguel):**
1. A repair round comes before phase 1 of the [roadmap](../roadmap.md).
2. The address in the commits and the university named in the README may be public, because the project is open source.
3. textbee and Semaphore replace direct SMPP. Jasmin already covers SMPP.
4. The preferred provider and the connection test are built.
5. The January 2024 lanes stay only in the tag `classic-b2` ([ADR 0019](../adr/0019-one-current-toolchain.md)).

**Allowed:** local commits on the branch `repair-round`. **Not allowed by this decision:** a push, hosted runs, releases, real providers, credentials, SMS or hardware, purchases.
