# Advisory register

Source: OSV.dev, queried again on 2026-12-24 with public Maven coordinates only (`python3 -I scripts/advisory-map.py`). One row per jar with its path, coordinate, SHA-256, stages and advisories is in `advisory-map.tsv`; the script fails when a jar cannot be identified, differs from its recorded digest, or the map is out of date. Advisory text and fixed versions come from OSV. OSV does not track OpenJFX native-library fixes well, so "no OSV hit" for JavaFX is **not** a clean bill; OpenJFX release notes are the source for that, read per version before any pin moves.

Nothing here is suppressed, ignored, or force-overridden. No dependency version was changed to hide an entry.

## Profile A/B (historical pins): 17 artifacts with advisories

All 17 are **Maven build plugins' own dependencies**, resolved onto the developer machine when `mvn` runs. None is on the application module path, in `target/sinyal-*.jar`, or in a jlink image. "Declared by" is read from the POMs in the isolated repository (`.mvn/repository`); the full resolution path was not traced with a resolver, so it names the direct declarers, not every route.

| Artifact | Advisories (CVE, OSV severity) | Declared by (direct) | Vulnerable functionality | Plausible exposure in this build | Maintained profile C | Residual risk / status |
|---|---|---|---|---|---|---|
| guava 25.1-android | GHSA-5mg8-w23w-74h3 (CVE-2020-8908, low), GHSA-7g45-4rm6-3mm3 (CVE-2023-2976, moderate), GHSA-xxph-c9ww-hj94 (CVE-2026-102554, high); fixed 32.0.0-android / 33.7.2-android | guice 4.2.1 (reached through maven-core 3.6.0, a javafx-maven-plugin 0.0.8 dependency) | temp-file permissions (`Files.createTempDir`), unbounded allocation when deserializing compact collections | Sinyal's build does not call these APIs; deserialization of untrusted data does not occur in a build | Not resolved on lane C (it no longer uses `javafx:run`) | Closed in C; open in A/B; build-time only |
| commons-io 2.6 | GHSA-78wr-2p64-hpwj (CVE-2024-47554, high), GHSA-gwrp-pvrq-jmwv (CVE-2021-29425, moderate); fixed 2.14.0 / 2.7 | maven-shared-utils 3.2.1 | `XmlStreamReader` DoS, path-prefix check bypass in `FilenameUtils` | Needs attacker-controlled XML or file names fed to the plugin; the build reads only this repository | Gone | Closed in C; open in A/B |
| commons-io 2.11.0 | GHSA-78wr-2p64-hpwj (high); fixed 2.14.0 | maven-filtering 3.3.1, plexus-archiver 4.4.0, surefire 3.2.3 | `XmlStreamReader` DoS on untrusted XML | As above | **Still resolved in C (2.11.0)** via a transitive of the maintained plugins | Open in A/B/C; build-time; see "Remaining in C" |
| commons-compress 1.16.1 | GHSA-4g9r-vxhx-9pgx, -53x6-4x5p-rrvv, -7hfm-57qf-j43q, -crv7-7245-f45f, -hrmr-f5m6-m9pq, -mc84-pj99-q6hh, -xqfj-vm6h-2x34 (7 advisories, moderate to high); fixed up to 1.26.0 | plexus-archiver 3.6.0 | corrupt-archive DoS / excessive iteration or allocation when reading tar, zip, dump, 7z archives | Sinyal's build only *creates* its own jar; it does not unpack archives of unknown origin | Gone (1.28.0 resolved) | Closed in C; open in A/B |
| commons-compress 1.21 | GHSA-4265-ccf5-phj5 (CVE-2024-26308), GHSA-4g9r-vxhx-9pgx (CVE-2024-25710), both moderate; fixed 1.26.0 | plexus-archiver 4.4.0, surefire 3.2.3 | Pack200 OOM, corrupted DUMP infinite loop | As above | Gone | Closed in C; open in A/B |
| commons-lang3 3.8.1 | GHSA-j288-q9x7-2f5v (CVE-2025-48924, moderate); fixed 3.18.0 | maven-shared-utils 3.2.1 | uncontrolled recursion in `ClassUtils.getClass` on very long input | Input is plugin/class names from this project | Gone | Closed in C; open in A/B |
| commons-lang3 3.12.0 | same as above | maven-resources-plugin 3.3.1, surefire 3.2.3 | as above | as above | Gone | Closed in C; open in A/B |
| maven-core 3.6.0 | GHSA-2f88-5hg8-9x2x (CVE-2021-26291, critical); fixed 3.8.1 | javafx-maven-plugin 0.0.8 (and older plugin APIs) | repository origin validation: HTTP repository mirrors in dependency POMs are not blocked | Applies when resolving from a malicious *http* repository; this project declares Central over https only and no extra repositories. The wrapper's Maven is 3.9.6 (not affected); the 3.6.0 artifact is a plugin library | Not resolved on lane C (no `javafx:run`); javafx-maven-plugin 0.0.8 is still the latest release | Open in A/B only |
| maven-shared-utils 3.2.1 | GHSA-rhgr-952r-6p8q (CVE-2022-29599, critical); fixed 3.3.3 | maven-compiler-plugin 3.11.0, maven-shared-incremental 1.1 | `Commandline.quoteArgument` shell-quoting flaw leading to command injection | Needs attacker-controlled arguments passed to a shell by the plugin; compiler arguments here are fixed in `pom.xml` | Gone (3.4.2) | Closed in C; open in A/B |
| plexus-archiver 3.6.0 | GHSA-wh3p-fphp-9h2m (CVE-2023-37460, high); fixed 4.8.0 | javafx-maven-plugin 0.0.8, maven-archiver 3.6.0 | arbitrary file creation in `AbstractUnArchiver` (symlink handling) when extracting untrusted archives | The build does not extract untrusted archives | Gone (4.12.0) | Closed in C |
| plexus-archiver 4.4.0 | same; fixed 4.8.0 | maven-jar-plugin 3.3.0 (via maven-archiver 3.6.0) | same | same | Gone (4.12.0) | Closed in C; open in A/B |
| plexus-utils 3.1.0, 3.4.2, 3.5.0, 3.5.1, 4.0.0 | GHSA-6fmv-xxpf-w3cw (CVE-2025-67030, high); fixed 3.6.1 / 4.0.3 | many plugins (clean, resources, jar, filtering, compiler-api, archiver, io) | directory traversal in `extractFile` | no untrusted extraction in this build | Replaced by 3.6.0 / 4.0.2 / 4.0.3 | 3.6.0 and 4.0.2 are still affected, see below |
| snappy 0.4 | GHSA-8wh2-6qhj-h7j9 (CVE-2024-36124, moderate); fixed 0.5 | plexus-archiver 3.6.0 and 4.4.0 | out-of-bounds read when decompressing, JVM crash | Snappy streams are not read by this build | Gone | Closed in C; open in A/B |

Disposition for A and B: **not remediated, by design.** They reproduce the January 2024 toolchain; the register above is the disclosure. Use them only to reproduce the historical build, ideally in a disposable environment, never as the daily development lane.

## Profile C (maintained pins, patched JDK 17, Maven 3.10.3)

Measured again on 2026-12-23 after the closeout (ADR 0011), each from an **empty Maven repository**, with Maven 3.10.3 from the project's own pinned wrapper. "Advisories" = artifacts OSV.dev lists for the exact version; nothing is suppressed.

| Stage (what resolved) | Jars | Artifacts with advisories | Inventory |
|---|---|---|---|
| 1. `verify.sh maintained` (compile, test, package) | 69 | **3**: commons-io 2.11.0, plexus-utils 3.6.0, plexus-utils 4.0.2 | `dependency-inventory-maintained.tsv` |
| 2. Direct launcher resolution (`run-maintained.sh`: package without tests + `dependency:build-classpath`) | 98 | **4**: the 3 above + commons-beanutils 1.9.4 (GHSA-wxr5-93ph-8wr9) | `dependency-inventory-maintained-launch.tsv` |
| 3. Packaging (`package-unix.sh --lane maintained --installer`: package without tests) | 63 | **3**: same as stage 1 | `dependency-inventory-maintained-package.tsv` |
| 4. The shipped app image | 5 third-party jars (4 OpenJFX, Gson) plus the JDK's own modules | **0** found by OSV (see JavaFX caveat; OSV does not cover the JDK, whose patch level is 17.0.21.1) | rows marked "shipped in C image" in `advisory-map.tsv` |
| Maven 3.10.3 distribution itself (`lib/` and `boot/`) | 51. Five carry no Maven metadata (aopalliance 1.0, asm 9.11.1, guice 5.1.0 classes, javax.inject 1, jspecify 1.0.1); each equals the file Maven Central publishes for that coordinate | **0** | `dependency-inventory-maven-3.10.3-distribution.tsv` (SHA-256 of every file) |

What changed against B1: the earlier "12" figure came from `./mvnw -Pmaintained javafx:run`, which resolved javafx-maven-plugin 0.0.8 and its old closure (guava 25.1-android, commons-io 2.6, commons-compress 1.16.1, commons-lang3 3.8.1, maven-core 3.6.0, maven-shared-utils 3.2.1, plexus-archiver 3.6.0, plexus-utils 3.1.0, snappy 0.4). Lane C no longer uses that plugin, so those nine are **not resolved on lane C at all**. The price: the launcher needs `maven-dependency-plugin` (3.10.0), whose closure adds commons-beanutils 1.9.4 (resolver path: maven-dependency-plugin 3.10.0 > velocity-tools-generic 3.1 > commons-beanutils 1.9.4). The old rows below still describe lanes A and B, where `javafx:run` stays for historical replay.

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
| commons-beanutils 1.9.4 | GHSA-wxr5-93ph-8wr9 | dependency plugin 3.10.0 > velocity-tools-generic 3.1 | Launcher only | Plugin 3.11.0 still has it. Without the plugin: build the module path from the five known jars, as `package-unix.sh` does: gone | Both launcher scripts change; the approach is proven by packaging | One stage and its inventory disappear | Recommended, separate change |

All four together leave **0** OSV hits in the build stage. This needs your approval because pins move; until then the review date above stands and nothing is waived. If approved: `baseline.md` first, then pins, inventories, three lanes and two identical jars.

## Components and licenses
- **What is resolved** is already recorded per file with SHA-256, stage and advisories (`advisory-map.tsv`, the inventories). That stays the source; no SBOM file is kept, because it would repeat it and go stale.
- **For a release**, make a CycloneDX file from the finished image with a tool run once, for example `trivy rootfs --format cyclonedx target/package/mods` (tried: it names exactly the five shipped jars and Sinyal, but no licenses; `trivy fs` finds none), and attach it to the release. It is not a build dependency.
- **Licenses:** what ships is listed in `THIRD-PARTY-NOTICES.md`, with the texts in the package. When a shipped pin moves, replace `packaging/legal/` from the new version's tag.

## JavaFX

| Version | OSV | Notes |
|---|---|---|
| OpenJFX 17.0.10 (A/B) | no advisories | OSV coverage is thin. 17.0.10 is the historical baseline and predates later 17.0.x security fixes in OpenJFX/WebKit. Sinyal does not use WebView/WebKit. |
| OpenJFX 21.0.13.1 (C) | no advisories | 21 LTS line, post-cutoff (2026-11-17). Passes the full suite on JDK 17 (see `docs/checkpoint.md`). |

Re-run this register whenever a pin changes or at least before any release decision.
