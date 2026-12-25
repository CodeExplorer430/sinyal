# 0007 — Maintained dependency profile beside the historical baseline

Status: accepted for local development (2026-12-23). Proposed refinement listed at the end. Replaced by [ADR 0019](0019-one-current-toolchain.md) on 2026-12-25.

## Context
The default build pins January 2024 versions to reproduce the historical environment. Seventeen of the resolved build-time artifacts have advisories (`docs/advisories.md`). A student running this daily should not live on them.

## Decision
- Keep historical pins in the default POM. Add the Maven profile `maintained` that overrides only version properties: OpenJFX 21.0.13.1, JUnit 5.14.5, Gson 2.15.0, and the compiler/surefire/jar/resources/clean/install/dependency plugins. `--release 17` and module name `sinyal` do not change.
- Three lanes: **A** historical JDK 17.0.10 + historical pins, **B** patched JDK 17 + historical pins, **C** patched JDK 17 + maintained pins. Each has its own isolated repository and its own `docs/dependency-inventory-*.tsv`. `scripts/verify.sh historical|patched|maintained` runs them.
- JavaFX 21 was chosen because it is the current LTS line that still runs on JDK 17. JavaFX 25/27 require a newer JDK.
- Maven itself (wrapper 3.9.6) is **not** changed in lane C.
- Source stays compatible with both JavaFX lines. Example: `TableView.CONSTRAINED_RESIZE_POLICY` is deprecated in 21 and its replacement does not exist in 17, so `HistoryController` shares column width by binding instead.

## Consequences
- C is post-cutoff by design and is labelled that way everywhere. It never replaces the reproduction lane.
- `verify` in C leaves 3 advisories (transitives of plugins that are still the latest). With `javafx:run` the closure grows to 12 because javafx-maven-plugin 0.0.8, the latest release and shared by all lanes, declares maven-core 3.6.0. No override was forced.

## Proposed, not done
A second wrapper (`profiles/maintained/`) pinning a newer Maven 3.9.x. Needs a reviewed distribution checksum and moves the Maven runtime itself past the cutoff. Left for the reviewer.
