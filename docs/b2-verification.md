# Gate B2 verification

**Record of the gate as it was checked on 2026-12-24, before the first commit.** Since then: accepted, committed as `cf7eaf3` and tagged `classic-b2` ([decision](decisions/b2-approval.md)); one toolchain is left, and "lane C" below means that one ([ADR 0019](adr/0019-one-current-toolchain.md)). Work after the gate: [spec.md](spec.md), "Repair round".

Scope: repository readiness, platforms, IDEs, packaging, accessibility, dependencies. The completion pass after the independent audit also corrected the program. Status words: PASS, FAIL, BLOCKED, NOT VERIFIED, N/A. Reading a script, an emulator or a container never counts as a native run. Results of the final run on the frozen files, with hashes: [checkpoint.md](checkpoint.md).

## Requirements
| Area | Status | Basis | Missing |
|---|---|---|---|
| B1 baseline kept | PASS | [decision record](decisions/b1-approval.md); hashes equal before the first edit | |
| Repository readiness | PASS, decisions open | "Repository" below | |
| Hosted checks by hand only | PASS as text only | `verify.yml`: only the trigger changed; `actionlint`; way back in `CONTRIBUTING.md` | A hosted run: NOT VERIFIED |
| Windows and macOS | NOT VERIFIED | "Platforms" below | Real machines |
| IDEs | PASS for four on Linux; IntelliJ needs one setting for tests | [ide.md](ide.md) | Other systems |
| Packaging | PASS on Linux and in a container; macOS paths with stand-ins only | [packaging/README.md](../packaging/README.md), [test plan](../packaging/test-plan.md) | Real desktops |
| Interface and accessibility | PASS with limits, on a virtual Linux display | [design/review.md](design/review.md), "Gate B2" | Screen readers, real desktops |
| Dependencies | PASS for the investigation | [advisories.md](advisories.md); the options of that time are in the tag `classic-b2` | None: the pins have moved since |
| Providers | PASS against fixtures, adapters unchanged | [providers.md](providers.md), Android routes by app version; [uat-plan.md](uat-plan.md) | Real accounts and devices: NOT VERIFIED |
| Program defects from the audit | PASS | "Completion after the independent audit" below | |
| Risk and debt | Recorded, open items listed | [risk.md](risk.md) | |

## Platforms
| | Ubuntu 24.04 x64 | Windows 10 Pro 22H2, Windows 11 | macOS Apple Silicon | macOS Intel |
|---|---|---|---|---|
| Build and tests | PASS, three lanes | **NOT VERIFIED.** Emulation: Windows JDK 17.0.21.1 with Wine, every suite of lane C passed except the display scales, which exist on Linux only | NOT VERIFIED | NOT VERIFIED |
| Start from source | PASS | NOT VERIFIED; PowerShell scripts parse and plan on Linux | NOT VERIFIED | NOT VERIFIED |
| App image | PASS | NOT VERIFIED; same steps in emulation, see below | NOT VERIFIED | NOT VERIFIED |
| Installer | `.deb` PASS in a container; real desktop NOT VERIFIED | MSI NOT VERIFIED | DMG NOT VERIFIED | DMG NOT VERIFIED |
| Windows and dialogs look right | PASS, virtual display | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED |
| Screen reader | No accessible child controls exposed in the tested setup | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED |

**What emulation showed.** The accepted B1 files failed there with 18 errors: tests that set POSIX permissions, and one defect in the program, which refused every Gammu config because Windows names owners `MACHINE\user` (B2-02, B2-03). After the fixes all suites passed. The app image from the same `jlink` and `jpackage` steps opened its window in simulation and used `%APPDATA%\Sinyal`; the MSI step stopped because WiX is missing. Text colours looked inverted with Wine's subpixel text and were right without it, so look at the text first on a real Windows. Some display tests ran into their 10 s limit while the machine was busy and passed when run alone. After the review correction `ProcessTrustTest` and `GammuGatewayTest` were repeated there and passed. Emulation says nothing about SmartScreen, real file permissions, fonts, scaling, screen readers or MSI installation.

**What reading showed.**
- Windows: the Android, Jasmin, Twilio and Vonage code has no system-specific part. A bare command name needs `.exe`. The MSI upgrade code comes from vendor and name, so an upgrade replaces the old version. The vendor changed to the maintainer's name before any MSI was made public.
- macOS: Apple Silicon and Intel take different JavaFX files; the script picks them by `uname -m`. `jpackage` refuses version 0.1.0, hence 1.1.0 in the bundle, a number a later release will want, so no DMG is public before 1.0.0 (ADR 0016). `jpackage` names the image `Sinyal.app` there; the first B2 candidate passed `Sinyal` to the DMG step, which would have failed (B2-11). `scripts/manifest.sh`, `fetch-jdks.sh` and `dep-inventory.sh` use GNU tools and are for Linux.
- Windows 10 lost general support in October 2025. It stays a target by your choice.

## Corrections after the independent review
| Finding | Defect | Correction, permanent test |
|---|---|---|
| macOS image path (B2-11) | The DMG step got a path that never exists on macOS | Right name per system, stop if the image is missing. `scripts/test-package-paths.sh`, run by every `verify.sh` on Linux and macOS. A real DMG stays NOT VERIFIED |
| Config owner (B2-10) | An owner that could not be read counted as fine, although the rule says it must be the current user | Refused. Two tests in `ProcessTrustTest` and one in `GammuGatewayTest`, which proves that the process runner is never called. Two of the three fail if the owner check is no longer called |

Each defect was first reproduced by a failing test on the returned candidate; all pass now. The rest of the correction is packaging and documents: `pom.xml`, wrappers, dependency records, provider adapters, `SendService` and `HttpOutcomes` are byte-identical to the accepted B1 source.

## Completion after the independent audit
Every defect was first shown by a failing test on the reviewed candidate, then fixed. Rows, tests and limits: `spec.md`, BC-01 to BC-09.

| Finding | Defect | Now |
|---|---|---|
| R1 | "Reset all settings" turned history saving off and deleted the file | The reset covers appearance and providers only; history, its settings and templates stay, also after a restart |
| R2 | A typed credential was used although the environment variable was chosen; Forget left unsaved typing behind | One source per field, chosen by Save, named in the form; Forget clears both |
| R3 | Any later send made Sinyal forget an UNKNOWN one | All are remembered for the session, for every provider ([ADR 0018](adr/0018-unresolved-sends.md)) |
| R4 | The provider in use could be edited, removed or reset while a send ran | Refused below the screens; turning live off always works |
| R5 | Settings, Overview and History could show old state; a provider named "All" broke the filter | They follow the state, midnight and the 24-hour limit |
| R6 | Help mixed characters and encoding units; six Philippine 08 prefixes were refused | Both corrected ([ADR 0017](adr/0017-philippine-mobile-prefixes.md)) |
| R7 | "Deleted" before the disk had it; loose reading of files; an invalid age limit could delete history | Said after the write; strict reading; back to 30 days with a notice |
| R8 | Three unused names, IDE notes | Names removed; the two `Stage` notes explained in [ide.md](ide.md) |
| R14 | A contradictory build file could allow live sending | Both `live=true` and lane `maintained` are needed |

The final run also exposed a weak spot in the packaging smoke test: the real mouse, moving over the nested test window, could make its click miss. `scripts/x11-window.py` now aims again until the pointer stays, or stops with a clear message.

R9 to R13 need real systems, accounts or decisions: [completion-plan.md](completion-plan.md).

## Repository
| Check | Status |
|---|---|
| README, contributing, security, third-party notices, index | PASS |
| Line endings the same on every system | PASS |
| Ignored: tools, build output, caches, IDE files, crash logs | PASS |
| No secret, personal path, private reference or real number | PASS; the scanner's two hits are invented test values (`GatewayFixtures`, `ProvidersFlowTest`) |
| Nothing staged or committed before the decision | PASS on 2026-12-24. The first commit followed the same day |
| License | MIT, `LICENSE` |
| Private vulnerability reporting switched on at GitHub (`SECURITY.md` relies on it) | NOT VERIFIED, owner setting |

The GitHub repository is already public and empty, so the first push publishes everything at once. The first commit was made locally and is not pushed; its list, file by file with size, mode, hash and reason, is in the private review archive.

## Decisions for the owner
1. Accept or return this B2 candidate. **Accepted on 2026-12-24.**
2. Build tools: allow the pin changes in `advisories.md`, or keep the review date. Open.
3. Android: move from `/message` to `/messages`. **Done in the repair round** (PROV-07).
4. First commit: **done.** Open: push, then one hosted run started by hand, then automatic checks.
5. Code signing for Windows and macOS, only if packages are to be published. Open.

Decided on 2026-12-24: MIT License; public maintainer Miguel Harvey N. Velasco (@CodeExplorer430) with the contact address in the `.deb`. Security reports stay separate (`SECURITY.md`). No public DMG before 1.0.0 (ADR 0016). Six Philippine 08 prefixes accepted (ADR 0017). The warning before a repeated send ignores the provider (ADR 0018). A credential has one source (ADR 0009).
