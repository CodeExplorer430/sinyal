# ADR 0010: Operator-approved process identity for Gammu

Status: accepted for B1 closeout (decision 3).

## Context
The Gammu adapter ran whatever executable path the settings file named, with the parent's full environment. A settings file is input, not authorization to execute.

## Decision
- The operator approves, per session, one canonical executable and one canonical config file. Approval records canonical path, file key, size, modification time and an in-memory SHA-256 of the executable.
- Executable: absolute canonical path, regular file, executable, not group- or world-writable. A bare name is resolved once from PATH at approval time and the result is shown. Config: regular file owned by the current user, not group- or world-writable.
- Identity is rechecked at every use. Missing, changed, redirected (symlink target changed) or unapproved means UNAVAILABLE and nothing runs.
- Fixed argument vector, message on stdin, child environment cleared to a fixed minimal map.

## Limits (documented, not solved)
Same-user attackers can still act between the check and the process start (time-of-check/time-of-use), and a trusted executable can itself be malicious. This is hardening, not a sandbox. Windows ACL checks are NOT VERIFIED.

## Amendment, 2026-12-23 (audit SIN-04)
"Could not be started" is used only when the program really did not start. Anything that goes wrong afterwards (interruption, timeout, incomplete input, unexpected exit) is UNKNOWN. See ADR 0015.

Amended for B2: the config's owner is compared as an account, not as text. Windows reports owners as `MACHINE\user`, so the old comparison refused every config there. The local Administrators group counts like root. An account that cannot be looked up is refused.

Amended after the B2 review: an owner that cannot be verified is a refusal too. Before, a file system that names no owner, or an error while asking, skipped the check, so the rule "owned by the current user" was silently not applied. Consequence: a config on such a file system (some network, FAT or archive mounts) cannot be used; keep it on a normal local disk. A profile without a config path has no owner to check.
