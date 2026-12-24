# Checkpoint: Gate B2, completion after the independent audit, 2026-12-24

**Gate:** A, B0 and B1 approved ([B1 record](decisions/b1-approval.md)). The corrected B2 candidate was audited: its two corrections were accepted locally, and 14 further findings came back. The local ones (R1 to R8, R14) are done. **Gate B2 accepted by Miguel on 2026-12-24.** This is the first commit, tagged `classic-b2`: the last version with the January 2024 lanes as its main line. Nothing is pushed or published, and no hosted check has run. The detailed history is kept privately.

## Identity
- **Candidate, manifest without this file: `a368ada597d69c9d02a647d834f6a5f779b593f48655ac168490586a3c08802e`** (`./scripts/manifest.sh`), the same before and after the final run.
- Audited candidate: `d778f63369a0d0e9afc622af76e2fe00a334b69ec82320c6575b94b41856f527`. Accepted B1: `7e1775700a3b782fab2965a94bfb274a7b6c78b822bd973d17d0aaea4a8e9140`.
- Unchanged since the audit: `pom.xml`, both Maven wrappers, dependency records, provider adapters, `SendService`, hosted checks, and all scripts except the click helper `scripts/x11-window.py`.

## What changed
[b2-verification.md](b2-verification.md), "Completion after the independent audit"; rows BC-01 to BC-09 in [spec.md](spec.md). Decisions: ADR 0016 (accepted), 0017, 0018.

## Fresh results on these files
| Check | Result |
|---|---|
| Lanes A, B, C, isolated, offline, virtual display | PASS, 432 tests in 41 suites each; 0 failed, 0 skipped, 0 warnings. A and B ran in exact copies |
| Display at 125, 150 and 200 % | PASS, one test and one report each |
| Package paths for macOS and Linux, stand-in tools | PASS, 5 cases |
| Report checker self-test | PASS, 15 incomplete runs detected |
| Run without a display | FAILS, as intended |
| Lane A replay without network | PASS |
| Clean copy in a path with a space, lane C | PASS, same jar |
| Two clean builds per lane | Identical: A `7a96ed1c181a954a345f4048733b51bb67f617dc9222ed5e3388bd940a3d127c`, B `518a4513d6fee1401f78126b24324cdd96503f03d832548f07ed363512d3fa7c`, C `f6a3da0d3246fa7dc524864b8375e815872595c0adc8834b87e512841b9e9db3` |
| Dependencies | No drift, 356 and 206 entries; all match Maven Central; lane A/B jars all before the cutoff; advisory map current |
| Linux image: TLS, start, unpacked `.deb`, source launcher | PASS |
| `.deb` in a container: install, upgrade, failed upgrades, repair, removal, purge, reinstall; maintainer and MIT text | PASS. SHA-256 `8340b0f4f734d1629f2a06a0a5f92726cc105ba3487b8d898cf4b4577d93977a` |
| Shell and workflow lint | PASS |
| Secret scan | Two hits, both invented test values |

**Same program:** whole suite in IntelliJ IDEA, Eclipse and VS Code (433 each, including the 100 % scale test) and NetBeans (432) on Linux ([ide.md](ide.md)). After the first three runs one line of a test changed; after all of them the click helper and two documents. On a Windows JDK under Wine, 27 suites with 381 tests passed (emulation).
**From earlier candidates, inputs unchanged:** accessibility bus, PowerShell plan, Windows image steps under Wine.

## Not verified
Windows, macOS (including a real MSI and DMG), hosted checks, a real desktop installation, screen readers, real providers and devices. How to close each: [completion-plan.md](completion-plan.md).

## Next
An audit of the whole project, then an expansion in phases, each with its own approval. Miguel lifted the brief's limits on scope the same day. Open decisions: [b2-verification.md](b2-verification.md). Risks and debt: [risk.md](risk.md).
