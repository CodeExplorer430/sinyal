# Sinyal documentation index

| Read | For |
|---|---|
| [spec.md](spec.md) | Requirements, corrections and the repair round, with status and evidence per row |
| [providers.md](providers.md) | What each provider does, how it is mapped, what is and is not verified |
| [guide/providers-setup.md](guide/providers-setup.md) | Background to the setup guide, whose steps are in Sinyal itself (Help, F1) |
| [uat-plan.md](uat-plan.md) | Optional live check by a person, first with Twilio's test credentials; not done |
| [privacy-and-recovery.md](privacy-and-recovery.md) | What is stored, costs, limitations, recovery |
| [risk.md](risk.md) | Threat model, controls, technical debt |
| [baseline.md](baseline.md) | Versions, dates, checksums, tools |
| [advisories.md](advisories.md) | Advisory register: what was found, what was fixed, component and license lists |
| [design/DESIGN.md](design/DESIGN.md), [design/review.md](design/review.md) | Index of the design record; findings and fixes |
| [verify](dependency-inventory-maintained.tsv), [start](dependency-inventory-maintained-launch.tsv), [packaging](dependency-inventory-maintained-package.tsv), [Maven itself](dependency-inventory-maven-3.10.3-distribution.tsv) | Every resolved artifact with SHA-256, one list per stage (drift-checked) |
| [advisory-map.tsv](advisory-map.tsv) | One row per jar: path, coordinate, SHA-256, stages that use it, OSV advisories (`scripts/advisory-map.py`) |
| [ide.md](ide.md) | Importing into NetBeans, IntelliJ, Eclipse, VS Code; what was checked in each |
| [b2-verification.md](b2-verification.md) | Gate B2: platforms, repository readiness, corrections, open decisions |
| [completion-plan.md](completion-plan.md) | What is still open: real systems, accounts, packages, dependencies, publication |
| [roadmap.md](roadmap.md) | What comes next, in phases; nothing of it exists yet |
| [learning.md](learning.md) | The button-press walkthrough and three exercises |
| [design/ui-direction.md](design/ui-direction.md) | The UI direction contract |
| "Architecture decisions" below | Why it is built this way |
| [B0](decisions/b0-approval.md), [B1](decisions/b1-approval.md), [B2](decisions/b2-approval.md) | Gate decisions |
| [checkpoint.md](checkpoint.md) | Where the work stands, evidence, next safe action |
| [../packaging/README.md](../packaging/README.md) | Packaging and its limits; [test plan](../packaging/test-plan.md) for each system |
| [../LICENSE](../LICENSE), [../CONTRIBUTING.md](../CONTRIBUTING.md), [../SECURITY.md](../SECURITY.md), [../THIRD-PARTY-NOTICES.md](../THIRD-PARTY-NOTICES.md) | Working on it, reporting a problem, licenses |
| [../AGENTS.md](../AGENTS.md) | Commands and rules for any coding agent |

Some documents name files under `.tools/` or a "review archive". Those are private, local evidence of the author and not in the repository.

## Architecture decisions
Each says what was decided at its time. When a later one changed it, the older one names it in its status line.

- [0001](adr/0001-modular-maven-javafx.md) One modular Maven application on JavaFX
- [0002](adr/0002-gateway-contract.md) Gateway contract and injected boundaries
- [0003](adr/0003-json-gson-strict.md) JSON with Gson 2.10.1 and strict schema checks
- [0004](adr/0004-settings-and-secrets.md) Settings and secrets
- [0005](adr/0005-fail-closed-live-mode.md) Live sending fails closed
- [0006](adr/0006-jdk-lanes.md) Two project-local JDK 17 lanes
- [0007](adr/0007-maintained-dependency-profile.md) Maintained dependency profile beside the historical baseline
- [0008](adr/0008-live-authorization-and-allow-list.md) Live authorization bound to one request, plus a session-only allow-list
- [0009](adr/0009-credential-references-and-origin-trust.md) Credential references derived by code, and origin trust
- [0010](adr/0010-process-trust.md) Operator-approved process identity for Gammu
- [0011](adr/0011-maintained-maven-and-launcher.md) Separate maintained Maven distribution and a direct module launcher
- [0012](adr/0012-ordered-persistence-writer.md) Ordered, bounded persistence writer
- [0013](adr/0013-transport-policy-and-deadline.md) Encrypted transport outside loopback, and one deadline per call
- [0014](adr/0014-simulation-only-replay-builds.md) Historical builds can only simulate
- [0015](adr/0015-outcome-evidence.md) What each outcome claims, and the evidence it needs
- [0016](adr/0016-macos-bundle-version.md) The macOS bundle version is for test packages only
- [0017](adr/0017-philippine-mobile-prefixes.md) Six Philippine 08 prefixes count as mobile
- [0018](adr/0018-unresolved-sends.md) A send that may have gone out is remembered until Sinyal closes
- [0019](adr/0019-one-current-toolchain.md) One current toolchain; the January 2024 lanes stay in the tag
- [0020](adr/0020-quitting-during-a-live-send.md) Quitting during a live send asks, and leaves one honest entry
- [0021](adr/0021-connection-test.md) "Test connection" asks the provider one fixed question that cannot send
- [0022](adr/0022-error-log.md) Unexpected errors: one message, and a small log without contents
- [0023](adr/0023-not-confirmed.md) "Not confirmed" says why, and closing can wait for the answer
