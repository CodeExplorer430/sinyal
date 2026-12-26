# ADR 0015: What each outcome claims, and the evidence it needs

Status: accepted for the B1 audit remediation (SIN-03, SIN-04, SIN-07, SIN-09). Amended by [ADR 0018](0018-unresolved-sends.md), [ADR 0020](0020-quitting-during-a-live-send.md) and [ADR 0023](0023-not-confirmed.md): on screen UNKNOWN is called "Not confirmed" and says why.

## Decision
| Outcome | Claim | Evidence required |
|---|---|---|
| UNAVAILABLE | Nothing was submitted. Certain. | Refused before dispatch, no connection, the program never started, or a documented "not accepted" reply for the whole message |
| REJECTED | The provider explicitly refused. | A documented refusal code or text for the whole message |
| ACCEPTED / QUEUED | The provider took it. Never "delivered". | Every part has the documented success status and a well-formed ID |
| UNKNOWN | It may or may not have gone. | Everything else after dispatch: timeouts, interruptions, truncated or unreadable replies, mixed or contradictory parts, undocumented statuses |

- A message with one accepted part and one refused part is UNKNOWN, because sending it again could repeat the accepted part.
- Provider text and unrecognized codes are never shown; wording is fixed. One exception since 2026-12-26 (PROV-19): the numeric code in a refusal by Twilio, see below.
- There is no retry and no failover for any outcome. An UNKNOWN live send is remembered for the session (ADR 0018).
- HTTP 408 is judged before any provider-specific rule, so no option, such as a chosen SIM, can turn a timeout into a refusal.
- Overview counts attempts. Only ACCEPTED and QUEUED count as taken by a provider, and part numbers are labelled estimates.

## Provider specifics (public documentation read 2026-12-23)
- Vonage: `message-count` must equal the number of entries; success needs status `"0"` and a `message-id`. Status 5 (internal error) is UNKNOWN. How a part-failed multipart reply looks is not documented, so mixed replies stay UNKNOWN.
- Gammu: only exit 1 or 2 with the program's own "Failed to create message" or "Failed to read config" text proves nothing was written. Exit 3 can leave some parts in a file-based outbox.
- Twilio: `sid` is `SM` or `MM` plus 32 hex digits. Jasmin: exactly `Success "<uuid>"`. Android gateway: a string `id` of at most 36 characters and a documented `state`.

Amended 2026-12-26 (PROV-05, PROV-19):
- Jasmin answers 403 for wrong credentials, a rate limit and a failed charge, and 412 when no route fits and when no connector is available ([errors.py](https://github.com/jookies/jasmin/blob/master/jasmin/protocols/http/errors.py)). Both stay REJECTED; the words name every reason instead of guessing one.
- Twilio's refusal is JSON with an optional number `code` ([Twilio's response](https://www.twilio.com/docs/usage/twilios-response)). Sinyal adds it as "Twilio code 21211" when it is written as a plain whole number of 4 to 6 digits, and nothing else of the reply. The code never changes the outcome: that comes from the HTTP status alone. For six codes Sinyal adds a meaning in its own words, after [Twilio's error dictionary](https://www.twilio.com/docs/api/errors): 21211, 21408, 21606, 21610, 21612, 21614. Any other code stands alone.
