# Sinyal: a JavaFX SMS client

![The Compose page: an invented number, a short message, its length and parts, and what Sinyal can and cannot say about delivery](docs/images/compose.png)

Write one text message to one person and see exactly what would be sent, how long it is and how many parts it takes.
Sinyal starts in a simulator that sends nothing. It can also use your own SMS provider: Gammu, SMS Gateway for Android, Jasmin, Twilio or Vonage.
Templates and history stay on your computer, and Sinyal never says "delivered", because it cannot know that.

> **Not released yet.** No real message, account, phone or modem has ever been used with it: real sending is tested only against stand-ins and a Jasmin server without a phone network. **Real sending can cost money.** It is off at every start and asks before every message. Status of every requirement: [docs/spec.md](docs/spec.md).

## Run it
You need a JDK 17, version 17.0.21 or later, from [adoptium.net](https://adoptium.net/), and `JAVA_HOME` set to it. Older builds and other Java versions are refused. The first start loads the rest from the internet.

| System | Command, in the project folder |
|---|---|
| Linux | `./scripts/run-maintained.sh` |
| macOS | `./scripts/run-maintained.sh` |
| Windows, in PowerShell | `powershell -ExecutionPolicy Bypass -File scripts\run-maintained.ps1` |

- Linux: `unzip` and a desktop with GTK 3. On x64, `./scripts/fetch-jdks.sh` puts a JDK into the project folder, and `JAVA_HOME` is not needed.
- macOS: a JDK for the Mac's own CPU, then `export JAVA_HOME=$(/usr/libexec/java_home -v 17)`.
- **Tried on Ubuntu 24.04 x64 only.** Windows, macOS and Linux on ARM: written, NOT VERIFIED.

**Your data** (settings, templates, optional history) lives in your user data folder: `~/.local/share/sinyal` (Linux), `%APPDATA%\Sinyal` (Windows), `~/Library/Application Support/Sinyal` (macOS). For a throwaway trial, point it elsewhere: `./scripts/run-maintained.sh --data-dir /tmp/sinyal-trial` (PowerShell: `powershell -ExecutionPolicy Bypass -File scripts\run-maintained.ps1 -DataDir C:\sinyal-trial`), or set `XDG_DATA_HOME` on Linux.

## What it does
- **Compose** one message to one person, with live character and part counters, validation (Philippine and international numbers), template insertion and a status ladder that never claims delivery.
- **Templates**, **History** (this session only unless you opt in; a saved entry holds an internal id, time, provider name and type, masked number, number of parts, result and, if it is not confirmed, a fixed reason code), **Overview** (counts from your own local history), **Settings** (named provider profiles, appearance, privacy).
- **Six providers:** Local Simulator, Gammu SMSD, SMS Gateway for Android, Jasmin, Twilio, Vonage. See [docs/providers.md](docs/providers.md). Sinyal is not affiliated with any of them.
- Light, dark and classic themes; reduced-motion aware; keyboard operable.

## Safety
The simulator is the default. No real SMS, credentials or modem are used in development or tests. Live sending needs a deliberate enable, a destination on your session-only allowed list, and a confirmation for every send (the number is masked until you ask to see it); it turns off whenever you switch providers, edit the one in use, remove any, forget credentials or close Sinyal. Credentials travel only over https or to this computer. See [docs/risk.md](docs/risk.md). A security problem: [SECURITY.md](SECURITY.md).

## Build, test, package
```bash
./scripts/verify.sh --isolated                # build + tests, fails on any warning (versions: docs/baseline.md)
./scripts/package-unix.sh --installer         # app image and .deb (Linux) or .dmg (macOS)
```
The tests need Python 3.8 or later and, on Windows, Git Bash. The `python3` that Windows shows without an installation is only a pointer to its Store.

Without a display the JavaFX tests are skipped and `verify.sh` fails, because a skipped test is not a pass. `./scripts/xephyr-lane.sh` runs them in a nested X server. `./scripts/verify.sh --no-display` runs only the tests that need no display, for example on a server. That is a part of the checks: the run with a display is the one that counts.

A build without the Maven profile `maintained`, such as a plain IDE run, **can only simulate** ([docs/ide.md](docs/ide.md)). The scripts use that profile.

The `.deb` was checked on Ubuntu 24.04 x86_64 and installed only in a test container. The scripts for Windows and macOS packages are NOT VERIFIED. Details and limits: [packaging/README.md](packaging/README.md).

## Where it comes from
In January 2024 Miguel, a first-year BSIT student at UCC Main Campus, sketched a small JavaFX app for CCS 103 (Computer Programming 2): type a recipient, type a message, press send. This repository rebuilds that idea carefully, in 2026. It is a personal practice project, not a graded submission, a release from 2024, or an institutional product. How the build of January 2024 can still be reproduced: [ADR 0019](docs/adr/0019-one-current-toolchain.md).

Everything else, from the specification to the learning exercises: [docs/index.md](docs/index.md). To work on it: [CONTRIBUTING.md](CONTRIBUTING.md).

## License
[MIT](LICENSE), copyright 2026 Miguel Harvey N. Velasco ([@CodeExplorer430](https://github.com/CodeExplorer430)), who maintains Sinyal. The components of others keep their own licenses: [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).
