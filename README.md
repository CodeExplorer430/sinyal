# Sinyal — JavaFX SMS Client

A cross-platform JavaFX SMS client with an offline simulator, switchable cloud and self-hosted gateways, templates and local history. Inspired by a January 2024 CCS 103 project idea.

> **Status: development snapshot, not released.** Everything runs locally and starts in the simulator. Six providers are implemented and tested only against local fixtures: **no real SMS, account, phone or modem has ever been used.** Live sending is NOT VERIFIED and is off at every start. Nothing here is production-ready. See `docs/spec.md` for each requirement's real status.

## The story in two lines
In January 2024 Miguel, a first-year BSIT student at UCC Main Campus, sketched a small JavaFX app for CCS 103 (Computer Programming 2): type a recipient, type a message, press send. This repository rebuilds that idea carefully, in 2026, first with the January 2024 toolchain (tag `classic-b2`), now with current versions. It is a personal practice project, not a graded submission, a release from 2024, or an institutional product.

## What it does
- **Compose** one message to one person, with live character and part counters, validation (Philippine and international numbers), template insertion and a status ladder that never claims delivery.
- **Templates**, **History** (this session only unless you opt in; a saved entry holds an internal id, time, provider name and type, masked number, number of parts and result), **Overview** (counts from your own local history), **Settings** (named provider profiles, appearance, privacy).
- **Six providers:** Local Simulator, Gammu SMSD, SMS Gateway for Android, Jasmin, Twilio, Vonage. See `docs/providers.md`.
- Light, dark and classic themes; reduced-motion aware; keyboard operable.

## Run it
The first start needs the internet. Maven comes with the project. **Older builds of JDK 17 and other Java versions are refused.**

| System | You need first |
|---|---|
| Linux x64 | `./scripts/fetch-jdks.sh` (puts a JDK 17 into `.tools/`), or your own JDK 17.0.21 or later in `JAVA_HOME`. `unzip`, and a desktop session with GTK 3 |
| Linux on ARM | JDK 17.0.21 or later for ARM, `JAVA_HOME` set to it; the rest as above |
| Windows | JDK 17.0.21 or later, `JAVA_HOME` set to it. PowerShell to run and package, Git Bash for `verify.sh` |
| macOS | JDK 17.0.21 or later for the Mac's own CPU, `export JAVA_HOME=$(/usr/libexec/java_home -v 17)` |
| All, for `verify.sh` | Python 3.8 or later. The `python3` that Windows shows without an installation is only a pointer to its Store |

JDK builds: [adoptium.net](https://adoptium.net/). **Nothing here has been run on Windows, macOS or ARM Linux.**

Linux and macOS:
```bash
./scripts/run-maintained.sh                   # run the app
./scripts/verify.sh --isolated                # build + tests, fails on any warning (versions: docs/baseline.md)
```

Windows, in PowerShell (`run-maintained.sh` does not work in Git Bash). A default Windows runs no script files, so the command allows this one:
```powershell
powershell -ExecutionPolicy Bypass -File scripts\run-maintained.ps1
```
The tests, in Git Bash: `./scripts/verify.sh --isolated`.

A build without the Maven profile `maintained`, such as a plain IDE run, **can only simulate** (`docs/ide.md`). The scripts use that profile. To reproduce January 2024: `git switch --detach classic-b2`.

Without a display the JavaFX tests are skipped and `verify.sh` fails, because a skipped test is not a pass. `./scripts/xephyr-lane.sh` runs them in a nested X server. `./scripts/verify.sh --no-display` runs only the tests that need no display, for example on a server. That is a part of the checks: the run with a display is the one that counts.

Your data (settings, templates, optional history) lives in your user data folder: `~/.local/share/sinyal` (Linux), `%APPDATA%\Sinyal` (Windows), `~/Library/Application Support/Sinyal` (macOS). For a throwaway trial, point it elsewhere: `./scripts/run-maintained.sh --data-dir /tmp/sinyal-trial` (PowerShell: `powershell -ExecutionPolicy Bypass -File scripts\run-maintained.ps1 -DataDir C:\sinyal-trial`), or set `XDG_DATA_HOME` on Linux.

## Packaging
`./scripts/package-unix.sh --installer` builds a self-contained app image and a `.deb` (checked on Ubuntu 24.04 x86_64; installed only in a test container). Windows and macOS scripts exist but are NOT VERIFIED. Details and limits: `packaging/README.md`.

## Where to read next
`docs/index.md` lists everything: spec, providers, privacy and recovery, IDE import, learning exercises, baseline, advisories, decisions.

## Safety
No real SMS, credentials or modem are used in development or tests. Live sending needs a deliberate enable, a destination on your session-only allowed list, and a confirmation for every send (the number is masked until you ask to see it); it turns off whenever you switch providers, edit the one in use, remove any, forget credentials or close Sinyal. Credentials travel only over https or to this computer. See `docs/risk.md`.

## License
[MIT](LICENSE), copyright 2026 Miguel Harvey N. Velasco ([@CodeExplorer430](https://github.com/CodeExplorer430)), who maintains Sinyal. The components of others keep their own licenses: `THIRD-PARTY-NOTICES.md`.
