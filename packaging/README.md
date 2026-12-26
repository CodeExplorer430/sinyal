# Packaging

| Platform | Script | Output | Status |
|---|---|---|---|
| Linux (x86_64; ARM with its own files, NOT VERIFIED) | `scripts/package-unix.sh [--installer]` | app image, `.deb` | On Ubuntu 24.04: image and unpacked `.deb` payload started twice from a path with spaces, with an empty PATH and every other JDK hidden; the loaded `libjvm` was the image's own; closed through its window; the saved theme came back (`scripts/smoke-package.sh`). TLS checked (`scripts/check-image-tls.sh`). The `.deb` was installed, upgraded, removed and purged in a throwaway container (`scripts/test-deb-container.sh`), **never on a real desktop** |
| macOS | `scripts/package-unix.sh [--installer]` | app image, `.dmg` | Written, **NOT VERIFIED** (no Mac). Only the image and installer paths are tested, with stand-ins for the tools (`scripts/test-package-paths.sh`). `jpackage` refuses versions that start with 0, so 0.1.0 becomes 1.1.0 in the bundle: **no DMG is made public before Sinyal 1.0.0** ([ADR 0016](../docs/adr/0016-macos-bundle-version.md)). Unsigned and not notarized: Gatekeeper will warn |
| Windows | `powershell -ExecutionPolicy Bypass -File scripts\package-windows.ps1 [-Installer]` | app image, `.msi` | Written, **NOT VERIFIED** (no Windows). Unsigned: SmartScreen will warn |

## You need first
Nothing was run on Windows or macOS.

| System | For the app image | Also for the installer |
|---|---|---|
| Linux | JDK 17.0.21 or later (`scripts/fetch-jdks.sh` on x64, otherwise `JAVA_HOME`), `unzip` | `dpkg` and `fakeroot` |
| macOS | JDK 17.0.21 or later for the Mac's own CPU, `JAVA_HOME` | Nothing more is known |
| Windows | JDK 17.0.21 or later, `JAVA_HOME`, PowerShell | WiX 3.x with its `bin` folder on PATH |

`verify.sh`, which should pass first, also needs Python 3.8 or later, and Git Bash on Windows.

## Before you give a package to anyone
`./scripts/check-runtime.sh` compares the JDK and JavaFX with the newest patches of their lines, at Adoptium and Maven Central. It answers "current", "older than …" or "could not ask". Go on only with two times "current": a package carries its own Java, so an old one stays old on the other person's computer. Then ask for advisories: `python3 -I scripts/advisory-map.py`.

## On hosted machines
The workflow `package` (by hand only, **never run yet: NOT VERIFIED**) builds the app image and installer on Linux, Windows and macOS, starts the image, checks its TLS, installs and removes the `.deb` in a container and the MSI silently. It uploads nothing; the macOS `.dmg` is deleted at once. On Windows and macOS `scripts/start-image.sh` does the start, because `smoke-package.sh` needs Linux.

## How it works
1. Maven builds the modular jar with the profile `maintained`. The scripts take the jar of the version in `pom.xml`, whatever else lies in `target/`. Profile, live capability and library versions are read back from the jar; `--skip-build` refuses a jar of another build or one older than the sources.
2. The four OpenJFX jars for the host platform, Gson, SLF4J and the two Logback jars are copied from the Maven repository (not downloaded again by the script).
3. `jlink` builds a trimmed runtime containing module `sinyal`, what it needs, and `jdk.crypto.ec`. That last one is a service provider jlink does not find by itself; without it the app could not reach servers with elliptic-curve certificates.
4. OpenJFX's native libraries live inside the Maven jars, and jlink does not copy them; the script unpacks them into the runtime's `lib` directory (`bin` on Windows). Without this step the app image would not start.
5. `jpackage` wraps runtime + icon into an app image, optionally an installer.

Build each package **on the target OS**, with a JDK 17 of that OS and CPU architecture (JavaFX natives are CPU-specific; macOS Intel and Apple Silicon need separate builds).

6. Sinyal's `LICENSE` and the license texts of OpenJFX, Gson, SLF4J and Logback (`packaging/legal/`) go into the runtime's `legal` folder, because the jars do not carry them.

## Icons
`scripts/make-icons.sh` renders `packaging/icons/` from the brand SVG (PNG 16-1024, ICO, ICNS). The committed output means builds do not need ImageMagick.

## Uninstall and your data
- App image: delete the folder. `.deb`: `sudo apt remove sinyal`.
- Your settings, templates and optional history live in the data folder (see README). **Uninstalling does not remove it**, so a reinstall keeps your data. Delete the folder yourself for a clean removal. Secrets are never written there.

## Names in the package
Vendor and maintainer are Miguel Harvey N. Velasco, with a public contact address in the `.deb`; security reports go the way `SECURITY.md` describes instead. The `.deb` carries the MIT text as its copyright file. Windows recognizes an upgrade by one fixed code in `scripts/package-windows.ps1`; **never change it**, and keep vendor and name too. The MSI shows the MIT license. Windows refuses a second MSI with the same version: remove the old snapshot first. A snapshot build gets the Debian version `0.1.0-0snapshot`, which sorts before a later `0.1.0-1`.

## Not provided
Code signing, notarization, auto-update, a universal executable jar, and any claim that the installers were tested on Windows or macOS. How to test them: [test-plan.md](test-plan.md).
