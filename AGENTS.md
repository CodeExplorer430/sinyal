# AGENTS.md — Sinyal

Personal, educational JavaFX SMS client. Java 17, OpenJFX 17.0.10 (historical) or 21 (maintained profile), FXML, JavaFX CSS, Maven. Package `io.github.codeexplorer430.sinyal`, module `sinyal`.
Owner and reviewer: Miguel. Start at `docs/index.md`.

## Commands
- `./scripts/fetch-jdks.sh` — local JDK 17 lanes in `.tools/` (git-ignored, nothing global).
- `./scripts/verify.sh historical|patched|maintained [--isolated] [--offline]` — `clean verify`, fails on any warning and on any missing, failed or skipped test report (`scripts/check-reports.py`). `maintained` = patched JDK + newer pins (`-Pmaintained`, post-cutoff, own repo `.mvn/repository-c`) + its own Maven 3.10.3 wrapper.
- `./scripts/xephyr-lane.sh <lane> [...]` — same, inside a nested X server (virtual display; Xvfb is not installed on this machine, CI uses it). Display tests never run on the real desktop. `./scripts/nested-test.sh test -Dtest=X` for one test.
- `./scripts/run-maintained.sh` (PowerShell: `.\scripts\run-maintained.ps1`) — run the app on lane C with a direct `java --module-path … --module sinyal/…` launcher (no `javafx:run`); `--data-dir DIR` for another data folder. `./mvnw javafx:run` is for historical replay only (lanes A/B, Maven 3.9.6).
- Lanes: A/B use `./mvnw` (Maven 3.9.6, historical pins). C uses `maintained/mvnw` (Maven 3.10.3, SHA-256-pinned) via the scripts; `scripts/lane.sh` refuses a mismatched wrapper, profile or JDK.
- `./scripts/dep-inventory.sh historical|maintained check|central`, `python3 -I scripts/cutoff-check.py historical|maintained`, `python3 -I scripts/advisory-map.py [--write]` — drift, checksums, cutoff dates, advisories (register: `docs/advisories.md`).
- `./scripts/replay-isolated.sh` — historical lane without network, in a throwaway copy.
- `./scripts/package-unix.sh [--installer]` (lane C by default), `./scripts/check-image-tls.sh`, `./scripts/smoke-package.sh [--deb FILE]` — jlink/jpackage image, its TLS, and a smoke test (Linux verified; others in `packaging/README.md`). `./scripts/test-deb-container.sh` installs, upgrades and removes the `.deb` in a throwaway Docker container; never install it on this machine. `./scripts/test-package-paths.sh` (also run by `verify.sh`) checks the macOS and Linux image paths with stand-in tools.
- `./scripts/make-icons.sh` — regenerate PNG/ICO/ICNS from the SVG master.
- `./scripts/manifest.sh` — source hash manifest for handoffs.

## Rules
- Never send a real SMS, use real credentials, or open a modem/SIM. Tests use the simulator, loopback fixtures and injected doubles (`NoNetworkTest` is a proxy tripwire: do not weaken it).
- Live sending is fail-closed: disarmed at start, never saved, disarmed on any change to the provider in use (list in `docs/spec.md`), confirmed per send. Do not add a path around `SendService`.
- Only the `maintained` profile may set `sinyal.live=true` (ADR 0014). Never add a runtime switch for it.
- Outcomes: UNAVAILABLE = certain that nothing was submitted, REJECTED = documented refusal, otherwise UNKNOWN (ADR 0015).
- Plain http is for loopback only, checked before any credential is read (ADR 0013).
- JavaFX 17 logs a ClassCastException for looked-up lengths in corner radii (`-fx-background-radius: -token`): use literals. CSS warnings fail `verify.sh`.
- No commit, push, PR, release or global machine change without Miguel's separate say-so.
- Baseline cutoff 2024-01-26 (Asia/Manila, inclusive). Do not move a dependency pin silently; record dates and checksums in `docs/baseline.md` first.
- The original brief, the visual preview and the engineering framework files are private references kept outside the repository. Never copy them in or publish them; the repo's own docs (`docs/spec.md`, ADRs) are the durable sources.
- Warnings are defects: `-Xlint:all -Werror`, and `verify.sh` fails on any log warning. No blanket suppression.
- First-party files stay under 500 physical lines unless a reason is written down.
- Secrets are never stored, logged or serialized. Redact URLs, recipients and message text everywhere.
- Spec first: change `docs/spec.md`, then tests, then code. Status words: PASS / FAIL / BLOCKED / NOT VERIFIED / N/A.
