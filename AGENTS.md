# AGENTS.md — Sinyal

Personal, educational JavaFX SMS client. Java 17, OpenJFX 21, FXML, JavaFX CSS, Maven. Package `io.github.codeexplorer430.sinyal`, module `sinyal`.
Owner and reviewer: Miguel. Start at `docs/index.md`.

## Commands
- `./scripts/fetch-jdks.sh` — local JDK 17 in `.tools/` (git-ignored, nothing global).
- `./scripts/verify.sh [--isolated] [--offline] [--no-display]` — `clean verify` with `-Pmaintained` and the pinned Maven 3.10.3 wrapper, fails on any warning and on any missing, failed or skipped test report (`scripts/check-reports.py`). Own repository: `.mvn/repository-c`. `--no-display` leaves out the suites tagged `@Tag("display")` (every suite that opens a window needs that tag) and does not replace the full run.
- `./scripts/xephyr-lane.sh [...]` — same, inside a nested X server (virtual display; Xvfb is not installed on this machine, CI uses it). Display tests never run on the real desktop. `./scripts/nested-test.sh test -Dtest=X` for one test. Start parallel runs at least a second apart, or they pick the same display.
- `./scripts/run-maintained.sh` (Windows: `powershell -ExecutionPolicy Bypass -File scripts\run-maintained.ps1`) — run the app with a direct `java --module-path … --module sinyal/…` launcher; `--data-dir DIR` for another data folder.
- `scripts/lane.sh` refuses another wrapper, profile or JDK. The January 2024 lanes A and B exist only in the tag `classic-b2` (ADR 0019).
- `./scripts/dep-inventory.sh check|central`, `python3 -I scripts/advisory-map.py [--write]` — drift, checksums, advisories (register: `docs/advisories.md`).
- `./scripts/package-unix.sh [--installer]`, `./scripts/check-image-tls.sh`, `./scripts/smoke-package.sh [--deb FILE]` — jlink/jpackage image, its TLS, and a smoke test (Linux verified; others in `packaging/README.md`). `./scripts/test-deb-container.sh` installs, upgrades and removes the `.deb` in a throwaway Docker container; never install it on this machine. `./scripts/test-jasmin-container.sh` runs the connection test and the Jasmin adapter against a real Jasmin in containers; nothing can leave its queue. `./scripts/test-package-paths.sh` and `./scripts/test-python-choice.sh` (also run by `verify.sh`) check the macOS and Linux image paths, the jar choice and the choice of Python with stand-in tools.
- `./scripts/check-runtime.sh` — before a release: compares the JDK and JavaFX with the newest patches (needs a network); `./scripts/test-check-runtime.sh` tests it with stand-ins. `./scripts/coverage.sh` — coverage on request, not part of `verify.sh`. `./scripts/start-image.sh` starts the packaged image.
- `./scripts/make-icons.sh` — regenerate PNG/ICO/ICNS from the SVG master.
- `./scripts/manifest.sh` — source hash manifest for handoffs.

## Rules
- Never send a real SMS, use real credentials, or open a modem/SIM. Tests use the simulator, loopback fixtures and injected doubles (`NoNetworkTest` is a proxy tripwire: do not weaken it).
- Live sending is fail-closed: disarmed at start, never saved, disarmed on any change to the provider in use (list in `docs/spec.md`), confirmed per send. Do not add a path around `SendService`. Requests that only test a connection live in `ConnectionTest` and run through `SendService` too (ADR 0021).
- Only the `maintained` profile may set `sinyal.live=true` (ADR 0014). Never add a runtime switch for it.
- Outcomes: UNAVAILABLE = certain that nothing was submitted, REJECTED = documented refusal, otherwise UNKNOWN (ADR 0015).
- Plain http is for loopback only, checked before any credential is read (ADR 0013).
- JavaFX 17 logs a ClassCastException for looked-up lengths in corner radii (`-fx-background-radius: -token`): use literals. CSS warnings fail `verify.sh`.
- No commit, push, PR, release or global machine change without Miguel's separate say-so.
- Do not move or add a dependency silently; record version, date, checksum and license in `docs/baseline.md` first.
- The original brief, the visual preview and the engineering framework files are private references kept outside the repository. Never copy them in or publish them; the repo's own docs (`docs/spec.md`, ADRs) are the durable sources.
- Warnings are defects: `-Xlint:all -Werror`, and `verify.sh` fails on any log warning. No blanket suppression.
- First-party files stay under 500 physical lines unless a reason is written down.
- Only `ErrorLog` may use a logger: class names and places in the program, never an exception's message (ADR 0022).
- Secrets are never stored, logged or serialized. Redact URLs, recipients and message text everywhere.
- Spec first: change `docs/spec.md`, then tests, then code. Status words: PASS / FAIL / BLOCKED / NOT VERIFIED / N/A.
