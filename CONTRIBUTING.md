# Working on Sinyal

This is a personal learning project. Issues and suggestions are welcome; larger changes are best discussed first.

1. **Set up.** JDK 17.0.21 or later. On Linux x64 `./scripts/fetch-jdks.sh` puts one into the project folder. IDE notes: [docs/ide.md](docs/ide.md).
2. **Change in this order:** `docs/spec.md`, then tests, then code. The rules that must not be weakened are in [AGENTS.md](AGENTS.md) and hold for people too.
3. **Check:** `./scripts/verify.sh maintained --isolated`. It fails on any warning, and on any missing, failed or skipped test. Linux needs a desktop session or `./scripts/xephyr-lane.sh maintained`.
4. **Never** use a real credential, number, provider account, phone or modem in tests, issues or commits.

Dependency versions do not move on their own: the default build reproduces January 2024 and stays as it is. See [docs/baseline.md](docs/baseline.md).

## Hosted checks
`.github/workflows/verify.yml` starts by hand only (*Actions, verify, Run workflow*), because it has never run. GitHub offers that button once the file is on the default branch.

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
