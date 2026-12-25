# Third-party notices

## In the packaged application
| Component | Version | License | Text in the package |
|---|---|---|---|
| OpenJFX (base, graphics, controls, fxml) | 21.0.13.1 | GPL 2.0 with the Classpath Exception; its graphics module also contains JPEG (IJG) and Mesa 3D code | `lib/runtime/legal/javafx/` |
| Gson | 2.15.0 | Apache License 2.0 | `lib/runtime/legal/com.google.gson/` |
| SLF4J (`slf4j-api`) | 2.0.20 | MIT License | `lib/runtime/legal/org.slf4j/` |
| Logback (`logback-classic`, `logback-core`) | 1.6.10 | Eclipse Public License 2.0 or GNU LGPL 2.1, at the choice of the user; Sinyal distributes it unmodified under the EPL 2.0. Source code: [github.com/qos-ch/logback](https://github.com/qos-ch/logback), tag `v_1.6.10` | `lib/runtime/legal/ch.qos.logback/` |
| Eclipse Temurin (OpenJDK) 17 runtime | the JDK used to build the package | GPL 2.0 with the Classpath Exception, plus the notices of each module | `lib/runtime/legal/java.*`, `jdk.*` |

The texts for the first two are kept in `packaging/legal/`, copied unchanged from the tags `21.0.13.1+1` of `openjdk/jfx21u` and `gson-parent-2.15.0` of `google/gson`. The Maven jars do not carry them. The text of SLF4J is the one in its jar. The logback jars carry none; the EPL 2.0 text is the one in the JUnit 5.14.5 jars, and `NOTICE` beside it names the copyright, the choice of license and the source code. On Windows and macOS the runtime folder has another place inside the package.

## In this repository
| Component | License |
|---|---|
| Apache Maven Wrapper scripts (`mvnw`, `mvnw.cmd`) | Apache License 2.0, stated in each file |

Build plugins and JUnit are downloaded by Maven and are neither stored here nor shipped. Every resolved file is listed in `docs/dependency-inventory-*.tsv`. JaCoCo (Eclipse Public License 2.0) is downloaded only by `scripts/coverage.sh`, and neither stored nor shipped either.

Sinyal's own code is under the MIT License: [LICENSE](LICENSE). In a package the text is in `lib/runtime/legal/sinyal/`.
