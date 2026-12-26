# What is still open, and how it would be closed

Nothing on this page has been done unless it says so. Each part needs its own go-ahead from the owner. Status words as in [spec.md](spec.md). An emulator, a container or reading a script closes nothing here.

## 1. Real systems (R9)
Steps for every row: [packaging/test-plan.md](../packaging/test-plan.md). A row passes only with the system version, CPU, commit, package SHA-256 and the result of each step.

| System | Needs | Must show, besides the common steps | Status |
|---|---|---|---|
| Ubuntu 24.04, GNOME on Wayland and on X11 | A real session, a throwaway account | Menu entry, restart, Orca on Compose, the provider form and the live question | NOT VERIFIED |
| Windows 11 x64 | A real or virtual machine, JDK 17, WiX 3.x | the test suite (command in `verify.yml`); owner and ACL checks of Gammu trust on NTFS, with an account name that has a space or an accent; MSI install, upgrade, failed upgrade, removal; 100 to 200 % scaling; Narrator and NVDA | NOT VERIFIED |
| Windows 10 22H2 | The same | The same; it is the historical reference and out of general support | NOT VERIFIED |
| macOS, Apple Silicon | A Mac with an ARM JDK 17 | App image, private DMG, VoiceOver; the bundle says 1.1.0 (ADR 0016) | NOT VERIFIED |
| macOS, Intel | An Intel Mac, not Rosetta | The same, built there | NOT VERIFIED |

## 2. Real accounts and devices (R10)
Steps: [uat-plan.md](uat-plan.md). Common conditions: the owner's own account, one consenting recipient, a price limit written down first, the maintained build, a fresh data folder. **API acceptance, parts and delivery are three separate results.**

| Provider | Needs | Open question it answers | Status |
|---|---|---|---|
| Simulator | Nothing | None; stays offline | PASS |
| SMS Gateway for Android | A phone, app 1.39.0 or later | Does the chosen SIM send; what does an absent SIM do; local, private and cloud mode one by one | NOT VERIFIED |
| Gammu SMSD | A modem or phone, SIM, `gammu-smsd` | Exit codes and texts of the real version and locale; what lies in the outbox after a failure | NOT VERIFIED |
| Jasmin | A test server with a simulated SMSC | What happens after Jasmin's own queue | Up to the queue: PASS with a real Jasmin 0.11.0 (`scripts/test-jasmin-container.sh`: sign-in, tags, priority, Unicode, 412 without a route). Beyond it: NOT VERIFIED |
| Twilio, first | Its test credentials, sender `+15005550006`; sends nothing, costs nothing | Does Twilio take Sinyal's request; are its refusals shown as rejected | NOT VERIFIED |
| Twilio, delivery | A paid account and a registered sender. A trial account does not work: only Twilio's own texts, and the Philippines is not listed | Accepted against delivered, parts billed against the estimate | NOT VERIFIED |
| Vonage | An account; its limits before the first payment were not checked | A reply for several parts where one fails | NOT VERIFIED |

Moving Android from `/message` to `/messages` was done in the repair round ([spec.md](spec.md), PROV-07).

## 3. Native packages (R11)
Decided: **no public DMG before Sinyal 1.0.0** (ADR 0016). The version is not raised for the sake of a package.

Before any binary is given to others:
1. Section 1 passes for that system.
2. Decide on signing: Windows certificate, Apple Developer membership and notarization. Both cost money; without them the systems warn.
3. Fix the names for good: the installers and menus show them. Windows recognizes an upgrade by the fixed code in `package-windows.ps1`, which must never change.
4. Remove private test packages first, and show that settings survive upgrade, failure and removal.
5. Publish SHA-256 sums and the license texts with the files.

## 4. Dependencies (R12)
Done on 2026-12-26: no build library with a known advisory is left ([advisories.md](advisories.md)). Next review before **2027-01-23** or before a release, whichever comes first. For every later change of a version:

1. The owner decides. Each one is a separate change, dates and checksums in `baseline.md` first.
2. In a throwaway copy: resolve into an empty repository, compare the full list, run `advisory-map.py`, the whole suite and two clean builds.
3. Way back: the previous `pom.xml` and inventory, in the history of the repository.

The scan covers neither the JDK nor the native libraries inside the JavaFX jars. For those, `scripts/check-runtime.sh` compares both with the newest patch; run it before each package that is given away.

## 5. Publication (R13)
In this order; each step waits for the one before.
1. Owner: read the public contact address in `package-unix.sh`, the MIT text and the notices once more.
2. Owner: switch on private vulnerability reporting at GitHub, or name another private way in `SECURITY.md`. It relies on that switch today.
3. Compare the commits with a fresh checkout: line endings, executable flags, `scripts/manifest.sh` (needs GNU tools).
4. The first local commit exists (tag `classic-b2`, 2026-12-24). The push is a separate decision. The repository is public, so the push publishes everything at once.
5. One hosted run by hand from the default branch, on all three systems. Record it in [b2-verification.md](b2-verification.md). Then the workflow `package` by hand: it builds, starts, installs and removes the packages on throwaway machines. It closes no row of section 1, which asks for a person at a real desktop.
6. Automatic checks only after that run passed (`CONTRIBUTING.md`).
7. With the first binary: a component list made from the real image, including JDK, JavaFX natives and licenses.
