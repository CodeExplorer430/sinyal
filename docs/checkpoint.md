# Checkpoint: repair round after the audit of the whole project, 2026-12-26

**Where the work stands:** Gate B2 was accepted on 2026-12-24 (tag `classic-b2`). The audit of 2026-12-25 found 50 necessary items. This round fixes 48 of them and seven small optional ones, on the local branch `repair-round`. The other two are Miguel's: the public commit address (decided: yes) and private vulnerability reporting, a switch on GitHub. **It waits for Miguel's review. Nothing is pushed or published, and no hosted check has run.**

## What changed
Every item with its status and tests: [spec.md](spec.md), "Repair round". New decisions: [ADR 0019](adr/0019-one-current-toolchain.md) (accepted) and, for Miguel to confirm, [ADR 0020](adr/0020-quitting-during-a-live-send.md) (quitting during a live send), [ADR 0021](adr/0021-connection-test.md) (connection test for Twilio and Vonage only), [ADR 0022](adr/0022-error-log.md) (error log, SLF4J and Logback).

## Results on this branch
| Check | Result |
|---|---|
| Full check, virtual display, repository freshly loaded from Maven Central | PASS, 639 tests in 59 suites plus the display scales 125, 150 and 200 %; 0 failed, 0 skipped, 0 warnings |
| The suites that need no display, without one | PASS, 421 tests |
| 32 deliberate faults in the rules for live sending, trust and outcomes, one at a time | All noticed |
| The audit's 24 tests of the wanted behaviour | 18 pass. The other 6 belong to optional items that are not part of this round: CODE-09, 13, 15, 16, 18 and UI-11 |
| Three clean builds, one in a path with a space | Identical: `5c089dacbaf5cc984dc3a177c25f1efc7b6567b07a2ac76204b903f53de32893` |
| Dependencies | No drift, 218 entries; all match Maven Central; none of the 8 shipped jars has a known advisory |
| Linux image: TLS, two starts, error log private and empty; source launcher | PASS |
| `.deb` in a container: install, upgrade, removal, purge, reinstall | PASS. SHA-256 `37a4104503764c20d3f9d312f02b9fbf2d4ef5537a74f6abc2989e208cfee1c9` |
| Secret scan | Two hits, both invented test values, as at B2 |
| Workflow lint | One complaint: the local `actionlint` does not know the runner `macos-26` yet |

Faults, builds, package and container ran on the same program code as the full check; only tests, one script and documents changed in between.

## Not verified
Windows, macOS, hosted checks, a real desktop installation, screen readers, real providers and devices. How to close each: [completion-plan.md](completion-plan.md).

## Known limits
- An unsent text on Compose is not saved, and closing does not ask about it.
- The optional items of the audit stay open; the next phases are in [roadmap.md](roadmap.md). Risks and debt: [risk.md](risk.md).

## Next
Miguel reviews this round. A push needs a separate word. After it: turn on private vulnerability reporting on GitHub and look at the first hosted run. Then phase 1 of the [roadmap](roadmap.md), with its own approval.
