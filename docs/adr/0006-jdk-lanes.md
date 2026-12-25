# ADR 0006 — Two project-local JDK 17 lanes

Status: accepted. Replaced by [ADR 0019](0019-one-current-toolchain.md) on 2026-12-25.
Context: only JDK 27 is installed system-wide; the brief wants JDK 17.0.10 as the historical reference and a patched JDK 17 for real use; global installs are forbidden.
Decision: `scripts/fetch-jdks.sh` unpacks Temurin 17.0.10+7 (`historical`) and 17.0.21.1+2 (`patched`) into `.tools/`, checking SHA-256 values published by Adoptium. `JAVA_HOME` is set per command. `--release 17` is used everywhere, so a newer IDE runtime can open the project.
Consequence: JDK 17.0.10 predates later security fixes; use it only for baseline replay, never with real messages or secrets.
