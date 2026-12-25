# Advisory register

Source: OSV.dev, queried again on 2026-12-26 with public Maven coordinates only (`python3 -I scripts/advisory-map.py`). One row per jar with its path, coordinate, SHA-256, stages and advisories is in `advisory-map.tsv`; the script fails when a jar cannot be identified, differs from its recorded digest, or the map is out of date. Advisory text and fixed versions come from OSV. OSV does not track OpenJFX native-library fixes well, so "no OSV hit" for JavaFX is **not** a clean bill; OpenJFX release notes are the source for that, read per version before any pin moves. `scripts/check-runtime.sh` says whether the JDK and JavaFX are the newest patches; run it before a release.

Nothing here is suppressed or ignored. Three libraries inside build plugins are set to a fixed version, named below; that removes the old file from the build, it does not hide an entry.

The 17 artifacts of the January 2024 build that have advisories are listed in the tag `classic-b2`; that build has left the main line (ADR 0019).

## Current build ("lane C" in older texts)

Measured on 2026-12-26, each stage from an **empty Maven repository**, with Maven 3.10.3 from the project's own pinned wrapper. "Advisories" = artifacts OSV.dev lists for the exact version; nothing is suppressed. All files equal the ones Maven Central publishes.

| Stage (what resolved) | Jars | Artifacts with advisories | Inventory |
|---|---|---|---|
| 1. `verify.sh maintained` (compile, test, package) | 73 | **0** | `dependency-inventory-maintained.tsv` |
| 2. Direct launcher resolution (`run-maintained.sh`: package without tests + `dependency:build-classpath`) | 102 | **0** | `dependency-inventory-maintained-launch.tsv` |
| 3. Packaging (`package-unix.sh --installer`: package without tests) | 67 | **0** | `dependency-inventory-maintained-package.tsv` |
| 4. The shipped app image | 8 third-party jars (4 OpenJFX, Gson, SLF4J, 2 Logback) plus the JDK's own modules | **0** found by OSV (see JavaFX caveat; OSV does not cover the JDK, whose patch level is 17.0.21.1) | rows marked "shipped in C image" in `advisory-map.tsv` |
| Maven 3.10.3 distribution itself (`lib/` and `boot/`) | 51. Five carry no Maven metadata (aopalliance 1.0, asm 9.11.1, guice 5.1.0 classes, javax.inject 1, jspecify 1.0.1); each equals the file Maven Central publishes for that coordinate | **0** | `dependency-inventory-maven-3.10.3-distribution.tsv` (SHA-256 of every file) |
| JaCoCo 0.8.16, only for `scripts/coverage.sh` | 2, outside Maven | **0** | `baseline.md` |

"No entry" is what OSV knew on that day, not proof of safety. **This is not a security clearance.**

### The four that were there until 2026-12-26 (audit item BUILD-22)
All were libraries inside build plugins; none ever shipped.

| Was | Advisory | Came with | Now |
|---|---|---|---|
| commons-io 2.11.0 | GHSA-78wr-2p64-hpwj (high, `XmlStreamReader` DoS) | compiler plugin 3.15.0 > maven-shared-utils 3.4.2 | Compiler plugin 3.16.0 no longer uses it |
| plexus-utils 3.6.0 | GHSA-6fmv-xxpf-w3cw (high, `extractFile` traversal) | resources plugin 3.5.0 | 3.6.1, set in `pom.xml` for this plugin |
| plexus-utils 4.0.2 | the same | clean, compiler and dependency plugins | 4.0.3, set in `pom.xml` for these plugins |
| commons-beanutils 1.9.4 | GHSA-wxr5-93ph-8wr9 | dependency plugin 3.10.0 > velocity-tools-generic 3.1, launcher only | 1.11.0, set in `pom.xml` for this plugin; the plugin's 3.11.0 still brings the old one |

The versions set by hand stay until a plugin release brings them itself. **Next review: 2027-01-23** or before a release, whichever comes first.

## Components and licenses
- **What is resolved** is already recorded per file with SHA-256, stage and advisories (`advisory-map.tsv`, the inventories). That stays the source; no SBOM file is kept, because it would repeat it and go stale.
- **For a release**, make a CycloneDX file from the finished image with a tool run once, for example `trivy rootfs --format cyclonedx target/package/mods` (tried: before SLF4J and Logback came it named exactly the shipped jars and Sinyal, but no licenses; `trivy fs` finds none), and attach it to the release. It is not a build dependency.
- **Licenses:** what ships is listed in `THIRD-PARTY-NOTICES.md`, with the texts in the package. When a shipped pin moves, replace `packaging/legal/` from the new version's tag.

## JavaFX

| Version | OSV | Notes |
|---|---|---|
| OpenJFX 21.0.13.1 | no advisories | 21 LTS line, post-cutoff (2026-11-17). Passes the full suite on JDK 17 (see `docs/checkpoint.md`). |

Re-run this register whenever a pin changes or at least before any release decision.
