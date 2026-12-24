# Gate B0 decision record

**Decision (2026-12-23, Miguel):** Gate B0 foundation approved with tracked limitations for manifest
`84eaaca2f4c512b19e38155aa773023b9152d4b5656cb733f70a0fed82f9db90` (all non-ignored files except
`docs/checkpoint.md`; computed by `git ls-files --cached --others --exclude-standard`, sorted, `sha256sum`).
Conditional on local revalidation of that exact candidate before any change.

## Revalidation (before the first B1 edit)
| Check | Result |
|---|---|
| Working tree | branch `main`, unborn, 81 files untracked/unstaged, nothing staged |
| Manifest excluding checkpoint | `84eaaca2…db90` — **identical** to the approved value |
| `verify.sh historical --isolated --offline` | PASS, 87 tests, 0 skipped, no log warnings |
| `verify.sh patched --isolated --offline` | PASS, 87 tests, 0 skipped, no log warnings |
| No-display run | NOT CLEAN as designed (14 display tests skipped, reported as warnings) |

Approved limitations carried forward: see `docs/checkpoint.md` (NOT VERIFIED list) and `docs/spec.md`.

## Authority granted
Local development only. Not authorized: commit, push, PR, release, real SMS, real credentials, modem/SIM access,
global machine changes, publication of private references.

## After this record
`scripts/manifest.sh` was rewritten to print the excluding-checkpoint identity itself. That edit (and everything
after it) makes the tree differ from the approved candidate by design; B0 evidence is historical, not evidence for B1.
