# Sinyal documentation index

| Read | For |
|---|---|
| [spec.md](spec.md) | Requirements SYN-01…08, providers, ops, brief reconciliation, honest status per row |
| [providers.md](providers.md) | What each provider does, how it is mapped, what is and is not verified |
| [guide/providers-setup.md](guide/providers-setup.md) | Setting up each gateway yourself |
| [uat-plan.md](uat-plan.md) | Optional live check by a person; not done |
| [privacy-and-recovery.md](privacy-and-recovery.md) | What is stored, costs, limitations, recovery |
| [risk.md](risk.md) | Threat model, controls, technical debt |
| [baseline.md](baseline.md) | Historical vs present-day tools, pins, dates, checksums, profiles A/B/C |
| [advisories.md](advisories.md) | Per-artifact advisory register, options for lane C, component and license lists |
| [design/DESIGN.md](design/DESIGN.md) | Index of the design record |
| dependency-inventory-historical.tsv, dependency-inventory-maintained.tsv (verify), ...-maintained-launch.tsv, ...-maintained-package.tsv, dependency-inventory-maven-3.10.3-distribution.tsv | Every resolved artifact with SHA-256 per profile and per lane C stage (drift-checked) |
| advisory-map.tsv | One row per jar: path, coordinate, SHA-256, stages that use it, OSV advisories (`scripts/advisory-map.py`) |
| [historical-replay.md](historical-replay.md) | Reproducing the January 2024 toolchain safely |
| [ide.md](ide.md) | Importing into NetBeans, IntelliJ, Eclipse, VS Code; what was checked in each |
| [b2-verification.md](b2-verification.md) | Gate B2: platforms, repository readiness, corrections, open decisions |
| [completion-plan.md](completion-plan.md) | What is still open: real systems, accounts, packages, dependencies, publication |
| [learning.md](learning.md) | The button-press walkthrough and three exercises |
| [design/ui-direction.md](design/ui-direction.md) | The UI direction contract |
| [adr/](adr/) | Architecture decisions (0008 live authorization, 0009 credential references, 0010 process trust, 0011 maintained Maven and launcher, 0012 ordered writer, 0013 transport and deadline, 0014 simulation-only replay builds, 0015 outcome evidence, 0016 macOS bundle version, 0017 Philippine 08 numbers, 0018 unresolved sends) |
| [decisions/](decisions/) | Gate decisions (B0, B1) |
| [checkpoint.md](checkpoint.md) | Where the work stands, evidence, next safe action |
| [../packaging/README.md](../packaging/README.md) | Packaging and its limits; [test plan](../packaging/test-plan.md) for each system |
| [../LICENSE](../LICENSE), [../CONTRIBUTING.md](../CONTRIBUTING.md), [../SECURITY.md](../SECURITY.md), [../THIRD-PARTY-NOTICES.md](../THIRD-PARTY-NOTICES.md) | Working on it, reporting a problem, licenses |
| [../AGENTS.md](../AGENTS.md) | Commands and rules for any coding agent |
