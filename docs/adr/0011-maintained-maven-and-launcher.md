# ADR 0011: Separate maintained Maven distribution and a direct module launcher

Status: accepted for B1 closeout (decisions 4, 5, 6). Measured 2026-12-23.

## Decision
- **Lanes A and B** keep the approved wrapper 3.2.0 and Maven 3.9.6 (`.mvn/wrapper/`, SHA-256 `83aaf914...625f`) unchanged. Nothing in their command line changed.
- **Lane C** has its own wrapper under `maintained/` (`mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties`). The wrapper tool is **3.3.4** (`only-script`, Central 2025-09-08) and the Maven it downloads is **3.10.3** (Central `Last-Modified` 2026-12-07). They are pinned separately: the wrapper version is `wrapperVersion=3.3.4`, the Maven version is the `distributionUrl`, and `distributionSha256Sum=2de8fb0e...935d` is enforced by the script before it unpacks anything. Maven runs from the project's root because the wrapper is started from there: `.mvn/` at the root is what Maven 3.10.3 reports as its project base directory; nothing in the shared `.mvn/wrapper` is rewritten.
- **Checksum source.** Apache publishes the SHA-512 next to the zip on Central and `downloads.apache.org`; the zip's SHA-512 matched `008350813d...8fe9` on both, and the detached PGP signature verified as "Good signature" for Tamas Cservenak (key `88BE34F94BDB2B5357044E2E3A387D43964143E3`) in a throwaway keyring (the key is not in a web of trust here, so this is a consistency check, not an identity proof). The SHA-256 above was computed locally from that same file.
- **Isolation.** `scripts/lane.sh` (sourced by every script) sets `MAVEN_USER_HOME=.tools/maven-user-home-c`, so Maven 3.10.3 never mixes with `~/.m2/wrapper` (3.9.6). It refuses to run lane C unless `maintained/.mvn/wrapper/maven-wrapper.properties` names `apache-maven-3.10.3-bin.zip` with a SHA-256, refuses lanes A/B unless the root wrapper names 3.9.6, and refuses a missing JDK. Lane C's dependency repository is `.mvn/repository-c`.
- **Launcher.** Lane C does not use `javafx:run`. `scripts/run-maintained.sh` (and `.ps1`) builds the jar without compiling tests (`-Dmaven.test.skip=true`), asks Maven for the runtime module path (`dependency:build-classpath -DincludeScope=runtime`), drops the plain OpenJFX jars that sit beside their platform jars (the first jar on a module path wins, and only the platform jar has the natives), checks the entry point (`pom.xml` `main.module`/`main.class`, class present in the jar, `public static void main(String[])` via `javap`), then runs `java --module-path ... --module sinyal/<main class>` from an argument array (no `eval`, no wildcards). `javafx:run` stays for historical replay.
- **Maven 3.10.x evaluation.** 3.10.3 was compared with the official distribution as above and then used for the full lane C suite (227 tests at priming; final count in `checkpoint.md`), packaging and launcher, from empty repositories. It is a newer minor line than the approved baseline and post-dates the 2024-01-26 cutoff by design (lane C is the maintained lane). Maven's own `lib/` was checked against OSV: no advisories.

## Measured results
`mvn -v` (lane C): Apache Maven 3.10.3 (4234abdc...), Java 17.0.21.1 Temurin, Linux amd64. Dependency inventories from empty repositories, per stage (verify 69 jars / launch resolution 98 / packaging 63 / Maven distribution `lib/`), with advisory counts, are in `advisories.md` and `docs/dependency-inventory-*.tsv`.

## Consequences
Two Maven distributions to keep current; `./mvnw javafx:run` is for lanes A/B replay only; the javafx-maven-plugin advisories no longer apply to lane C. The launcher needs `maven-dependency-plugin` (adds one advisory, commons-beanutils 1.9.4, build-time only) unless `--skip-build` reuses a recorded module path.

## Not verified
Windows (`maintained/mvnw.cmd`, `run-maintained.ps1`: PowerShell parse and dry-run only), macOS, and the 3.10.3 wrapper on any machine other than this Ubuntu 24.04 x86_64 host.
