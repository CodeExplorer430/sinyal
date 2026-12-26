# Sinyal specification and acceptance register

Source of intent: the owner's implementation brief (private, kept outside the repository; this register is the durable project copy). This file is the working register: one row per requirement, with owner, priority, check and honest status. Owner for every row: Miguel (reviewer and operator). Status words: PASS / FAIL / BLOCKED / NOT VERIFIED / N/A. Each requirement has one current status: the product, provider and operations rows below were brought up to date with the closeout (CL) and audit (SIN) tables, which hold the detail and the evidence. "B0" = the foundation candidate (approved); "B1" = the full local candidate (this register, 2026-12-23). Test classes named below live under `src/test/java/io/github/codeexplorer430/sinyal/`. "Display lane" tests need a display (native or Xephyr) and are skipped without one; see `checkpoint.md` for lane results.

**Reading older rows.** "Lane C" is today's only build. Lanes A and B, `maintained/`, `replay-isolated.sh` and `javafx:run` exist only in the tag `classic-b2` ([ADR 0019](adr/0019-one-current-toolchain.md)). Where a row names a repair ID (`TEST-03`, `UI-02` and so on), the test or change of that part is in the section "Repair round". The section after it, "Optional round", holds the newest rows. Files under `.tools/`, `final5/` and the review archive are private local evidence and not in the repository.

Control levels used: P0 = must hold (security, data, money, real-message safety); P1 = expected; P2 = when triggered.

## Product rows

| ID | Pri | Requirement (short) | Status | Evidence | Limits |
|---|---|---|---|---|---|
| SYN-01 Compose | P1 | Recipient, wrapping message, template insertion at caret, clear/reset, counters, explicit send button, inline outcome, draft kept across navigation/errors/profile changes, no Enter-submit, confirm destructive replace/clear, blank start, optional example | PASS (display lane), including the real confirmation dialog, template insertion at the caret and paste | `AppFlowTest`, `InteractionFlowTest`, `KeyboardAccessTest`, screenshots | Enter, the draft and the questions before clearing or replacing: `ComposeFlowTest` (REQ-13) |
| SYN-02 Validation | P0 | PH and international numbers, one recipient, no controls, 160 code points without truncation, GSM-7/UTF-16 estimates, boundaries, emoji, combining marks, multipart warning | PASS (unit). Controls are refused at the ends too (SIN-08); six 08 prefixes accepted (BC-07) | `PhoneNumberTest`, `MessageBodyTest`, `SegmentEstimatorTest` | Wording never promises price or reachability. The numbering rule is of 2026 (ADR 0017) |
| SYN-03 Providers settings | P0 | Named profiles: add, rename, edit, duplicate without secrets, remove, select; undeletable simulator; per-provider forms and examples; save/cancel/discard/reset; offline validation; draft isolated; start in simulator; disarm on change; block switching while sending; stale-edit detection | PASS. Blocking while sending and the reset were incomplete until BC-01 and BC-04 | `ConfigTest`, `AppFlowTest`, `ProvidersFlowTest`, `SettingsResetFlowTest`, `PendingSendFlowTest`, `KeyboardAccessTest`, screenshots | "Revert defaults" is `Reset appearance and providers` (General tab), not a per-profile reset. Add, duplicate and remove are tested in the model; through the buttons: TEST-03 |
| SYN-04 Config safety | P0 | Isolated draft; format / credentials / connectivity / delivery separated; local-only "Check settings"; no network at startup; per-user storage with schema, atomic replace, restrictive permissions, recovery; reject executable/credential references from files; env names fixed by Sinyal (CL-03); session-only secrets; redaction | PASS. Which credential counts, and what Forget covers, were wrong until BC-02; number types were converted silently until BC-08. Storage (`StorageTest`), settings strip secrets/unknown keys (`ConfigTest`), derived environment names, no-network tripwire (`NoNetworkTest` 3), redacted `toString` on request/call/secret store. Connectivity test: for Twilio, Vonage and Jasmin, on request only (REQ-05, OWN-2); local checks only for the others | `StorageTest`, `ConfigTest`, `CredentialSourceFlowTest`, `ProcessTrustTest`, `NoNetworkTest`, `GatewayContractTest` (secret never in URL/log assertions) | Windows file permissions NOT VERIFIED (POSIX owner-only is applied where supported). A Gammu command from the settings file runs only after approval in the session (CL-05) |
| SYN-05 Templates | P1 | Create, edit, search, delete with Undo (a question only with unsaved edits, UI-23), validate, insert at caret; no duplicate names; no overflow; explain local persistence; never auto-save messages | PASS | `TemplatesFlowTest`, `BooksTest`, `AppFlowTest`, `DeleteFlowTest`, `InteractionFlowTest` (caret) | Saving through the screen: TEST-03. "Template saved" appears once it is on disk; a failed write shows a notice instead |
| SYN-06 History | P1 | Timeline, empty state, filters provider/status/date, individual removal, confirmed clear, session-only default, prospective opt-in (SIN-11) for persistent minimized records with retention/expiry, single writer, atomic writes | PASS. A settings reset deleted saved history until BC-01; the provider filter and dates were corrected with BC-05 | `BooksTest`, `StorageTest`, `AppFlowTest`, `DeleteFlowTest`, `SettingsResetFlowTest`, `CurrentStateFlowTest` | Concurrent *processes* are refused by `DataDirLock`; concurrent in-process writes are serialized by the FX thread |
| SYN-07 Delivery | P0 | Gateway contract, immutable snapshot, typed outcomes, registry, send service, bounded single executor, one in-flight send, disabled duplicates, timeouts, shutdown, no retry/failover, explicit per-session live enablement, session-only allowed destinations, per-send confirmation bound to one request, cancellation warning | PASS (unit, loopback, display lane). Live capability exists only in the maintained build (SIN-05, BC-09). The warning before a repeat was incomplete until BC-03 | `SendServiceTest`, `LiveModeTest`, `GatewayContractTest`, `OutcomeEvidenceTest`, `GammuGatewayTest`, `JdkHttpTransportTest`, `LiveSafetyFlowTest`, `PendingSendFlowTest`; `ShutdownRaceTest` shows only that closing during a send ends it as UNKNOWN | What the user is told about recalling a message and about closing during a send: REQ-03, UI-02. Real providers NOT VERIFIED, see `providers.md` |
| SYN-08 Desktop delivery | P1 | Light, dark and classic themes (persisted, reset), accessibility, settings, packaging, portability; no bulk/scheduled/automatic/inbound messaging, analytics or accounts | PASS on Linux x86_64: themes, contrast, reduced and full motion, keyboard-only use, accessible names, focus rings, 125/150/200 % display scale, package. Screen reader, Windows and macOS: NOT VERIFIED | `ContrastTest`, `KeyboardAccessTest`, `ScaledLayoutTest`, `InteractionFlowTest` (reduced motion), `StatesScreenshotTest` (full motion, captures only), `ScreenshotMatrixTest`, `scripts/smoke-package.sh`, `docs/design/review.md` | A name for assistive technology is tested; how a screen reader speaks it is not |

## Provider rows

Capability and verification detail: [providers.md](providers.md). Every provider below is tested only on loopback fixtures or a fake process runner. No real service was contacted and no real SMS was sent.

| ID | Provider | Status |
|---|---|---|
| PRV-01 | Local Simulator | PASS: four deterministic scenarios, no I/O, "Simulated • Nothing sent" |
| PRV-02 | Gammu SMSD | Adapter PASS against a fake process runner; real `gammu-smsd-inject` NOT VERIFIED (not installed, no modem) |
| PRV-03 | SMS Gateway for Android | Adapter PASS against a loopback fixture; real phone/app NOT VERIFIED |
| PRV-04 | Jasmin | Adapter PASS against a loopback fixture; with a real Jasmin 0.11.0 PASS up to its queue (`scripts/test-jasmin-container.sh`); beyond it NOT VERIFIED |
| PRV-05 | Twilio Messages | Adapter PASS against a loopback fixture (origin override is test-only); real Twilio NOT VERIFIED |
| PRV-06 | Vonage SMS | Adapter PASS against a loopback fixture incl. error inside HTTP 200; real Vonage NOT VERIFIED |

## Build and operations rows

| ID | Pri | Requirement | Status |
|---|---|---|---|
| OPS-01 | P1 | `clean verify`, zero warnings | PASS on Ubuntu 24.04 x86_64 (`scripts/verify.sh`); Windows and macOS NOT VERIFIED. The January 2024 lanes A and B passed too and live on in the tag `classic-b2` (ADR 0019) |
| OPS-02 | P1 | Run from source | PASS on Linux: `scripts/run-maintained.sh` (CL-10, SIN-13). PowerShell script: plan mode run with `pwsh` on Linux, NOT VERIFIED on Windows |
| OPS-03 | P1 | Offline rerun after cache warm | PASS with a filled Maven repository; the first run needs the network |
| OPS-04 | P1 | Reproducible archive | See `checkpoint.md` for the final two-build comparison |
| OPS-05 | P1 | Pinned and verified dependency closure, drift check | PASS per stage; every file equals Maven Central's SHA-1. One map of path, coordinate, digest, stage and advisories: `advisory-map.tsv` (SIN-21). Register: [advisories.md](advisories.md) |
| OPS-06 | P2 | jlink/jpackage, icons, CI definition, IDE matrix | Icons PASS. Linux image and `.deb` PASS (SIN-16 to SIN-18), installed only in a container (B2-09). NetBeans, Eclipse, VS Code and IntelliJ on Linux PASS (`ide.md`). Windows, macOS and a real desktop installation: NOT VERIFIED. The CI file has never run |

## Brief reconciliation (private brief vs this register)

Every requirement paragraph of the brief maps to a row or a note. Items that differ from the brief, or are not fully met, are listed so nothing is hidden.

| Brief requirement | Where | Status |
|---|---|---|
| Four named destinations, left rail, default Compose | Superseded by the later GUI direction: six destinations (Overview, Compose, Templates, History, Settings, and Help since the repair round), Compose default | Changed on purpose |
| 8 px rhythm, 12 px radii, 26-30 px headings, midnight/violet/mist/mint | CSS tokens; radii are 8 px (inputs) and 12 px (panels); headings 28 px | PASS, radii noted |
| Distinct light/dark stylesheets with shared tokens; classic theme; instant apply; persist; reset | `theme-*.css`, `components.css`, `Preferences`, `SettingsRepository` | PASS |
| Left-rail "Sinyal" brand + icon (SVG masters kept) | `Brand`, resources | PASS |
| PNG sizes, ICO, ICNS, Linux PNG | `packaging/icons/` | PASS (ICNS/ICO written by `make-icons.sh`; opened on this host only as files) |
| Preview HTML kept outside app | private reference, never in the repository | PASS |
| labelFor, accessible names, inline error summaries, focus rings, non-colour cues | FXML/controllers; chips use icon + words | PASS for names and rings (`KeyboardAccessTest`) and tab order (`InteractionFlowTest`). `labelFor` on every page since REQ-11 |
| Test keyboard-only, screen reader, clipping at large font, 125/150/200 % | `KeyboardAccessTest`, `ScaledLayoutTest` | PASS on Linux except the screen reader: NOT VERIFIED |
| Synthetic-data screenshots, all screens, three themes, render without error: right size, more than one colour; nobody compares them with approved pictures | `ScreenshotMatrixTest`, `StatesScreenshotTest` into `target/screenshots` (regenerated by every display run) | PASS |
| Gson with strict schema | `JsonFileStore` plus per-book parsing | PASS |
| JDK `HttpClient` | `JdkHttpTransport` | PASS |
| Maven Wrapper 3.2.0 only-script + checksum | tag `classic-b2`; the main line uses wrapper 3.3.4 (ADR 0011, ADR 0019) | PASS (B0) |
| LF `mvnw`, CRLF `mvnw.cmd`, `.gitattributes` | | PASS (B0) |
| Pinned plugin closure, drift check, `outputTimestamp`, two-build comparison | `baseline.md`, `dep-inventory.sh`, `checkpoint.md` | PASS |
| IDE support (NetBeans, IntelliJ, Eclipse, VS Code) via one pom | `docs/ide.md` | PASS on Linux with the limits named there (IntelliJ needs one setting for tests); Windows/macOS NOT VERIFIED |
| jlink + jpackage per platform, smoke tests, path with spaces, no system JDK | `packaging/`, `smoke-package.sh`, `check-image-tls.sh` | PASS on Linux; Windows/macOS scripts NOT VERIFIED |
| Minimal read-only CI, pinned actions, three OSes, no hosted runs by me | `.github/workflows/verify.yml` | Written, never run |
| README CCS 103 story, GitHub description, three exercises, button-event walkthrough, per-gateway setup, privacy, costs, limitations, recovery | README, `docs/` | See `docs/index.md` |
| Historical network-isolated replay | tag `classic-b2`: `scripts/replay-isolated.sh` | PASS on Linux (no network, throwaway copy) |
| Never send real SMS; fake runner for Gammu | Whole project | PASS (tripwire, loopback, fakes) |
| Provider "SIM selection where documented" (Android) | Advanced option, 1 to 3 (CL-07, SIN-07) | PASS against fixtures |
| Jasmin "supported route options" | Priority and routing tags (CL-08) | PASS against fixtures; other documented parameters are left out on purpose |
| Fixed per-provider environment names | Derived by Sinyal: `SINYAL_<PROFILE>_<FIELD>`, never typed (CL-03) | PASS |

## B1 closeout corrections (returned for changes, 2026-12-23)

Miguel returned B1 for the corrections below. Status is the state at the closeout; where a SIN row below says more, the SIN row holds. Rows are PASS only with the test evidence named in the row and in `checkpoint.md`. Decisions: [ADR 0008](adr/0008-live-authorization-and-allow-list.md), [0009](adr/0009-credential-references-and-origin-trust.md), [0010](adr/0010-process-trust.md), [0011](adr/0011-maintained-maven-and-launcher.md), [0012](adr/0012-ordered-persistence-writer.md).

| ID | Pri | Requirement | Status | Evidence |
|---|---|---|---|---|
| CL-01 | P0 | Session-only destination allow-list keyed to profile id, profile revision and the full canonical number (existing `PhoneNumber` normalizer). Empty list denies live sending. Explicit add, review, remove, clear. No auto-enrolment, no masked-suffix trust, never persisted or logged. Cleared on disarm, profile switch, relevant edit, reset and exit. Enforced inside `SendService` before any transport. Simulation unaffected | PASS | `LiveModeTest`, `LiveSafetyFlowTest`; real-`Alert` flows in `InteractionFlowTest`. Each way of clearing on its own: TEST-05 |
| CL-02 | P0 | One affirmative confirmation binds one immutable request (body, number, provider, endpoint origin, sender, SIM or routing options, parts, live session). Dispatch revalidates; changed, stale, revoked, consumed or mismatched authorizations are refused. Cancel, Escape and window close dispatch nothing. No retry, no failover | PASS | `LiveModeTest`, `SendServiceTest`, `LiveSafetyFlowTest`, `InteractionFlowTest` (Cancel, Escape, window close dispatch nothing; Cancel is the default and focused) |
| CL-03 | P0 | Credential environment references are never free text. Name is derived from the internal profile id and field (`SINYAL_<ID>_<FIELD>`). Legacy or unknown reference keys are dropped on load, never looked up, and the profile is marked "needs reconfiguration" | PASS | `ConfigTest`, `GatewayContractTest` (lookup-recording resolver; legacy keys never looked up) |
| CL-04 | P0 | A changed self-hosted origin (Android, Jasmin) needs explicit session trust before any stored or environment credential is bound to it | PASS | `ConfigTest` (a changed address or port gets no credential and no lookup), `TransportPolicyTest` (trust covers one exact origin), `KeyboardAccessTest` ("Trust this server"), `JdkHttpTransportTest` and `TlsHandshakeTest` (redirects not followed) |
| CL-05 | P0 | Gammu: the operator approves the canonical executable and config per session; identity is revalidated at each use and the send fails closed if it changed, is missing, is untrusted or is redirected. Fixed argument vector, body on stdin, scrubbed child environment | PASS (POSIX) | `GammuGatewayTest`, `ProcessTrustTest`; the approval button and changes of the config: TEST-04, TEST-07; Windows ACL checks NOT VERIFIED; a same-user attacker and the check-then-run window remain (`risk.md`) |
| CL-06 | P1 | Settings, templates and history are written off the FX thread by an ordered writer: latest snapshot wins, stale writes are dropped, opting out or deleting cannot resurrect records, flush on exit, failures reported | PASS | `OrderedWriterTest` (order, deletion, closing, failures), `AppPersistenceTest` (restart, opting out) |
| CL-07 | P1 | Android: optional SIM selection. "Device default" omits `simNumber`; otherwise a positive one-based integer. Narrowed to 1 to 3 by SIN-07. Included in the confirmation. A refused selection is reported, never replaced by another SIM | PASS | `ProviderOptionsTest` (omit, 1, 2, invalid values, provider refusal with exactly one request); against loopback fixtures and public docs only, never a real device |
| CL-08 | P1 | Jasmin: optional priority 0-3 and routing tags under Advanced. Unset values are omitted. Tags influence server policy and do not guarantee a route. No headers, URL, callback or free parameters | PASS | `ProviderOptionsTest` (encoding, omission, invalid, injection, refusal mapping); against loopback fixtures and public docs only |
| CL-09 | P1 | Lane C uses its own checksum-pinned Maven distribution; lanes A and B keep Maven 3.9.6 unchanged. Wrong-lane use fails closed | PASS | `maintained/` wrapper (Maven 3.10.3, SHA-256 pinned, SHA-512 and PGP checked), `scripts/lane.sh` refuses a mismatched wrapper, profile or JDK; lanes A/B verified on Maven 3.9.6 unchanged (`.tools/evidence/closeout/maven/`, `final5/*/mvn-version-*.txt`) |
| CL-10 | P1 | Lane C launches with a direct `java --module-path ... --module sinyal/<main>` script (shell and PowerShell), not `javafx:run`. `javafx:run` stays for historical replay | PASS (Linux) | `run-maintained.sh`, `smoke-run-maintained.sh` (nested display, path with a space, `launch/launcher-xephyr.png`); PowerShell script parses and produces the same module path, NOT run on Windows |
| CL-11 | P1 | UI: real-dialog, CRUD, caret insertion, overflow, keyboard traversal and focus tests; focus, long-content, dialog and 125/150/200 % captures; fully reviewed capture matrix for one lane | PASS with open items | `InteractionFlowTest`, `ScaledLayoutTest` (125/150/200 %), reviewed 90-image matrix and extra states in `final5/C-screens`; screen reader, Windows/macOS rendering NOT VERIFIED (`design/review.md`) |

## B1 audit remediation (independent audit, 2026-12-23)

An independent audit returned B1 with 24 findings (SIN-01 to SIN-24). This table states the requirement each one adds or corrects. It outranks older wording elsewhere in this file. Decisions: ADR [0013](adr/0013-transport-policy-and-deadline.md), [0014](adr/0014-simulation-only-replay-builds.md), [0015](adr/0015-outcome-evidence.md).

| ID | Pri | Requirement | Status | Evidence |
|---|---|---|---|---|
| SIN-01 | P0 | Authenticated requests need verified https outside loopback, enforced at check, save, reload, trust, arm and dispatch, before any credential is read | PASS | `EndpointPolicyTest`, `TransportPolicyTest`, `ConfigTest`, `NoNetworkTest`, `TlsHandshakeTest` |
| SIN-02 | P0 | One deadline covers the whole call including the body; on expiry the exchange is cancelled, the outcome is UNKNOWN, one request was sent and the send slot is free | PASS | `JdkHttpTransportTest` (stall, trickle, partial body, disconnect seen by the server, interrupt), `OutcomeEvidenceTest` |
| SIN-03 | P0 | Vonage replies are validated as a whole; mixed, incomplete, inconsistent or unsupported replies are UNKNOWN; no provider text on screen | PASS | `OutcomeEvidenceTest`, `GatewayContractTest` |
| SIN-04 | P0 | Gammu: "nothing was queued" only with proof; every other post-start problem is UNKNOWN | PASS | `GammuGatewayTest`, `SystemProcessRunnerTest` (a small Java child, never Gammu) |
| SIN-05 | P0 | Historical builds simulate only, by construction; live capability is an explicit property of the maintained build | PASS | `BuildInfoTest`, `SimulationOnlyBuildTest`, jar check in `verify.sh` |
| SIN-06 | P1 | Vonage `type` follows the estimated encoding; sender is up to 15 digits or up to 11 letters and digits | PASS | `OutcomeEvidenceTest`, `GatewayContractTest`, `ProviderOptionsTest` |
| SIN-07 | P1 | Android, Jasmin and Twilio success needs the documented types, IDs and states. HTTP 408 is UNKNOWN whatever provider options, such as a SIM, are set | PASS | `OutcomeEvidenceTest`, `ProviderOptionsTest` (every SIM choice with every status class), `LiveSafetyFlowTest` (408 up to History). The vendors' real replies: NOT VERIFIED |
| SIN-08 | P1 | Control characters anywhere in a number are refused, including at the ends | PASS | `PhoneNumberTest`, `InteractionFlowTest` (paste) |
| SIN-09 | P1 | Overview separates attempts, accepted or queued, rejected, unavailable and unknown; parts are estimates | PASS | `BooksTest`, screenshots |
| SIN-10 | P1 | Live Send is disabled with a visible reason until the recipient is allowed; the confirmation is masked by default with a deliberate reveal | PASS | `LiveSafetyFlowTest`, `InteractionFlowTest` (real dialog) |
| SIN-11 | P1 | History opt-in is prospective; one startup read; entries expire during long sessions; leftovers are disclosed | PASS | `BooksTest`, `AppPersistenceTest`, `OrderedWriterTest` |
| SIN-12 | P1 | No write after the folder lock is handed over; unsaved work is shown before the window closes | PASS | `OrderedWriterTest` (lock handover, retry, unsaved files), `AppPersistenceTest` |
| SIN-13 | P1 | The maintained launchers take a validated data folder option that really reaches the application | PASS (Linux) | `scripts/smoke-run-maintained.sh`; PowerShell plan mode with `pwsh`, NOT VERIFIED on Windows |
| SIN-14 | P1 | Verification fails on absent, malformed, missing, skipped, failed or duplicate results; CI runs lane C through it | PASS locally | `scripts/check-reports.py --self-test` (15 kinds of incomplete run); the hosted workflow has NEVER run |
| SIN-15 | P1 | Every display-scale run keeps its own report | PASS | `surefire-reports-scaled-125/150/200`, checked by `check-reports.py` |
| SIN-16 | P1 | Packages come from the maintained lane by default; wrong or stale inputs are refused | PASS (Linux) | `package-unix.sh`, `lane.sh` checks; PowerShell plan mode only |
| SIN-17 | P1 | The packaged runtime can speak modern https and still refuses bad certificates | PASS (Linux) | `scripts/check-image-tls.sh`, including a runtime without `jdk.crypto.ec` that fails |
| SIN-18 | P1 | Package smoke test proves which runtime ran and closes the window normally; real install stays open | PASS for the unpacked payload | `scripts/smoke-package.sh [--deb FILE]`; installing it: B2-09 |
| SIN-19 | P1 | Platform and IDE prerequisites documented; other systems stay open | PASS for the text | Prerequisites and refusals (`ide.md`, `fetch-jdks.sh`). IDEs on Linux: B2-07. Windows and macOS: NOT VERIFIED |
| SIN-20 | P1 | History keeps result and number visible when narrow; focus, keyboard and truncation evidence covers tables and wrapped text | PASS (Linux) | `KeyboardAccessTest`, `ScaledLayoutTest`, `StatesScreenshotTest`; screen reader NOT VERIFIED |
| SIN-21 | P1 | Every bootstrap and shipped artifact is mapped and scanned | PASS | `scripts/advisory-map.py`, `advisory-map.tsv` |
| SIN-22 | P2 | The provider form keeps profile, server, trust and live state in sight | PASS | `KeyboardAccessTest`, screenshots |
| SIN-23 | P2 | The set of changes that turn live sending off is written down and matches the code | PASS | `LiveSafetyFlowTest` (edits, and what changes nothing), `ProvidersFlowTest` (switching), `CredentialSourceFlowTest` (forgetting), `SettingsResetFlowTest` (reset), paragraph below. Removing a provider: TEST-03 |
| SIN-24 | P2 | Each provider says whether it is simulated, fixture-tested or hardware-tested | PASS for the labels | Provider form, `providers.md`, `uat-plan.md`; hardware and accounts: NOT VERIFIED |

**Changes that turn live sending off:** choosing another provider; saving any edit to the provider in use (name, address, credential, sender, SIM, routing, command); removing any provider; "Forget credentials"; "Reset appearance and providers"; closing Sinyal. Theme, motion, text size and history settings do not: they cannot change where or how a message goes.

## B2 corrections (repository, platforms, packaging)

Defects found while preparing Gate B2. None adds a feature. Statuses and evidence for the whole gate: [b2-verification.md](b2-verification.md).

| ID | Pri | Requirement | Status | Evidence |
|---|---|---|---|---|
| B2-01 | P1 | Text files keep LF on every system, so the lane checks and the jar do not depend on Git settings | PASS | Checkout with Windows Git settings: `lane.sh` refused the wrapper before, accepts it now |
| B2-02 | P1 | The test suite can pass on Windows: only assertions about POSIX permission bits are left out there, none is skipped | PASS in emulation | `ProcessTrustTest`, `GammuGatewayTest` with a Windows JDK under Wine; real Windows NOT VERIFIED |
| B2-03 | P1 | Gammu trust accepts a config owned by the current account on Windows too, where Java reports owners as `MACHINE\user`. The account is compared, not its name; an account that cannot be looked up is refused. Administrators count like root | PASS in emulation | the same |
| B2-04 | P1 | A failed `jlink` or `jpackage` stops the Windows script; the macOS bundle gets a version macOS accepts | NOT VERIFIED | written from the OpenJDK source; needs both systems |
| B2-05 | P1 | The package carries the license texts of OpenJFX and Gson | PASS (Linux) | `packaging/legal/`, `package-unix.sh` |
| B2-06 | P1 | The hosted workflow starts by hand only until a hosted run has passed | PASS (static) | `verify.yml`, `CONTRIBUTING.md` |
| B2-07 | P1 | IDEs import the project without errors: `module-info.java` lies at the source root, where Eclipse, VS Code and NetBeans look for it; NetBeans gets module-path Run and Debug actions | PASS (Linux) | `ide.md` |
| B2-08 | P1 | Every provider form and every Settings tab, with the longest profile name: controls named, no cut text, list buttons whole at 800x600 with large text. The list never hides a profile's LIVE or "in use" mark | PASS (Linux) | `FormCoverageTest`; `design/review.md` |
| B2-09 | P1 | Installing, upgrading, a failed upgrade, removing and purging the `.deb` work and keep the user's settings | PASS in a container | `scripts/test-deb-container.sh`; a real desktop NOT VERIFIED |
| B2-10 | P1 | Gammu trust refuses an explicit config whose owner cannot be verified, for whatever reason (no owner on that file system, unreadable, access denied). Without a verified owner nothing is approved and nothing runs | PASS | `ProcessTrustTest`: a file system without owners, a missing file, a denied path, an unknown account. `GammuGatewayTest`: the fake process runner is never called |
| B2-11 | P1 | `package-unix.sh` hands the installer step the image `jpackage` really makes: `Sinyal.app` on macOS, `Sinyal` on Linux. Without that image it stops | PASS for the paths, with stand-ins for the tools; a real DMG NOT VERIFIED | `scripts/test-package-paths.sh`, part of `verify.sh` |
| B2-12 | P1 | Sinyal is under the MIT License. Packages carry the text and name the public maintainer; the `.deb` has the contact address the owner supplied | PASS for the `.deb` in a container; MSI and DMG NOT VERIFIED | `LICENSE`, `scripts/test-deb-container.sh` |
| B2-13 | P2 | The macOS bundle version cannot collide with a later release | Decided: no public DMG before 1.0.0. A real DMG NOT VERIFIED | `adr/0016-macos-bundle-version.md` |

## B2 completion (independent audit of the corrected candidate, 2026-12-24)

The audit confirmed B2-10 and B2-11 and returned the candidate for the findings below (R1 to R14). Each local defect was first shown by a failing test. Where a row here says more than an older row, this one holds.

| ID | Audit | Pri | Requirement | Status | Evidence |
|---|---|---|---|---|---|
| BC-01 | R1 | P0 | "Reset appearance and providers" resets theme, motion, text size and provider profiles, and forgets unsaved provider edits, credentials, approvals and allowed destinations. History, the choice to keep it, its age limit and templates stay, also after a restart. Only the Privacy tab deletes saved history, after a question | PASS | `SettingsResetFlowTest`, `ConfigTest` |
| BC-02 | R2 | P0 | A credential has one source, chosen by Save: the typed value or the environment variable. The other one is never used in its place. The form names the source in use, never its value. "Forget credentials" also drops typed values that were not saved | PASS | `CredentialSourceFlowTest`, `ConfigTest` |
| BC-03 | R3 | P0 | Every live send that ended UNKNOWN is remembered until Sinyal closes, as a keyed hash of number and text. The same number and text warn again whatever happened in between and whichever provider is used. When the memory is full, every live send warns | PASS | `PendingSendFlowTest`, `UnresolvedSendsTest`. Limits: ADR 0018 |
| BC-04 | R4 | P0 | While a send runs, the provider in use cannot be switched, edited, removed or reset, whatever screen asks. Turning live sending off always works | PASS | `PendingSendFlowTest` (a held fake gateway; success, exception, timeout) |
| BC-05 | R5 | P1 | Settings, Overview and History show the current state: provider count and live state, history choice and age limit, dates after midnight and after 24 hours. A provider named "All" can be filtered | PASS | `CurrentStateFlowTest` (a clock the test moves) |
| BC-06 | R6 | P1 | The Messaging tab separates the 160-character limit of Sinyal from the units that decide the number of parts, with examples | PASS | `CurrentStateFlowTest`, `SegmentEstimatorTest` |
| BC-07 | R6 | P1 | Philippine mobile numbers are 09 plus nine digits, or 0813, 0817, 0895, 0896, 0897 or 0898 plus seven; every other 08 number is refused ([ADR 0017](adr/0017-philippine-mobile-prefixes.md)) | PASS | `PhoneNumberTest` (all 100 prefixes 0800 to 0899) |
| BC-08 | R7 | P1 | "Deleted" is said when the disk confirms it; a failure says what stays and what to do. Local files are read strictly: exact types, whole schema numbers, no duplicate ids. A file too large to be read back is never written | PASS | `DeleteFlowTest` (real dialogs), `BooksTest`, `StorageTest`, `ConfigTest`, `OrderedWriterTest` |
| BC-09 | R14 | P0 | A build can send only if it says both `live=true` and lane `maintained` | PASS | `BuildInfoTest`, `SimulationOnlyBuildTest` |

## Repair round (audit of the whole project, 2026-12-25)

The items the audit of `classic-b2` found necessary, plus seven small ones in the same places. IDs are those of the audit. Where a row here says more than an older row, this one holds. Each defect is first shown by a failing test. OPEN = not built yet.

### Saved data
| ID | Pri | Requirement | Status | Evidence |
|---|---|---|---|---|
| CODE-01 | P0 | An older write that failed is dropped as soon as a newer write or deletion of the same file is queued or running. Closing never puts an older version or a deleted file back | PASS | `OrderedWriterTest`, `StorageTest` |
| CODE-03 | P0 | A file whose schema number is higher than this version knows is not damaged: it stays where it is, is not written in this session, and a notice says that a newer Sinyal wrote it | PASS | `StorageTest`, `ConfigTest`, `ProtectedFilesTest`, `AppPersistenceTest` |
| CODE-04 | P0 | A file that cannot be read, or cannot be moved aside, is not written in this session either; a notice says so. Only a file that was read and makes no sense is set aside as damaged. An earlier `.corrupt-` copy is never replaced | PASS (POSIX); Windows NOT VERIFIED | `StorageTest`, `ProtectedFilesTest` |
| CODE-11 | P0 | Templates, history entries or saved providers that cannot be used are counted in a notice, and the file is copied to `<name>.corrupt-<time>` before the first save that would drop them. No copy, no save | PASS | `ProtectedFilesTest`, `BooksTest`, `AppPersistenceTest` |
| UI-01, CODE-10 | P0 | A shorter history age limit first says how many saved entries it deletes and asks; Cancel keeps limit and entries. The box shows the limit really in use, also one that is not in its list, and can be changed before saving is turned on. A saved limit that cannot be used becomes 365 days, so a guess never deletes | PASS | `PrivacyFlowTest`, `ConfigTest` |
| REQ-09 | P1 | The privacy page and the Privacy tab name everything a saved entry holds: internal id, time, provider name and type, masked number, parts, result | PASS | `PrivacyFlowTest` (tab); page by reading |
| TEST-08 | P1 | Tests hold the storage promises: no temporary file after a failed move, the damaged file kept byte for byte, an unexpected exception does not end the writer, a running write counts as unsaved | PASS; each test noticed the fault it is for | `StorageTest`, `OrderedWriterTest` |

### Sending
| ID | Pri | Requirement | Status | Evidence |
|---|---|---|---|---|
| PROV-01 | P0 | Gammu always gets `-len 400`, so versions before 1.45.0 send the whole text | PASS as command line; no modem was used | `GammuGatewayTest` |
| UI-02 | P0 | Closing during a live send asks first ("may already be on its way"). Whoever quits anyway leaves an entry "Not confirmed" (until OWN-1: "Unknown outcome") in history, saved if saving is on and works ([ADR 0020](adr/0020-quitting-during-a-live-send.md)) | PASS | `ClosingFlowTest` |
| REQ-03 | P0 | The live question and the progress area say that a submitted message cannot be recalled | PASS | `OutcomeFlowTest` |
| UI-03 | P1 | A simulated failure says that it is simulated and that nothing left the device, and gives no advice about the provider | PASS | `OutcomeFlowTest` |
| UI-07 | P0 | The end of a send takes the keyboard focus only if nothing else took it since the send began | PASS | `OutcomeFlowTest` |
| UI-08 | P1 | A result names masked number and time. A field marked with an error is checked again while it is edited | PASS | `OutcomeFlowTest` |
| UI-09 | P1 | The result comes into sight on Compose, and another open page gets a short message | PASS | `OutcomeFlowTest` |
| UI-12 | P1 | Live sending cannot be turned on while the profile is incomplete; the reason names what is missing, session trust and approval too | PASS | `ProvidersFlowTest`, `ConfigTest`, `GammuApprovalFlowTest`, `LiveSafetyFlowTest` |
| PROV-03 | P1 | Twilio senders may also be names (up to 11 letters, digits, spaces and the signs Twilio lists, at least one letter) and short codes of 3 to 7 digits | PASS as format; no account was used | `ConfigTest`, `GatewayContractTest` |
| PROV-04 | P1 | The Vonage sender starts empty. A text with a link to a Philippine number gets a hint that networks may block it. The guide has a section on Philippine sender names | PASS. The hint knows common endings only | `MessageBodyTest`, `OutcomeFlowTest`, `ConfigTest` |
| PROV-07 | P1 | The Android adapter uses the documented path `/messages`, once, with no second try elsewhere | PASS against a fixture | `GatewayContractTest` |
| TEST-04 to 07, 09, 11 | P0 | Every rule that protects live sending has a test that fails when the rule is taken out: allowed list, open confirmations, trust and approval after "Forget credentials", Gammu input and approval, wording and colour of all six outcomes | PASS; every named fault was put in and noticed | `LiveModeTest`, `TransportPolicyTest`, `ProcessTrustTest`, `GammuGatewayTest`, `GammuApprovalFlowTest`, `LiveSafetyFlowTest`, `OutcomeFlowTest`, `AppFlowTest` |

### Screens
| ID | Pri | Requirement | Status | Evidence |
|---|---|---|---|---|
| UI-04, UI-18 | P0 | Storage and build notices stand above every page, once each, and can be dismissed. "Could not be saved" goes away when a later save works and comes back with every new failure; what was found at the start stays until it is dismissed. In a window that cannot save, closing with changes asks | PASS | `NoticesFlowTest`, `NoticeAreaTest`, `ProtectedFilesTest` |
| UI-05 | P1 | Provider names of 40 characters wrap on Overview; no visible text lies outside its panel, and notices never push a control out of reach | PASS | `OverviewAndMenuTest`, `NoticeAreaTest`, `FormCoverageTest`, `ScaledLayoutTest` |
| UI-06 | P1 | Closing with unsaved template or provider edits asks once and names them | PASS. An unsent text on Compose is not kept and not asked about | `NoticesFlowTest` |
| UI-10 | P1 | Tab leaves the template text field, as on Compose | PASS | `HelpFlowTest` |
| UI-13, UI-19, REQ-15 | P1 | "Manage providers" opens the providers tab; the first-template button is not cut; the texts say that editing the provider **in use** turns live sending off | PASS | `OverviewAndMenuTest`, `FormCoverageTest` |
| UI-14 | P0 | The narrow menu still says LIVE, SIM or OFF in words | PASS | `OverviewAndMenuTest`, `ContrastTest` |
| UI-16 | P1 | The setup guide and the list of keys are inside the application, reached with F1 and from every text that mentions them. F1 does nothing while a question is open | PASS | `HelpFlowTest` |
| REQ-07 | P1 | The part ruler shows the real fill of each part and never an empty last part | PASS | `SegmentEstimatorTest`, `CurrentStateFlowTest` |
| REQ-11 | P1 | Every label that stands beside a field is tied to it (`labelFor`) | PASS; screen readers NOT VERIFIED | `KeyboardAccessTest` |
| CODE-08 | P1 | "Use in Compose" takes the text on screen after checking it | PASS | `TemplatesFlowTest` |
| CODE-12 | P1 | About shows the version the build wrote into the jar | PASS | `BuildInfoTest`, `CurrentStateFlowTest` |
| TEST-03 | P1 | Template saving and deleting, and adding, duplicating and removing a provider run through the real buttons, with both answers | PASS | `TemplatesFlowTest`, `ProviderListFlowTest` |

### New parts
| ID | Pri | Requirement | Status | Evidence |
|---|---|---|---|---|
| REQ-04 | P1 | Compose offers the provider last used. Accepting selects it and nothing more: Sinyal starts in the simulator, live sending stays off. Only the internal id is saved | PASS | `LastUsedTest`, `LastUsedFlowTest` |
| REQ-05 | P1 | "Test connection" for Twilio and Vonage: asks first, one request to an address that cannot send, same rules as sending before a credential is read, no secret in the address, never by itself, never turns live sending on. The other providers keep "Local checks only" with the reason; Jasmin too, because it would need the password in the address ([ADR 0021](adr/0021-connection-test.md)) | PASS with loopback servers and doubles; real providers NOT VERIFIED | `ConnectionTestTest`, `ConnectionTestFlowTest` |
| CODE-06 | P1 | An unexpected error shows one plain message and goes to a small rotating log (SLF4J, Logback). No number, text, address, credential or foreign exception message gets in ([ADR 0022](adr/0022-error-log.md)) | PASS on Linux | `ErrorLogTest`, `UnexpectedErrorsTest`, `SinyalAppTest` |
| REQ-06 | P1 | The suites that need no display run by themselves without one; the run with a display stays the one that counts | PASS | `./scripts/verify.sh --no-display` |

### Scripts and documents
| ID | Pri | Requirement | Status | Evidence |
|---|---|---|---|---|
| BUILD-33, BUILD-34 | P0 | One current toolchain; the January 2024 lanes stay in the tag; a build without a profile cannot send ([ADR 0019](adr/0019-one-current-toolchain.md)) | PASS | `BuildInfoTest`, `SimulationOnlyBuildTest`, `lane.sh` |
| BUILD-09 | P1 | `verify.sh` picks a Python 3.8 or later that really starts, not the Microsoft Store placeholder | PASS with stand-ins; Windows NOT VERIFIED | `scripts/test-python-choice.sh` (6 cases) |
| BUILD-11 | P1 | Running, checking and packaging work for a version without `-SNAPSHOT` | PASS with stand-ins | `scripts/test-package-paths.sh` (release beside other jars; only a wrong jar) |
| BUILD-13, BUILD-04 | P1 | The documents give PowerShell commands that a default Windows allows, and the prerequisites per system | PASS as text; Windows and macOS NOT VERIFIED | [README](../README.md), [ide.md](ide.md), `packaging/README.md`, `packaging/test-plan.md` |
| BUILD-17 | P1 | The hosted checks name their system versions | PASS as text; never run | `.github/workflows/verify.yml` |
| BUILD-01, BUILD-03, REQ-12, PROV-02 | P1 | No document contradicts another; `PRODUCT.md` is gone; each PASS row names a test that proves it; the live check starts with Twilio's test credentials, not a trial account | PASS, by reading and link check | Commits `5ccb729` and the review after it |

## Optional round (approved 2026-12-26)

The remaining optional items of the audit, and two changes the owner asked for when reviewing the repair round. IDs are those of the audit; OWN-1 and OWN-2 are the owner's. Where a row here says more than an older row, this one holds.

### The owner's two changes
| ID | Pri | Requirement | Status | Evidence |
|---|---|---|---|---|
| OWN-1 | P0 | Closing during a live send offers three choices: wait for the answer and then close, close now, keep Sinyal open. Waiting closes the window by itself when the provider took the message, and keeps it open with the result when not. No screen says "unknown": the result is called "Not confirmed", says why in plain words, says where to look it up for this provider, and carries a short fixed reason code for developers | PASS | `ClosingFlowTest`, `OutcomeFlowTest`, `OutcomeEvidenceTest`, `GammuGatewayTest`, `BooksTest` ([ADR 0023](adr/0023-not-confirmed.md)) |
| OWN-2 | P0 | "Test connection" for Jasmin. With the optional address of Jasmin's REST API: one `GET /secure/balance`, password in the sign-in header, never in an address. Without it: one `GET /ping` without credentials, and the answer says that username and password were not checked. Trust covers both addresses. Proven against a real Jasmin server in a throwaway container without a route to any phone network | PASS | `ConnectionTestTest`, `ConnectionTestFlowTest`, `scripts/test-jasmin-container.sh` ([ADR 0021](adr/0021-connection-test.md)) |

### Data and providers
| ID | Pri | Requirement | Status | Evidence |
|---|---|---|---|---|
| CODE-16 | P1 | Sinyal restricts the rights only of a data folder it created itself. The files are always owner-only | PASS | `StorageTest`, `ErrorLogTest`. That no other user can read in the instant before the first byte is by design (files are created with owner-only rights), not by a test. Windows and macOS NOT VERIFIED |
| CODE-18 | P1 | Loading an old history file adds all entries at once; Overview and History refresh once | PASS | `BooksTest` |
| REQ-08 | P1 | Local files and provider replies are read as strict JSON: no comments, no single quotes, no unquoted names, no repeated key | PASS | `StrictJsonTest`, `StorageTest`, `OutcomeEvidenceTest` ([ADR 0003](adr/0003-json-gson-strict.md)) |
| REQ-10 | P2 | The documents state the real rule for refused addresses and what a server version would need | PASS | By reading: `docs/risk.md` |
| PROV-05, PROV-06 | P2 | Jasmin: a 403 names credentials, rate limit and balance as possible reasons; the form says that Jasmin takes 1 to 16 characters for username and password | PASS | `ProviderOptionsTest` |
| PROV-19 | P2 | Twilio: a refusal shows Twilio's own numeric code, never its text; the sender for test credentials is called a test sender | PASS | `OutcomeEvidenceTest`, `ProviderOptionsTest`; real Twilio replies NOT VERIFIED |
| REQ-14, TEST-13 | P1 | One table tests every provider with every class of failure reply; time limits and malformed answers have tests that fail when the rule is removed | PASS | `FailureTableTest` (4 providers, 19 cases each), `JdkHttpTransportTest`. The connect limit itself is checked by reading |
| TEST-16 | P2 | No test depends on the speed of the machine: waits are for conditions, limits are generous | PASS | `FxSupport.settle`; whole suite passed under heavy load |

### Compose, templates and window
| ID | Pri | Requirement | Status | Evidence |
|---|---|---|---|---|
| CODE-09 | P1 | A very long pasted text does not block the window: the ruler draws a limited number of parts and says how many more there are | PASS | `ComposeFlowTest`. With 500 KB of text each change still takes about a second in JavaFX itself |
| CODE-15, UI-23 | P1 | Deleting a single template or history entry asks nothing and offers Undo. With unsaved edits in the template editor there is exactly one question | PASS | `TemplatesFlowTest`, `DeleteFlowTest`, `HistoryUndoTest`, `HistoryFlowTest`, `ToastsTest` |
| CODE-21 | P2 | Unused icons, methods and style rules are gone; the template picker follows a theme change | PASS | `ComposeFlowTest` (theme); the unused parts by search |
| REQ-13 | P1 | Tests for the Compose promises: Enter does not send, the draft survives a provider change, "No" to clearing keeps the draft, the example asks before it replaces a text | PASS | `ComposeFlowTest` |
| UI-15 (Compose, Templates) | P1 | The error text is part of what a screen reader gets for the field | PASS | `ComposeFlowTest`, `TemplatesFlowTest`; a real screen reader NOT VERIFIED |
| UI-20 | P2 | Compose starts with the recipient focused; "Insert template" opens a list that offers to create a template when there is none; one click inserts | PASS | `ComposeFlowTest`, `AppFlowTest` |
| UI-21 | P2 | Window size, position and collapsed menu are kept with the settings and are checked against the screens at the start | PASS | `WindowPlacementTest`, `WindowSettingsTest`, `SinyalAppTest`; maximizing with a real window manager and several real screens NOT VERIFIED |

### History and settings
| ID | Pri | Requirement | Status | Evidence |
|---|---|---|---|---|
| CODE-13 | P1 | Choosing a simulated outcome keeps the simulator shown as the provider in use | PASS | `ProvidersFlowTest` |
| CODE-19 | P2 | Typing in the Gammu form does not read and hash the program again; every send still does | PASS | `GammuApprovalFlowTest` |
| TEST-12 | P1 | The answer "No" of every confirmation has a test that fails when the question is skipped | PASS | `AnswerNoTest`, `ClosingFlowTest` |
| UI-11 | P1 | History sorts by every column, "When" by time | PASS | `HistoryFlowTest` |
| UI-15 (provider form) | P1 | A check or save that fails marks every wrong field, ties the reason to it and focuses the first | PASS | `ProviderFormErrorsTest`; a real screen reader NOT VERIFIED |
| UI-17 | P2 | Settings can open the data folder, copy its path, and delete leftover files after a question | PASS | `LeftoverFilesTest`, `DataFolderFlowTest`; the real file manager NOT VERIFIED |
| UI-22 | P2 | A result and selected history rows can be copied; history can be exported as CSV with masked numbers. "Write again" waits for contacts (phase 1) | PASS | `HistoryTextTest`, `HistoryFlowTest`; a real spreadsheet program NOT VERIFIED |
| UI-24 | P2 | The motion choice says what it really follows. Following the system theme needs a newer JavaFX and stays open | PASS | `ConfigTest`; versions in [risk.md](risk.md), D-11 |

### Scripts, documents and GitHub
| ID | Pri | Requirement | Status | Evidence |
|---|---|---|---|---|
| BUILD-02, REQ-16 | P2 | References to private evidence are marked as such; older decisions carry a line that names what replaced them | PASS | By reading and link check |
| BUILD-05 | P2 | The README starts with a picture, what Sinyal does, and one command per system | PASS | By reading; the picture comes from `StatesScreenshotTest` |
| BUILD-07 | P1 | Private vulnerability reporting is on | PASS | GitHub answered `{"enabled":true}` on 2026-12-26 |
| BUILD-08 | P1 | The bug form warns before a number, a text or a credential is posted | NOT VERIFIED on GitHub | The form is written and parses; GitHub shows it only after the first push |
| BUILD-12, BUILD-16 | P2 | Scripts that cannot work on a system say so at the start and name the right one | PASS on Linux | `scripts/test-package-paths.sh`; Windows and macOS NOT VERIFIED |
| BUILD-14 | P2 | The PowerShell scripts check Maven's version; the MSI carries license, description and a fixed upgrade code | NOT VERIFIED | Written; needs Windows for a real MSI |
| BUILD-15 | P2 | Packaging on Linux for ARM takes the ARM libraries | NOT VERIFIED on ARM | `scripts/test-package-paths.sh` with stand-in tools |
| BUILD-18, BUILD-19, BUILD-21 | P2 | A failed hosted run keeps its reports; packaging jobs for the three systems can be started by hand; Dependabot watches the pinned actions only | NOT VERIFIED on GitHub | The files parse and pass `actionlint`, which does not know the runner `macos-26` yet; no hosted run was started |
| BUILD-22, BUILD-23 | P2 | Build tools without known advisories where fixes exist; one written release step compares the JDK and JavaFX with the newest patch | PASS | [advisories.md](advisories.md), `scripts/test-check-runtime.sh` |
| TEST-10, TEST-17 | P2 | Tests that asserted almost nothing assert the promise; coverage can be measured on request; the trace table names the right tests | PASS | `ScreenshotMatrixTest`, `StatesScreenshotTest`, `scripts/coverage.sh` (2026-12-26, before the last merges: 96 % of lines, 89 % of branches) |

## Cross-artifact analysis (Gate A)

Conflicts and gaps found while reading the brief against the framework, the machine and Maven Central:

1. **Reference path.** The brief says the files live in a private reference directory; they first sat, untracked, in the project folder. Resolved in B1: files hash-verified and moved out; the repo no longer depends on them; only the two SVGs live in resources.
2. **No JDK 17 installed; global installs forbidden.** Resolved by ADR 0006 (two local lanes).
3. **Module name.** The mandated package contains a digit-terminated component, which `-Xlint:all -Werror` rejects as a module name. Resolved by ADR 0001 (module `sinyal`).
4. **Test tooling vs the cutoff.** TestFX 4.0.18 (2024-02-07) and Monocle 17.0.10 (2024-02-11) are *after* 2024-01-26. TestFX 4.0.17 is before, but pulls JUnit 4, Mockito and old Monocle. B0 uses plain `Platform.startup` for a display lane instead. Consequence: there is no headless JavaFX lane yet; the FX tests are skipped when no display exists, and that gap is NOT VERIFIED, not hidden.
5. **Maven wrapper plugin.** `maven-wrapper-plugin` 3.2.0's jar is dated 2023-03-08; one POM copy on Central shows a 2025 re-upload date. The wrapper was generated once with it; no build uses it. Recorded in `baseline.md`.
6. **Brief says "JDK HttpClient"** but B0 has no network code; `java.net.http` is added in B1 together with the first adapter.
7. **"Task/Service" vs headless tests.** JavaFX `Task` needs the toolkit. The single-flight rule lives in plain Java so it can be tested without a display; the `Task` wrapper is tested in the display lane.
8. **Placeholders.** The brief forbids placeholder navigation in the final candidate. B0 shows Templates/History/five providers as honest "not available yet" states; B1 must replace every one. Tracked in the rows above.
9. **Legal.** Local-only personal-data handling (recipient numbers) is noted in `risk.md`; no legal conformity is claimed.
