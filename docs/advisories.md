# Advisory register

Source: OSV.dev, queried again on 2026-12-25 with public Maven coordinates only (`python3 -I scripts/advisory-map.py`). One row per jar with its path, coordinate, SHA-256, stages and advisories is in `advisory-map.tsv`; the script fails when a jar cannot be identified, differs from its recorded digest, or the map is out of date. Advisory text and fixed versions come from OSV. OSV does not track OpenJFX native-library fixes well, so "no OSV hit" for JavaFX is **not** a clean bill; OpenJFX release notes are the source for that, read per version before any pin moves.

Nothing here is suppressed, ignored, or force-overridden. No dependency version was changed to hide an entry.

The 17 artifacts of the January 2024 build that have advisories are listed in the tag `classic-b2`; that build has left the main line (ADR 0019).

## Current build ("lane C" in older texts)

Measured again on 2026-12-23 after the closeout (ADR 0011), each from an **empty Maven repository**, with Maven 3.10.3 from the project's own pinned wrapper. "Advisories" = artifacts OSV.dev lists for the exact version; nothing is suppressed. SLF4J and Logback (ADR 0022) were added on 2026-12-25 and all three stages measured again: the only new rows are their 3 jars and 9 POMs.

| Stage (what resolved) | Jars | Artifacts with advisories | Inventory |
|---|---|---|---|
| 1. `verify.sh maintained` (compile, test, package) | 72 | **3**: commons-io 2.11.0, plexus-utils 3.6.0, plexus-utils 4.0.2 | `dependency-inventory-maintained.tsv` |
| 2. Direct launcher resolution (`run-maintained.sh`: package without tests + `dependency:build-classpath`) | 101 | **4**: the 3 above + commons-beanutils 1.9.4 (GHSA-wxr5-93ph-8wr9) | `dependency-inventory-maintained-launch.tsv` |
| 3. Packaging (`package-unix.sh --installer`: package without tests) | 66 | **3**: same as stage 1 | `dependency-inventory-maintained-package.tsv` |
| 4. The shipped app image | 8 third-party jars (4 OpenJFX, Gson, SLF4J, 2 Logback) plus the JDK's own modules | **0** found by OSV (see JavaFX caveat; OSV does not cover the JDK, whose patch level is 17.0.21.1) | rows marked "shipped in C image" in `advisory-map.tsv` |
| Maven 3.10.3 distribution itself (`lib/` and `boot/`) | 51. Five carry no Maven metadata (aopalliance 1.0, asm 9.11.1, guice 5.1.0 classes, javax.inject 1, jspecify 1.0.1); each equals the file Maven Central publishes for that coordinate | **0** | `dependency-inventory-maven-3.10.3-distribution.tsv` (SHA-256 of every file) |


| Residual in C | Advisory | Owner and operation | Exposure and mitigation | Review date |
|---|---|---|---|---|
| commons-io 2.11.0 | GHSA-78wr-2p64-hpwj (high, `XmlStreamReader` DoS) | Miguel; runs inside Maven (resources/filtering/archiver plugins) while building. Resolver path: maven-compiler-plugin 3.15.0 > maven-shared-utils 3.4.2 > commons-io 2.11.0 | Needs attacker-controlled XML fed to a plugin; the build reads only this repository and Maven Central over https. Not on the app module path or in the image. Re-check on each plugin release | 2027-01-23 |
| plexus-utils 3.6.0, 4.0.2 | GHSA-6fmv-xxpf-w3cw (high, `extractFile` traversal; fixed 3.6.1 / 4.0.3) | Miguel. Resolver paths: maven-resources-plugin 3.5.0 > plexus-utils 3.6.0; maven-compiler-plugin 3.15.0 and maven-dependency-plugin 3.10.0 > plexus-utils 4.0.2 | The build does not extract untrusted archives. Not shipped | 2027-01-23 |
| commons-beanutils 1.9.4 | GHSA-wxr5-93ph-8wr9 | Miguel; only when the launcher resolves its module path (`dependency:build-classpath`) | Needs attacker-controlled bean property input in a Velocity/doxia report path that `build-classpath` does not run. Not shipped. Alternative if unacceptable: record the module path once and launch with `--skip-build` | 2027-01-23 |

None is auto-waived: each stays listed until a plugin release removes it. Exposure here is an argument about how Maven is run on a developer machine, not proof; nothing was dynamically tested. **This is not a security clearance.**

### Options for lane C (investigated 2026-12-24, nothing changed)
Tried in throwaway copies with an empty repository each; every resolved jar was then checked against OSV. The baseline copy gave the same 3 hits as stage 1.

| Dependency | Advisory | Path | Stage and exposure | Remediation tried | Compatibility | Reproducibility | Disposition |
|---|---|---|---|---|---|---|---|
| commons-io 2.11.0 | GHSA-78wr-2p64-hpwj | compiler plugin 3.15.0 > shared-utils 3.4.2 | Build; see above | Compiler plugin **3.16.0**: gone | Build and 24 tests pass, 0 warnings. Whole suite not run | New pin, inventory and jar hash to record | Recommended |
| plexus-utils 3.6.0 | GHSA-6fmv-xxpf-w3cw | resources plugin 3.5.0 | Build | No plugin release helps. Plugin-level dependency plexus-utils **3.6.1**: gone | the same | Six lines in the profile to maintain, and to remove once a release catches up | Recommended with the first |
| plexus-utils 4.0.2 | the same | compiler plugin, and **clean plugin 3.5.0** (a second path, not listed before) | Build | Plugin-level **4.0.3** for both: gone | the same | as above | Recommended with the first |
| commons-beanutils 1.9.4 | GHSA-wxr5-93ph-8wr9 | dependency plugin 3.10.0 > velocity-tools-generic 3.1 | Launcher only | Plugin 3.11.0 still has it. Without the plugin: build the module path from the known jars, as `package-unix.sh` does: gone | Both launcher scripts change; the approach is proven by packaging | One stage and its inventory disappear | Recommended, separate change |

All four together leave **0** OSV hits in the build stage. This needs your approval because pins move; until then the review date above stands and nothing is waived. If approved: `baseline.md` first, then pins, inventories, all checks and two identical jars.

## Components and licenses
- **What is resolved** is already recorded per file with SHA-256, stage and advisories (`advisory-map.tsv`, the inventories). That stays the source; no SBOM file is kept, because it would repeat it and go stale.
- **For a release**, make a CycloneDX file from the finished image with a tool run once, for example `trivy rootfs --format cyclonedx target/package/mods` (tried: before SLF4J and Logback came it named exactly the shipped jars and Sinyal, but no licenses; `trivy fs` finds none), and attach it to the release. It is not a build dependency.
- **Licenses:** what ships is listed in `THIRD-PARTY-NOTICES.md`, with the texts in the package. When a shipped pin moves, replace `packaging/legal/` from the new version's tag.

## JavaFX

| Version | OSV | Notes |
|---|---|---|
| OpenJFX 21.0.13.1 | no advisories | 21 LTS line, post-cutoff (2026-11-17). Passes the full suite on JDK 17 (see `docs/checkpoint.md`). |

Re-run this register whenever a pin changes or at least before any release decision.
