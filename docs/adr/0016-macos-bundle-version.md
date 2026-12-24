# ADR 0016: The macOS bundle version is for test packages only

Status: **accepted by the owner on 2026-12-24: option A.** No DMG is made public before Sinyal reaches 1.0.0. The present mapping stays for private tests.

## Context
`jpackage` on macOS refuses a version that starts with 0, so `package-unix.sh` turns `0.x.y` into `1.x.y`: Sinyal 0.1.0 becomes bundle 1.1.0. That number is already the one of a later, real 1.1.0. Two different programs would carry the same version, and a Mac holding test bundle 1.2.0 (Sinyal 0.2.0) would see the real 1.0.0 as older. No version below the first real 1.0.0 starts with a number that macOS accepts, so no other mapping of 0.x releases avoids this either.

## Options
| | Effect |
|---|---|
| **A. No public DMG before Sinyal 1.0.0** (chosen) | No collision, because no mapped number is ever public. The mapping stays for private tests. Mac users build from source until then |
| B. Number the first public release 1.0.0 or higher on every system | No mapping needed. The number promises more maturity than the project claims |
| C. Publish mapped bundles, start real releases at 2.0.0 | Also no collision, but the numbers differ between systems until then |

## Consequences
Linux and Windows keep 0.1.0. Whoever tests a DMG removes the test application before installing a public one.
