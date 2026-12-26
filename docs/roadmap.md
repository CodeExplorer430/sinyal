# Roadmap

Agreed with the owner on 2026-12-24 and 2026-12-25. The brief ruled most of this out; the owner lifted those limits. **Only the repair round and the optional round exist.** Each phase gets its own plan, specification, tests, review and approval.

| Phase | Content |
|---|---|
| Repair round | The necessary items of the audit ([spec.md](spec.md), "Repair round"). Done and approved on 2026-12-26 |
| Optional round | The remaining optional items of the audit, "Not confirmed" and the Jasmin connection test ([spec.md](spec.md), "Optional round"). Done on 2026-12-26, waiting for review |
| 1 Foundation | SQLite with import and versioned upgrades; contacts with full numbers, groups, CSV, a consent note and "do not contact"; Java 17 and 25 test runs |
| 2 Sending more | One saved queue; bulk campaigns; scheduled sending with a background service; retries and failover; delivery reports where a provider offers them |
| 3 More channels | Incoming SMS through the Android app and Gammu; textbee, Semaphore and httpSMS; message drafts by a local AI model |
| 4 Shared use | One self-hosted server with accounts and roles, on PostgreSQL or MySQL; incoming messages and delivery reports through it; opt-in statistics to that server only |
| 5 Distribution | Signed update check; plugins; a public list of reviewed plugins |

## Fixed choices
- Free and open-source parts first. Java 17 is the minimum, Java 25 is tested too.
- SQLite on one computer. PostgreSQL **and** MySQL on the server, with HikariCP. SLF4J and Logback for logs.
- **Retries and failover only when it is certain that nothing was sent.** After "Not confirmed" Sinyal stops and asks.
- Registration is mandatory for the shared server only. Working alone and the simulator need no account.
- A campaign is confirmed once; the approval covers exactly that text, list, provider and time.
- Passwords may be kept only in the system's password store. Contacts are never given to an AI model.

## Unchanged
The simulator is the default. All sending goes through `SendService`. "Accepted" is never called "delivered".

## To settle before the phase that needs it
Philippine rules on consent, advertising hours and sender names, checked with the regulators themselves (phases 1 and 2); licenses of each new library; which old data is imported and how to go back.
