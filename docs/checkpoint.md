# Checkpoint: optional round, 2026-12-26

**Where the work stands:** Gate B2 was accepted on 2026-12-24 (tag `classic-b2`). The repair round after the audit is approved ([repair-approval.md](decisions/repair-approval.md)) and is `main` on this computer. The optional round is built on the local branch `optional-round`: the remaining optional items of the audit and two changes Miguel asked for. **It waits for Miguel's review. Nothing is pushed or published, and no hosted check has run.**

## What changed
Every item with its status and tests: [spec.md](spec.md), "Optional round". The two that Miguel asked for:
- A send that nobody can confirm is called "Not confirmed" and says why and where to look. Closing during a send can wait for the answer ([ADR 0023](adr/0023-not-confirmed.md)).
- "Test connection" works for Jasmin, and was tried against a real Jasmin server in a container ([ADR 0021](adr/0021-connection-test.md)).

Found and fixed on the way: the link "Allowed destinations" on Compose could end in an error instead of at the field.

## Results on this branch
| Check | Result |
|---|---|
| Full check, virtual display | PASS, 902 tests plus the display scales 125, 150 and 200 %; 0 failed, 0 skipped, 0 warnings |
| The suites that need no display, without one, repository freshly loaded from Maven Central | PASS, 605 tests |
| 38 deliberate faults in the rules for live sending, closing, trust and outcomes, one at a time | All noticed |
| The audit's 24 tests of the wanted behaviour | 22 pass; the other 2 only measure: 500 KB pasted in 0.4 s (was 4.5 s), 1000 old entries in 0.4 s (was 9.1 s) |
| Three clean builds, one in a path with a space | Identical: `f0140e71ace458769bf66e24b76429ee3c38648ef14fde1bacff1576e0ed1dff` |
| Dependencies | No drift, 225 entries; all match Maven Central; no known advisory in the build tools or the 8 shipped jars; JDK and JavaFX are the newest patches |
| Linux image: TLS, two starts, error log private and empty; source launcher from a path with a space | PASS |
| `.deb` in a container: install, upgrade, removal, purge, reinstall | PASS. SHA-256 `62dfd61c04dfcf58ec01c16bc24340e135a46d9a3a9886ed4181225e56a7f5b4` |
| Connection test and sending against Jasmin 0.11.0 in containers, without a route to any phone network | PASS, 14 checks |
| Secret scan | Two hits, both invented test values, as at B2 |
| Workflow lint | One complaint: the local `actionlint` does not know the runner `macos-26` yet |

## Not verified
Windows, macOS, Linux on ARM, hosted checks, the GitHub forms, a real desktop installation, a real window manager with several screens, screen readers, a real spreadsheet program, real providers and devices except Jasmin up to its own queue. How to close each: [completion-plan.md](completion-plan.md).

## Known limits
- If the process is killed during a live send, nothing about it is kept. The saved queue of phase 2 answers that.
- With 500 KB of text on Compose each change takes about half a second or more in JavaFX itself.
- The export to CSV runs on the interface thread; a slow network folder would stop the window for a moment.
- Risks and debt: [risk.md](risk.md).

## Next
1. GitHub refuses the push because an invented test value looks like a Twilio account. Miguel allows it on GitHub or has it changed; then `main`, the tag and the branches can go up.
2. Miguel reviews this round.
3. Phase 1 of the [roadmap](roadmap.md), with its own plan and approval.
