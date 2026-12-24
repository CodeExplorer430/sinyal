# Third-party notices

## In the packaged application
| Component | Version | License | Text in the package |
|---|---|---|---|
| OpenJFX (base, graphics, controls, fxml) | 21.0.13.1 (maintained), 17.0.10 (historical replay) | GPL 2.0 with the Classpath Exception; its graphics module also contains JPEG (IJG) and Mesa 3D code | `lib/runtime/legal/javafx/` |
| Gson | 2.15.0 (maintained), 2.10.1 (historical replay) | Apache License 2.0 | `lib/runtime/legal/com.google.gson/` |
| Eclipse Temurin (OpenJDK) 17 runtime | the JDK used to build the package | GPL 2.0 with the Classpath Exception, plus the notices of each module | `lib/runtime/legal/java.*`, `jdk.*` |

The texts for the first two are kept in `packaging/legal/`, copied unchanged from the tags `21.0.13.1+1` of `openjdk/jfx21u` and `gson-parent-2.15.0` of `google/gson`. The Maven jars do not carry them. On Windows and macOS the runtime folder has another place inside the package.

## In this repository
| Component | License |
|---|---|
| Apache Maven Wrapper scripts (`mvnw`, `mvnw.cmd`, `maintained/`) | Apache License 2.0, stated in each file |

Build plugins and JUnit are downloaded by Maven and are neither stored here nor shipped. Every resolved file is listed in `docs/dependency-inventory-*.tsv`.

Sinyal's own code is under the MIT License: [LICENSE](LICENSE). In a package the text is in `lib/runtime/legal/sinyal/`.
