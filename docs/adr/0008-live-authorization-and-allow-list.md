# ADR 0008: Live authorization bound to one request, plus a session-only allow-list

Status: accepted for B1 closeout (Miguel's decision 1). Supersedes the "masked destination confirmation" deviation in the B1 register. Amended below: the number is masked first, and every saved edit raises the revision.

## Context
B1 gated live sending with a boolean `liveConfirmed` on the request. Nothing tied the confirmation to the exact body, number or profile state, and no list of permitted destinations existed. A stored list would persist full numbers, which SYN-06 forbids.

## Decision
- `LiveMode` owns the live session: a random session id (new on every arm), the destination allow-list, and a ledger of single-use authorizations.
- The allow-list is memory-only. Key: profile id, profile revision (an in-memory counter bumped on every edit that is not cosmetic), full canonical number. Empty means live is denied. The operator adds, reviews, removes and clears explicitly. Sending never enrols a number.
- The confirmation dialog shows the full canonical number and every field that changes what is sent. Accepting issues one `SendAuthorization` over a fingerprint of: body, number, profile id and revision, endpoint origin, sender, SIM or routing options, estimated parts, session id.
- `SendService.dispatch` recomputes the fingerprint from the request and the current profile state, consumes the authorization atomically, and checks the allow-list, all before any gateway or transport is touched. Any mismatch returns UNAVAILABLE with nothing sent.
- Everything is revoked on disarm, profile switch, profile edit, reset, allow-list change and exit.

## Consequences
The same checks hold for direct `SendService` callers. Fingerprints and numbers exist only in memory and are never logged (`toString` redacts). The cost is one extra panel in Settings and one extra reason a send can be refused.

## Amendment, 2026-12-23 (audit SIN-10)
- The confirmation shows the masked number by default. "Show full number" reveals it inside that dialog only. When another allowed number looks the same masked, the dialog says so. The authorization still binds the full canonical number.
- Correction, 2026-12-25: every saved edit of a profile raises its revision, a new name too. There is no "cosmetic" exception.
- In live mode Send stays disabled, with the reason written next to it, until the recipient is on the current list. The check inside `SendService` is unchanged and still decides.
