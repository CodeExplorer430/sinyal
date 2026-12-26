# Opening the project in an IDE

One `pom.xml` drives everything. Import it as a **Maven** project. IDE files stay out of Git, with one exception: `nbactions.xml` holds NetBeans' Run and Debug commands and has nothing personal in it.

**Choose what the run may do.** Without a Maven profile every IDE builds a **simulation-only** application (ADR 0014). The profile `maintained` builds the everyday one, which still starts in simulation. Use a JDK 17.0.21 or later for the project, whatever Java the IDE itself runs on.

| System | You need first |
|---|---|
| Linux x64 | `./scripts/fetch-jdks.sh` (puts JDK 17 in `.tools/`) or your own JDK 17.0.21 or later, a desktop session with GTK 3 |
| Windows, macOS, Linux on ARM | JDK 17.0.21 or later for that system and CPU from adoptium.net, `JAVA_HOME` set to it. `fetch-jdks.sh` refuses these systems on purpose. Packaging on ARM Linux takes the ARM files of JavaFX; that was tested with stand-ins only |

The scripts beside the IDE need a little more: [README.md](../README.md), "Run it". Without an IDE on Windows: `powershell -ExecutionPolicy Bypass -File scripts\run-maintained.ps1`. Nothing was run on Windows or macOS.

## How to
| IDE | Import | Maintained profile | Run, debug, test |
|---|---|---|---|
| NetBeans | File, Open Project. Tools, Java Platforms: add JDK 17, or start NetBeans with it | Pick `maintained` in the toolbar's configuration list | Run Project, Debug Project, Test Project. NetBeans uses the project's own Maven wrapper |
| Eclipse | Import, Existing Maven Projects. Preferences, Installed JREs: add JDK 17 | Project, right click, Maven, Select Maven Profiles | `SinyalApp`: Run As or Debug As, Java Application. Project: Run As, JUnit Test |
| VS Code (Extension Pack for Java) | Open Folder. `java.configuration.runtimes`: JDK 17 | Your Maven `settings.xml` with `<activeProfiles><activeProfile>maintained</activeProfile></activeProfiles>`, named in `java.configuration.maven.userSettings` | Run or Debug above `main`; the Testing view |
| IntelliJ IDEA (the free edition is enough) | Open the folder, trust it, load the Maven project. "Setup SDK" above any Java file, or Project Structure: SDK 17 | Maven tool window, Profiles: tick `maintained`, then Sync. Leave `linux-display-scales` as it is | The arrow beside `main`. Tests: project folder, right click, Run 'All Tests', **after** the setting under "Things that bite" |

## What was checked (2026-12-24, Ubuntu 24.04, virtual display, throwaway settings, folder names with a space)
| Check | NetBeans 20 | Eclipse 2026-12 | VS Code 1.151 (Java 1.56) | IntelliJ IDEA 2026.2.3, free edition |
|---|---|---|---|---|
| Clean Maven import, JDK 17 used | PASS | PASS | PASS | PASS |
| Default (simulation-only) and `maintained` profile | PASS | PASS | PASS | PASS |
| Editor and problem list free of errors | PASS | PASS, 1 warning | PASS, 1 warning | PASS |
| Start on the module path, both profiles, opens in simulation | PASS | PASS | PASS | PASS |
| Breakpoint, stack, variables | PASS | PASS | PASS | PASS |
| Tests, both profiles, none failed or skipped | PASS, whole suite | PASS, whole suite | PASS, whole suite with `maintained`; two suites with the default | PASS, whole suite, with one setting (below); FAIL without it |
| Resources filtered (`build.properties`) | PASS | PASS | PASS | PASS |
| Files the IDE writes are ignored by Git | PASS | PASS | PASS | PASS |

- **Repeated on the program of the completion pass:** import refresh, problem list and the whole suite in all four, breakpoint with variables in VS Code; IntelliJ, Eclipse and VS Code with `maintained`, NetBeans with the default. The other cells were checked on earlier B2 files.
- IntelliJ: the same free profile as before, no new trial. Its first start shows the JetBrains User Agreement, version 2.0 of April 10, 2025, which was accepted in the dialog with the owner's permission; statistics were declined. On a fresh profile it starts a free 30-day Ultimate trial by itself, so the checks ran with the Ultimate part switched off.
- **Windows and macOS:** NOT VERIFIED for every IDE.
- The one warning is a note of the Eclipse compiler that `javac -Xlint:all` does not give: "`Stage` may not be accessible to clients" in `SinyalApp`. It stays: that package is exported to JavaFX alone, so there is no client, and `requires transitive` would widen the module for nothing. The three unused names and a false "resource leak" in a test, reported before, are gone.
- An IDE uses its own Maven unless it follows the wrapper, so it does not enforce the pinned Maven. `./scripts/verify.sh` decides, not the IDE.

## Things that bite
- **IntelliJ: tests need "Do not use --module-path option".** Run, Edit Configurations, the JUnit entry (or its template), Modify options. Without it every suite with a parameterized test stops with `IllegalAccessError … ParameterizedTestExtension`: IntelliJ puts the JUnit engine on the module path but leaves `junit-jupiter-params` on the class path. Maven, Eclipse and NetBeans are not affected, so the project keeps its pins. The tests then print one JavaFX warning, "classes were loaded from 'unnamed module'". Running the application does not need the setting and stays on the module path.
- **NetBeans marks tests red after an update, although they pass.** It compares them with the last built jar of Sinyal. Build the project once, then restart NetBeans.
- **NetBeans remembers Run and Debug actions.** After `nbactions.xml` changes, restart it.
- **NetBeans fills your Maven cache.** It and Eclipse download public libraries to `~/.m2/repository`, not to the project's `.mvn/repository*`.
- **JavaFX natives fit one system and CPU.** Do not copy a Maven repository between Windows, macOS and Linux, or between Intel and ARM.
