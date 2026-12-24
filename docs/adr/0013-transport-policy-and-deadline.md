# ADR 0013: Encrypted transport outside loopback, and one deadline per call

Status: accepted for the B1 audit remediation (SIN-01, SIN-02). Replaces the "http on private networks" allowance.

## Context
Android and Jasmin authenticate every request. Plain http on a LAN shows the credentials, the number and the text to anyone on that network; trusting an origin does not encrypt anything. Separately, the request timeout ended when the response headers arrived, so a provider that stalled its body held the only send slot for as long as it liked.

## Decision
- `http://` is accepted only for loopback (`localhost`, `127.0.0.0/8`, `::1`). Everything else needs `https://` with normal certificate and host-name checks. There is no override.
- The rule is enforced when a profile is checked or saved, when trust is given, when live mode is armed, and again at dispatch, always before any credential or environment variable is read. A saved profile that breaks it is kept, flagged, and unusable until edited.
- One deadline covers connect, request, headers and body. When it passes, the exchange is cancelled and the outcome is UNKNOWN. Bodies are capped at 64 KiB while they stream.
- A certificate or host-name failure found by the client happens before the request is written, so it is reported as "nothing was sent".

## Consequences
Someone who used a phone at `http://192.168.x.x` must change it: either an `https://` address whose certificate the Java runtime trusts, or a loopback tunnel (`adb forward tcp:8080 tcp:8080` over USB, or `ssh -L`). Sinyal has no private-CA import; that would be a new feature.
