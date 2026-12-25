# ADR 0019: One current toolchain; the January 2024 lanes stay in the tag

Status: accepted by the owner on 2026-12-25. Replaces ADR 0006 and ADR 0007, and the parts of ADR 0011 about lanes A and B.

## Context
Three lanes had to pass every change: A and B with the versions of January 2024, C with current ones. The expansion needs libraries and features that did not exist by then. The old build tools also have known advisories that were left open on purpose.

## Decision
- The tag `classic-b2` is the last version with lanes A and B, their dependency list, the cutoff check and the isolated replay. Use it to reproduce January 2024: `git switch --detach classic-b2`.
- The main line has one set of versions, the former lane C, in the default part of `pom.xml`. The wrapper in the project root is the former `maintained/` wrapper (3.3.4, Maven 3.10.3, SHA-256 pinned).
- **The safe default stays (ADR 0014).** A build without a profile says `live=false`, `lane=simulation` and cannot send. The profile `maintained` changes these two values and adds the display-scale runs, nothing else.
- `javafx-maven-plugin` is gone. It was used only for `javafx:run` in the old lanes.
- The hosted job for the historical replay checks out the tag.

## Consequences
One suite instead of three. The code may use JavaFX 21. "Lane C" in older documents means this build. New versions are still never moved silently: date, checksum and license go into `baseline.md` first.
