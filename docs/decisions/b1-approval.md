# Gate B1 decision record

**Decision (2026-12-24, Miguel):** Gate B1 approved after an independent differential review of the SIN-07 correction. Gate B2 authorized for local work only.

| Accepted item | SHA-256 |
|---|---|
| Source, excluding `docs/checkpoint.md` | `7e1775700a3b782fab2965a94bfb274a7b6c78b822bd973d17d0aaea4a8e9140` |
| Source, all files | `b9b135546d72ec07439302d7748e49999d973846c38eccd806afc287dfbd6222` |
| Private review archive (kept by the owner, not in the repository) | `216e512fece7fb8195faccef9347f85a4f04e0c8fad3aa774cc4a3fb73591c7b` |

The reviewer reported: exact reconstruction from the correction patch, 692 checksums and 239 file modes matched, eight files changed with one in production code, the old defect reproduced independently, the corrected rule passed, 388 passing tests per lane plus three scale runs. SIN-07 is closed.

**Rechecked before the first B2 edit:** both source hashes and the archive hash equal the accepted values; branch `main` without commits; nothing staged; no file changed since the accepted candidate.

**Not authorized by this decision:** staging, commits, pushes, hosted CI, releases, system-wide installs, real providers, credentials, SMS or hardware, changes to the historical pins, advisory waivers, deletion of archives or private references.
