# ADR 0014: Historical builds can only simulate

Status: accepted for the B1 audit remediation (SIN-05). Since [ADR 0019](0019-one-current-toolchain.md) the build without a profile is called `simulation` instead of `historical`; the rule is the same.

## Context
Lanes A and B reproduce January 2024 dependencies with known advisories, yet they were wired to the same HTTP and process transports as the maintained lane. "Do not use it with real data" was only a sentence in a document. Maven's offline flag says nothing about what the application may do.

## Decision
- The build writes `build.properties` into the jar. `live=false` is the default; only the `maintained` profile sets `live=true`. A missing or unreadable file means false.
- Since 2026-12-24 (audit finding R14) the application also checks the lane: `live=true` counts only together with `lane=maintained`. A file that contradicts itself means false.
- Without the capability, the application never creates the HTTP or process transport, has only the simulator gateway, never reads the environment for credentials, and keeps its data in a separate folder (`sinyal-replay`).
- Live mode refuses to arm for any provider type that has no gateway in this build, in every build.
- There is no runtime switch. Changing the answer means building the maintained profile.

## Consequences
Lanes A and B still test all adapters with fakes and loopback fixtures, but the application they produce cannot send. An IDE run without the `maintained` profile is simulation-only too, which is the safe default.
