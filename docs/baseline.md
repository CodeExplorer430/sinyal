# Versions and where they come from

The application, its tests and its build use the versions below. They are pinned in `pom.xml` and `.mvn/wrapper/`, and nothing moves or is added without an entry here first: version, date, checksum, license. The January 2024 versions (JDK 17.0.10, OpenJFX 17.0.10, Maven 3.9.6) and their evidence are in the tag `classic-b2` ([ADR 0019](adr/0019-one-current-toolchain.md)).

## 1. Application and build

| Item | Pin | Date | Evidence |
|---|---|---|---|
| Language level | `--release 17` | | `pom.xml` |
| JDK | Temurin 17.0.21.1+2 in `.tools/`; elsewhere any 17.0.21 or later | 2026-11-17 | SHA-256 `0b0ac5ea…f7b4`, checked by `fetch-jdks.sh` |
| OpenJFX | 21.0.13.1 (`javafx-controls`, `javafx-fxml`, and the graphics and base modules they need) | 2026-11-17 | inventory |
| Gson | 2.15.0 (strict JSON for settings, templates, history; ADR 0003) | | inventory |
| SLF4J | 2.0.20 (`slf4j-api`, MIT; the interface of the error log, ADR 0022) | 2026-09-22 | SHA-256 `7e1446499b359675d8aabe6af2de86b85e72ae8a2a932c0b40d0e5ba57097439`; SHA-1 equal to Maven Central; no OSV entry on 2026-12-25 |
| Logback | 1.6.10 (`logback-classic`, `logback-core`, EPL 2.0 or LGPL 2.1, used unmodified; writes and rotates the error log) | 2026-12-17 | SHA-256 `52ea65abeb5bdab25bb73cc61c23d3feb43ea07dfc5e4624cfb5b5d1a35cbd97` and `9660e4e3d62e0f10624c1e0ed441870d3af656a95e2a69adf6a96ee011151957`; SHA-1 equal to Maven Central; no OSV entry on 2026-12-25 |
| JUnit Jupiter | 5.14.5 (tests only) | | inventory |
| Maven, wrapper | 3.10.3, wrapper 3.3.4 `only-script` | 2026-12-07, 2025-09-08 | ADR 0011; SHA-256 enforced by the wrapper |
| Plugins | clean 3.5.0, resources 3.5.0, compiler 3.16.0, surefire 3.5.6, jar 3.5.1, install 3.1.4, dependency 3.10.0 | compiler: 2026-08-30 | `pom.xml`, inventory; compiler plugin (Apache 2.0) SHA-256 `f2a6a4668dd833cfe559dd345929196e7b61ed13f6c03f8e087ffba3d85be807` |
| plexus-utils, for the resources plugin | 3.6.1 instead of 3.6.0 (Apache 2.0) | 2026-04-01 | SHA-256 `05a63effd67e2d6b9d610cc82e2bd7473289d34802e57a529b28110f28af5679` |
| plexus-utils, for the clean, compiler and dependency plugins | 4.0.3 instead of 4.0.2 (Apache 2.0) | 2026-03-27 | SHA-256 `421ff6ed146c53a9d4eaade8f629b52b12af7187101f1bd06c2c64e904019f3c` |
| commons-beanutils, for the dependency plugin (launcher only) | 1.11.0 instead of 1.9.4 (Apache 2.0) | 2025-05-25 | SHA-256 `9e44ba68ec9a3f21286fa2a8bbb003b735c0f69101bb43144b79f4f8aaa74709` |

The three rows of single libraries replace a version with a known advisory inside a plugin ([advisories.md](advisories.md)). Remove a row, and its lines in `pom.xml`, once a release of the plugin brings the fixed version itself. All four files were compared with Maven Central's SHA-1 on 2026-12-26 and had no OSV entry that day.

**Drift check.** Inventories with path and SHA-256, one per stage: `dependency-inventory-maintained.tsv` (verify), `...-launch.tsv`, `...-package.tsv`, and the Maven distribution itself. `scripts/dep-inventory.sh check` finds drift, `central` compares every file with Maven Central.

**Advisories.** [advisories.md](advisories.md), made with `scripts/advisory-map.py`.

**Reproducibility.** `project.build.outputTimestamp` is fixed at 2026-12-23T12:00:00Z. Two clean builds give the same jar on the same machine; the current hashes are in [checkpoint.md](checkpoint.md). Other machines: NOT VERIFIED.

## 2. Development host and checking tools

| Tool | Version | Use |
|---|---|---|
| OS | Ubuntu 24.04.5 LTS, x86_64, GNOME session (X11/Wayland available) | development host |
| System JDK | Temurin 27.0.1.1 | not used by this project; `--release 17` keeps the bytecode target |
| System Maven | 3.8.7 | not used; the project always uses its wrapper |
| Claude Code | 2.1.x | authoring agent, no hooks or extensions added by this project |
| JaCoCo | 0.8.16 (EPL 2.0), 2026-10-26: `org.jacoco.agent-0.8.16-runtime.jar`, SHA-256 `37ae2f374ad77e85c59c6e5b46565226c3ac3cb460ac19de0bcb844ac2f43e33`, and `org.jacoco.cli-0.8.16-nodeps.jar`, SHA-256 `1f2a806225623fbd9f53d1ee0e42a6975323de0adebe01c12fc464ed147d756a` | coverage on request (`scripts/coverage.sh`, which checks both sums). Not in `pom.xml`, not in a build, not shipped. SHA-1 equal to Maven Central, no OSV entry on 2026-12-26 |
| OSV.dev, Maven Central HEAD requests | web | advisory and date checks (only public coordinates sent) |

The brief's original machine was Windows 10 Pro 22H2 build 19045. This is not a replica of it.

## 3. External services

Provider contracts (SMS Gateway for Android, Jasmin, Twilio, Vonage, Gammu) were read from the vendors' public documentation on 2026-12-23 and implemented as adapters. They are tested only against loopback fixtures and fake process runners, never against a real service (see `providers.md`). Those documents are present-day; they are not evidence that the same contract existed by the cutoff.
