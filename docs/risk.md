# Risk and threat notes

Scope: personal educational desktop app, one user, local data only. Controls are sized to that.

## Assets
Message text; recipient numbers; provider credentials; settings and history files; the user's carrier balance (a live send costs money).

## Trust boundaries
1. Local files read at start (settings, templates, history): untrusted until validated; a bad file is set aside or left alone, never executed or trusted for credentials or executable paths.
2. HTTP responses from gateways: untrusted; strict schema, size limit, timeout, no redirects.
3. External process output (Gammu): untrusted; bounded streams, timeout, no shell.
4. User input in the UI: validated in the domain layer, not only in controls.
5. Build supply chain: Maven Central artifacts pinned and hashed (`docs/dependency-inventory-maintained.tsv`).

## Principal risks and controls

| Risk | Control | State |
|---|---|---|
| A real SMS is sent by accident (cost, privacy) | Fail-closed live mode (ADR 0005): disarmed at start, never saved, off on any change to the provider in use, per-send confirmation; tests wired to the simulator, loopback fixtures and fakes; proxy tripwire in `NoNetworkTest` | Holds in tests; live use NOT VERIFIED |
| Credentials leak through logs, files, URLs or errors | Session-only secrets, derived environment names only (a boolean on disk), redacted `toString`, Basic auth or body (never URL), gateway exceptions not echoed | Holds in tests; log/package grep results in `checkpoint.md` |
| A tampered settings file reads an unrelated environment variable or redirects a credential to another server | Variable names are derived from the internal profile id and field; legacy names are dropped and never read; invalid ids are refused; self-hosted origins need session trust (ADR 0009) | Holds in tests |
| A live send goes to an unexpected number, or a confirmation is reused for another message | Session-only allowed destinations; one single-use authorization bound to body, number, profile revision, options and live session; checked inside `SendService` before any transport (ADR 0008) | Holds in tests |
| A settings file makes Sinyal run an arbitrary program (Gammu) | Per-session operator approval of the canonical executable and config, re-checked before every send, fixed argument vector, cleared child environment (ADR 0010) | Holds in tests; same-user races are NOT closed; a config whose owner cannot be verified is refused (B2-10); Windows ACLs are not read (the owner is, in emulation only) |
| A slow disk freezes the window, or a queued write brings back deleted history | Ordered background writer; newest snapshot wins, delete replaces a pending save, drain on exit, a question before unsaved work is lost, and no write after the folder lock is handed over (ADR 0012) | Holds in tests |
| An exported or copied history runs a formula in a spreadsheet, through a provider name you typed or a number with "+" | Every text cell that starts with = + - @, a tab or a line break gets an apostrophe; numbers lose their "+"; every CSV cell is quoted | Holds in tests; no spreadsheet program was opened |
| "Delete leftover files" takes a file that is still needed | Exact names of Sinyal's own copies only, regular files only, links not followed, each name shown before one question (UI-17) | Holds in tests |
| Outcome misread as "delivered" | Typed statuses, none says delivered; ladder keeps "Delivery cannot be confirmed" hollow | Holds |
| Double send / resend after an unknown outcome | One in-flight slot, disabled button, UNKNOWN never retried. Every live send that ended UNKNOWN is remembered until Sinyal closes, and the same number and text warn again through any provider (ADR 0018) | Holds in tests. Not covered: a reworded text, and anything after a restart |
| Credentials, numbers or text readable on the local network | Plain http only for loopback, checked at save, load, trust, arm and dispatch, before any secret is read (ADR 0013) | Holds in tests |
| SSRF/redirect/metadata addresses via a self-hosted URL | `EndpointPolicy`: no userinfo, query or fragment; link-local addresses (169.254.0.0/16, fe80::/10) are refused, and with them the usual metadata address 169.254.169.254; no redirects; 64 KiB response cap. **Not refused** over https: private addresses, because gateways live there; other metadata addresses, such as `fd00:ec2::254`, `100.100.100.200` or `metadata.google.internal`; and a name that leads to any of these, because only the text is checked. The certificate check and the trust question stand in the way there | Holds in tests for what is refused. Enough for a program that one person runs with addresses they type. A server version that takes addresses from others would have to check the resolved address at each connection and refuse private ranges unless the operator allows them |
| A slow or stalled reply blocks sending | One deadline over the whole exchange, then the connection is dropped and the result is UNKNOWN (ADR 0013) | Holds in tests |
| "Nothing was sent" is shown although something may have been | Outcome rule: only proof gives UNAVAILABLE or REJECTED (ADR 0015) | Holds in tests; real provider replies NOT VERIFIED |
| An old or unchecked build is used for real messages | A build without the profile `maintained` has no transport and cannot be armed (ADR 0014) | Holds in tests |
| The full number is seen over a shoulder or in a screenshot | Masked everywhere except the recipient field and the allowed list; the confirmation reveals it on request | Holds |
| Malformed or hostile local file | Strict parse, size cap, atomic write, aside-and-recover, ignore unknown/secret keys | Holds (storage and config tests) |
| Two Sinyal processes writing one data folder | `DataDirLock` (file lock) | Holds on Linux; on Windows in emulation only; macOS NOT VERIFIED |
| Advisories in build-time dependencies | `advisories.md`: every resolved version is checked, and libraries inside plugins are raised when a fix exists; none ever shipped | None known on 2026-12-26; ask again before a release |
| A long profile name hides that the profile is live | Names wrap in the provider list, so the LIVE and "in use" marks stay visible (B2-08) | Holds in tests |
| A failed package upgrade loses data | Settings live outside the package; tested with an upgrade that fails before and one that fails after unpacking (B2-09) | Holds in a container |

| A reset or a wrong settings value deletes saved history | Only the Privacy tab changes saving or the age limit; an age limit that is wrong or cannot be read becomes the longest one, 365 days, with a notice: a shorter guess would delete | Holds in tests, including a restart |
| "Test connection" becomes a second way to send or to leak a credential | One fixed request per provider in `ConnectionTest` that cannot send, to a host fixed in the code or, for Jasmin, an address that is trusted by name; the checks of sending before a credential is read; asks first; shares the single place of a send (ADR 0021) | Holds in tests: every test request is compared with the one that sends. Never tried against a real service |
| The error log becomes a second place for numbers, texts or credentials | One class writes it, with class names and places in the code only, never the text of an exception; no configuration from outside; owner-only files (ADR 0022) | Holds in tests: exceptions full of such data are searched for in the files, and a test forbids any other logger |
| An error leaves no trace, or its message locks the user in | A handler for every thread: one message at a time, a pause after it, a note in the log; a failing start shows a window | Holds in tests |
| The provider last used comes back by itself after a start | Only its internal id is saved, and only for an offer on Compose. Accepting selects it: live sending stays off, no server is trusted, no credential is looked up. An unknown id is dropped (REQ-04) | Holds in tests |
| A send uses another credential than the one the operator chose | One source per credential, never a fallback (ADR 0009) | Holds in tests |
| The provider changes while a message is on its way | The provider in use is locked while a send runs, below the screens; turning live off always works | Holds in tests (success, exception, timeout) |
| Sinyal is closed while a message is on its way, and it is sent again later | A question before closing; it can wait for the answer; one entry "Not confirmed" with the reason if there is no result yet (ADR 0020, 0023) | Holds in tests; a killed process leaves no entry |
| A cut text is reported as queued by an older Gammu | `-len 400` on every call; "queued" also needs the whole text to be handed over | Holds against a fake runner; a real modem NOT VERIFIED |
| A deleted entry comes back | "Deleted" is said only when the disk confirms it; a failed write stays on screen until a retry works | Holds in tests |

## Technical debt
Nothing here blocks local use. "Trigger" says when it is worth doing.

| ID | Debt | Effect | Trigger, and what to do |
|---|---|---|---|
| D-01 | Closed on 2026-12-26: no build library with a known advisory is left. Three fixed versions inside plugins are set by hand in `pom.xml` | A few lines to keep up | A plugin release that brings the fixed version: remove its lines (`baseline.md`) |
| D-02 | On Linux, no accessible child controls were exposed in the tested setup, only the window title | A screen reader user probably cannot use Sinyal there | No fix known in this project; test again with each new JavaFX line |
| D-03 | Closed on 2026-12-25: Android is called at `/messages`. The app's OpenAPI file lists that path and its source serves both; its Local Server page still shows `/message` (read 2026-12-25) | None known; a real phone is NOT VERIFIED | Nothing to do (`providers.md`) |
| D-04 | After an upgrade that fails, the `.deb` leaves the menu entry out until the next successful install | Cosmetic; the program still starts | First public package: give `jpackage` our own install scripts |
| D-05 | The `.deb` cannot be installed on a system without desktop menus, and its library names fit Ubuntu 24.04 and later | Expected for a desktop program built there | A wish for older systems: build there |
| D-06 | The macOS test bundle carries version 1.1.0, which a real release will use later | None while DMGs stay private: decided, none is public before 1.0.0 ([ADR 0016](adr/0016-macos-bundle-version.md)) | Version 1.0.0: drop the mapping, remove test bundles |
| D-07 | At 800x600 with large text the provider list shows one row and the Settings tabs need their menu arrow | Cramped, everything reachable | A layout change of that page |
| D-09 | Display tests wait at most 30 s for the JavaFX thread or a state on screen | False alarms on an overloaded or emulated machine, never a false pass | A hosted runner that shows it |
| D-10 | `FormCoverageTest` takes about two minutes | Slower checks | The checks become a burden: fewer captures |
| D-11 | Neither the theme nor reduced motion follows the system. JavaFX can tell the colour scheme from version 22 and reduced motion from 24, which needs JDK 22 | A dark desktop gets a light window at the first start; both can be chosen in Settings | The minimum Java version rises (UI-24) |

## Privacy
Recipient numbers and text are personal data. Default is session-only memory; persistence is opt-in, minimized (masked destination, no body). The author is not claiming compliance with RA 10173 or any other law; a qualified review would be needed before sharing the app beyond personal use.

## Costs
Live providers may bill per segment and per carrier; Sinyal only estimates parts and never promises price or reachability.
