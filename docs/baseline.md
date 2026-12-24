# Historical baseline

Inclusive cutoff: **2024-01-26, Asia/Manila**. Dates below are Maven Central `Last-Modified` or the vendor's release date, checked 2026-12-23. "Verified" means the file hash was compared with a second source.

## 1. Historical application and build

| Item | Pin | Date | Evidence |
|---|---|---|---|
| JDK (reference) | Temurin 17.0.10+7 | build 2024-01-17, release 2024-01-16 | SHA-256 `a8fd07e1…b378` matches Adoptium API; `java -version` run |
| Language level | `--release 17` | — | `pom.xml` |
| OpenJFX | 17.0.10 (`javafx-controls`, `javafx-fxml`, and transitive graphics/base, Linux classifier) | 2024-01-16 | Central, resolved in inventory |
| Maven | 3.9.6 via wrapper | 2023-11-28 | zip SHA-512 equal on Central and archive.apache.org; SHA-256 `83aaf914…625f` enforced by `distributionSha256Sum` |
| Maven Wrapper | 3.2.0, `only-script` (no binary jar committed) | 2023-03-08 | generated once; `mvnw` LF + executable, `mvnw.cmd` CRLF |
| maven-clean / resources / compiler / surefire / jar | 3.3.2 / 3.3.1 / 3.11.0 / 3.2.3 / 3.3.0 | 2023-10-23 / 2023-03-21 / 2023-02-14 / 2023-12-09 / 2022-09-12 | pinned in `pluginManagement`, resolved closure in inventory |
| javafx-maven-plugin | 0.0.8 | 2021-10-05 | pinned |
| JUnit Jupiter | 5.10.1 (test scope) | 2023-11-05 | pinned |
| Gson | 2.10.1 (runtime, strict JSON for settings, templates, history; ADR 0003) | 2023-01-06 | in POM; jar SHA-256 `4241c14a…4c593`, equals Central SHA-1; published before the cutoff; no OSV advisory |
| `maven-install-plugin` 3.1.1, `maven-dependency-plugin` 3.6.1 | declared pins for later use; not resolved by `verify` | 2023-03-21 / 2023-10-20 | — |

Not used on purpose: TestFX 4.0.18 (2024-02-07) and openjfx-monocle 17.0.10 (2024-02-11) are after the cutoff; see `spec.md` cross-artifact item 4.

**Closure check (profiles A/B).** `docs/dependency-inventory-historical.tsv` lists all 356 jar/pom/zip files in a Maven repository (`.mvn/repository`) built from empty: build + test + `javafx:run`. `scripts/dep-inventory.sh historical check` detects drift; `scripts/dep-inventory.sh historical central` found every file's SHA-1 equal to Maven Central's. `scripts/cutoff-check.py historical`: all 115 jars were published on or before the cutoff. The three new files since B0 are Gson 2.10.1 (jar, pom, parent pom). The Maven distribution zip lives in the Maven user home, not that repository, and is covered by the checksum above.

**Profile C (maintained, post-cutoff, deliberately).** `-Pmaintained` with the patched JDK: OpenJFX 21.0.13.1 (2026-11-17), JUnit 5.14.5, Gson 2.15.0, compiler 3.15.0, surefire 3.5.6, jar 3.5.1, resources 3.5.0, clean 3.5.0, install 3.1.4, dependency 3.10.0. Maven 3.10.3 through its own wrapper (ADR 0011). Own repository `.mvn/repository-c`, built from empty on 2026-12-23. Inventories (path, SHA-256) per stage: verify `docs/dependency-inventory-maintained.tsv` (206 files, 69 jars, 58 newer than the cutoff, as intended); direct-launcher resolution `...-launch.tsv` (363 files, 98 jars); packaging `...-package.tsv` (193 files, 63 jars); Maven distribution `dependency-inventory-maven-3.10.3-distribution.tsv`. Replaces the B1 list of 346 files, which included the javafx-maven-plugin closure of `javafx:run`. It never substitutes for the reproduction lanes. See ADR 0007 and `docs/advisories.md`.

**Reproducibility.** `project.build.outputTimestamp` is fixed at 2026-12-23T12:00:00Z (the actual recreation date). Two clean builds per JDK lane produced byte-identical jars (historical `60e22082…21a6`, patched `9270221b…dacd`). The two lanes differ from each other because the compilers differ. Same machine and path only; other machines NOT VERIFIED.

**Build capability (audit remediation).** No pin moved. The resources plugin now filters one file, `build.properties`, so each jar states its lane, library versions and whether it may send (ADR 0014).

**Known advisories (OSV.dev, checked 2026-12-24).** 17 of the 115 historical jars have advisories. The per-artifact register (advisory IDs, origin, vulnerable functionality, exposure, remediation, status) is in [advisories.md](advisories.md). All 17 are dependencies of Maven plugins that run on the developer machine; none is on the application module path or in the jar. The OpenJFX jars returned no advisories, which for JavaFX is weak evidence. The historical lanes are not remediated by design. Profile C reduces the `verify` closure to 3 and the `javafx:run` closure to 12. This is a disclosure, not a clean bill.

## 2. Present-day host and assurance tools (outside the historical inventory)

| Tool | Version | Use |
|---|---|---|
| OS | Ubuntu 24.04.5 LTS, x86_64, GNOME session (X11/Wayland available) | development host |
| Patched JDK 17 lane | Temurin 17.0.21.1+2 (2026-11-17), SHA-256 `0b0ac5ea…f7b4` | day-to-day builds; the only lane to use with real data |
| System JDK | Temurin 27.0.1.1 | not used by this project; `--release 17` keeps the bytecode target |
| System Maven | 3.8.7 | not used for builds. Lanes A/B use `./mvnw` (3.9.6); lane C uses `maintained/mvnw` (Maven 3.10.3, wrapper 3.3.4, ADR 0011) |
| Claude Code | 2.1.x | authoring agent, no hooks or extensions added by this project |
| OSV.dev, Maven Central HEAD requests | web | advisory and date checks (only public coordinates sent) |

The brief's original machine was Windows 10 Pro 22H2 build 19045. This is not a replica of it. A disposable, network-isolated historical replay is described in the B1 handoff and has not been done.

## 3. External services

Provider contracts (SMS Gateway for Android, Jasmin, Twilio, Vonage, Gammu) were read from the vendors' public documentation on 2026-12-23 and implemented as adapters. They are tested only against loopback fixtures and fake process runners, never against a real service (see `providers.md`). Those documents are present-day; they are not evidence that the same contract existed by the cutoff.
