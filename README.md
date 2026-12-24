# Sinyal — JavaFX SMS Client

A cross-platform JavaFX SMS client with an offline simulator, switchable cloud and self-hosted gateways, templates and local history. Inspired by a January 2024 CCS 103 project idea.

> **Status: development snapshot, not released.** Everything runs locally and starts in the simulator. An independent audit's 24 findings are answered in `docs/spec.md`. Six providers are implemented and tested only against local fixtures: **no real SMS, account, phone or modem has ever been used.** Live sending is NOT VERIFIED and is off at every start. Nothing here is production-ready. See `docs/spec.md` for each requirement's real status.

## The story in two lines
In January 2024 Miguel, a first-year BSIT student at UCC Main Campus, sketched a small JavaFX app for CCS 103 (Computer Programming 2): type a recipient, type a message, press send. This repository rebuilds that idea carefully, in 2026, with the January 2024 toolchain as its baseline. It is a personal practice project, not a graded submission, a release from 2024, or an institutional product.

## What it does
- **Compose** one message to one person, with live character and part counters, validation (Philippine and international numbers), template insertion and a status ladder that never claims delivery.
- **Templates**, **History** (this session only unless you opt in; only masked numbers and results are ever stored), **Overview** (counts from your own local history), **Settings** (named provider profiles, appearance, privacy).
- **Six providers:** Local Simulator, Gammu SMSD, SMS Gateway for Android, Jasmin, Twilio, Vonage. See `docs/providers.md`.
- Light, dark and classic themes; reduced-motion aware; keyboard operable.

## Run it
You need a JDK 17 and an internet connection the first time.

```bash
./scripts/fetch-jdks.sh                       # optional: project-local JDK 17 in .tools/ (Linux x64)
./scripts/run-maintained.sh                    # run the app (maintained lane C; PowerShell: .\scripts\run-maintained.ps1)
./scripts/verify.sh maintained --isolated     # build + tests, fails on any warning (JavaFX 21, Maven 3.10.3, see docs/baseline.md)
./scripts/verify.sh patched --isolated        # the same suite on the historical pins (JavaFX 17.0.10, Maven 3.9.6)
```

Lane C (`maintained`) is the everyday workflow. It has its own Maven wrapper in `maintained/` and launches the app with a plain `java --module-path … --module sinyal/…` command. The historical lanes (A, B) keep Maven 3.9.6 and `./mvnw javafx:run` for replay only, and what they build **can only simulate**: see `docs/historical-replay.md`.

Linux needs a desktop session (GTK 3). Without a display the JavaFX tests are skipped and `verify.sh` fails, because a skipped test is not a pass. `./scripts/xephyr-lane.sh patched` runs them in a nested X server.

Your data (settings, templates, optional history) lives in your user data folder: `~/.local/share/sinyal` (Linux), `%APPDATA%\Sinyal` (Windows), `~/Library/Application Support/Sinyal` (macOS). For a throwaway trial, point it elsewhere: `./scripts/run-maintained.sh --data-dir /tmp/sinyal-trial` (PowerShell: `-DataDir`), or set `XDG_DATA_HOME` on Linux.

## Packaging
`./scripts/package-unix.sh --installer` builds a self-contained app image and a `.deb` from the maintained lane (checked on Ubuntu 24.04 x86_64; installed only in a test container). Windows and macOS scripts exist but are NOT VERIFIED. Details and limits: `packaging/README.md`.

## Where to read next
`docs/index.md` lists everything: spec, providers, privacy and recovery, IDE import, learning exercises, baseline, advisories, decisions.

## Safety
No real SMS, credentials or modem are used in development or tests. Live sending needs a deliberate enable, a destination on your session-only allowed list, and a confirmation for every send (the number is masked until you ask to see it); it turns off whenever you switch, edit or remove a provider, forget credentials or close Sinyal. Credentials travel only over https or to this computer. See `docs/risk.md`.

## License
[MIT](LICENSE), copyright 2026 Miguel Harvey N. Velasco ([@CodeExplorer430](https://github.com/CodeExplorer430)), who maintains Sinyal. The components of others keep their own licenses: `THIRD-PARTY-NOTICES.md`.
