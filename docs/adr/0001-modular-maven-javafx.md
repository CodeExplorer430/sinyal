# ADR 0001 — One modular Maven application on JavaFX

Status: accepted; B0 was approved on 2026-12-23. The versions named below are those of B0; today's are in [baseline.md](../baseline.md).
Context: The brief asks for Java 17, OpenJFX 17.0.10, FXML, `module-info.java`, narrow `opens`, and IDE portability.
Decision: One Maven module, one `pom.xml`. FXML controllers live in `...ui` and that package alone is `opens ... to javafx.fxml`. `...app` is exported to `javafx.graphics` only so the launcher can instantiate `SinyalApp`.
Deviation: the Java *module* is named `sinyal`, not `io.github.codeexplorer430.sinyal`. With `-Xlint:all -Werror`, javac rejects the longer name ("module name component codeexplorer430 should avoid terminal digits"). The package name from the brief is unchanged.
Consequences: Tests are patched into the module by Surefire, so they exercise the real module descriptor. No Swing, no WebView, no Spring.
Amended for B2: `module-info.java` lies directly in `src/main/java`. It was first placed inside the package folder; javac accepts that, but Eclipse, VS Code and NetBeans then report every JavaFX import as an error or fail the first start.
