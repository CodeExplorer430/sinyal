# Working on Sinyal

This is a personal learning project. Issues and suggestions are welcome; larger changes are best discussed first.

1. **Set up.** What each system needs: [README.md](README.md), "Run it". IDE notes: [docs/ide.md](docs/ide.md).
2. **Change in this order:** `docs/spec.md`, then tests, then code. The rules that must not be weakened are in [AGENTS.md](AGENTS.md) and hold for people too.
3. **Check:** `./scripts/verify.sh --isolated`. It fails on any warning, and on any missing, failed or skipped test. Linux needs a desktop session or `./scripts/xephyr-lane.sh`. A test class that opens the JavaFX toolkit carries `@Tag("display")`; `verify.sh --no-display` runs the others alone and does not replace the full run.
4. **Never** use a real credential, number, provider account, phone or modem in tests, issues or commits.

Dependency versions do not move on their own: version, date, checksum and license go into [docs/baseline.md](docs/baseline.md) first. Dependabot proposes updates of the workflow actions only, once a month.

**Which lines do the tests reach?** `./scripts/coverage.sh` (Linux) writes a report to `target/coverage/`. It is there to find gaps; there is no limit to pass.

**The picture in the README** is `state-compose-typed-light.png` of `StatesScreenshotTest`. When Compose changes: `./scripts/nested-test.sh test -Dtest=StatesScreenshotTest`, then copy that file from `target/screenshots/` to `docs/images/compose.png`.

## Hosted checks
`.github/workflows/verify.yml` (all tests) and `package.yml` (build, start, install and remove the packages; nothing is published) start by hand only (*Actions*, the name, *Run workflow*), because they have never run. GitHub offers that button once the files are on the default branch. A failed `verify` keeps its reports for seven days; they hold invented data only.

`package` stays hand-started for good. The steps below are about `verify`.

To turn on automatic checks after **every** job of one hand-started run has passed:

1. Record the run (date, commit, result per system) in `docs/b2-verification.md`.
2. In a separate commit, replace the `on:` block with:
   ```yaml
   on:
     push:
       branches: [main]
     pull_request:
     workflow_dispatch:
   ```
3. Change nothing else: read-only permissions, pinned actions and `persist-credentials: false` stay. Do not use `pull_request_target`.
4. Only when a pull request has shown the checks working, make them required for `main`.
