# ADR 0018: A send that may have gone out is remembered until Sinyal closes

Status: accepted by the owner on 2026-12-24 (audit finding R3).

## Context
Sinyal warned before an identical resend after an UNKNOWN outcome, but it remembered only the last outcome. Any later send, even a simulated one or a refused one, made it forget. The message could then be sent twice without a warning.

## Decision
- Every live send that ends UNKNOWN is remembered for the session. Nothing removes an entry: Sinyal cannot learn what became of it.
- An entry is a hash of number and text under a random key made at start. Neither can be read back from it, and it is never written to disk or logged.
- **The provider is not part of it.** The same text can reach the same person twice through two providers. The price is one extra warning when the first send never went out.
- 1000 entries fit. If one more does not, every live send of that session warns, because Sinyal can no longer tell.
- It is a warning in the question that every live send asks anyway. Sinyal still never sends again by itself.

## Limits
- A text that differs in one character is another message and does not warn. Warning about any text to the same number was rejected: it would fire on normal follow-ups and be ignored.
- After a restart nothing is remembered. History still shows the UNKNOWN result, with a masked number and without the text.
