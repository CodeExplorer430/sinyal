# Installation test plan

For a person with the real system. Use a throwaway machine, virtual machine or user account, **stay in simulation** and enter no credentials. Record system version, CPU, commit, package SHA-256 and the result of every step (PASS, FAIL, BLOCKED). A result in an emulator, a container or by reading a script does not count for this plan.

## Before you start
Nothing in this plan has been run on Windows or macOS.

| System | Install first | Then build there |
|---|---|---|
| Ubuntu | JDK 17.0.21 or later (`./scripts/fetch-jdks.sh` on x64), `fakeroot`, Python 3.8 or later | `./scripts/verify.sh --isolated`, `./scripts/package-unix.sh --installer` |
| macOS | JDK 17.0.21 or later for its CPU, `JAVA_HOME`, Python 3.8 or later | the same |
| Windows | JDK 17.0.21 or later, `JAVA_HOME`, Git for Windows, Python 3.8 or later, WiX 3.x with its `bin` folder on PATH | Git Bash: `./scripts/verify.sh --isolated`. PowerShell: `powershell -ExecutionPolicy Bypass -File scripts\package-windows.ps1 -Installer` |

1. Build on the system you test, as in the table.
2. Make a second package with a higher version for the upgrade step: change `<version>` in a **copy** of the project, for example to `0.2.0-SNAPSHOT`.
3. For the failure step, know how to interrupt the installer (cancel it, or fill the disk of a virtual machine).

## Steps, the same everywhere
| # | Do | Expect |
|---|---|---|
| 1 | Verify the package's SHA-256, then install | Finishes; name, version and icon are right |
| 2 | Start from the menu, without any Java installed | Window opens in simulation; no terminal window; no network connection |
| 3 | Choose the dark theme, add a template, simulate one SMS, close, start again | Theme and template are there |
| 4 | Install the higher version over it, start | One entry in the menu and in the list of programs; theme and template still there |
| 5 | Start another upgrade and make it fail | The previous version still starts; settings untouched; a new attempt works |
| 6 | Uninstall | Program folder, menu entry and shortcut are gone; the data folder (see README) **remains** |
| 7 | Install again | Theme and template are back |
| 8 | Look at the window at 100, 150 and 200 % scaling, and use Compose with the keyboard only | No cut text; every control reachable, focus visible |
| 9 | Screen reader (below): Compose, the provider form, the live confirmation | Every control says its name and state; the confirmation is read before a button is pressed |

## Per system
| System | Also check |
|---|---|
| **Ubuntu 24.04** (`sudo apt install ./sinyal_….deb`) | Steps 1 to 7 pass in a container (`scripts/test-deb-container.sh`); a real GNOME session on Wayland and one on X11 are missing. Menu entry and icon show without a new login; `sudo apt purge sinyal` keeps the data. Screen reader: in the tested setup no child control was exposed, only the window title, so expect step 9 to fail and record what Orca says |
| **Windows 10 Pro 22H2, Windows 11** (MSI) | SmartScreen warns, because the package is unsigned. Does it ask for administrator rights? Account names with a space or an accent. The data folder is `%APPDATA%\Sinyal`. Uninstall through Settings, Apps. A second MSI with the same version is refused. Gammu trust: a config you created is accepted, one owned by another user is refused. Screen readers: Narrator and NVDA. Windows 10 has been out of support since October 2025, except with extended updates |
| **macOS, Apple Silicon and Intel, each on its own** (DMG) | Gatekeeper blocks an unsigned app: System Settings, Privacy and Security, Open Anyway. The bundle says version 1.1.0 (private tests only, ADR 0016). Drag to Applications, start from there. Data folder `~/Library/Application Support/Sinyal`. An Intel build must not be tested through Rosetta and called Apple Silicon. Screen reader: VoiceOver |

After the test, delete the machine or account, or remove the package and the data folder. Put the results into `docs/b2-verification.md`; only then may a NOT VERIFIED become PASS.
