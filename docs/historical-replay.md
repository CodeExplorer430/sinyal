# Historical replay (January 2024 toolchain)

Purpose: reproduce the build the way a January 2024 student would have, for learning. **Not** for real messages or secrets.

Lane A = JDK 17.0.10 + historical pins + the original wrapper (3.2.0) and Maven 3.9.6. It is deliberately not remediated (see `advisories.md`). `javafx:run` (javafx-maven-plugin 0.0.8) is used here only, as the 2024 student would have; lane C does not use it (ADR 0011).

**What it builds can only simulate** (ADR 0014): no HTTP or process transport, no credential lookup, live sending cannot be turned on, separate data folder `sinyal-replay`.

## Isolated run (Linux)
1. Once, connected: `./scripts/fetch-jdks.sh`, then `./scripts/verify.sh historical --isolated` to fill `.mvn/repository`.
2. `./scripts/dep-inventory.sh historical check` and `central`: the cache equals the committed list and Maven Central's checksums.
3. `./scripts/replay-isolated.sh`: copies the sources, JDK and cache to a throwaway folder and runs the whole historical verification there under `bwrap`, with no network interface but loopback, no home folder and a nested X server. The folder is deleted afterwards; the log stays in `.tools/logs/replay-isolated.log`.

Status: PASS on Ubuntu 24.04. Where `bwrap` or Xephyr is missing, use a virtual machine with networking disabled and run `./scripts/verify.sh historical --isolated --offline` in it.

What this does not reproduce: the original Windows 10 22H2 machine, its IDE, or its fonts.
