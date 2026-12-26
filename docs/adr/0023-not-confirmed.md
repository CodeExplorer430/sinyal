# ADR 0023: "Not confirmed" says why, and closing can wait for the answer

Status: accepted, 2026-12-26 (OWN-1). Replaces the wording and the two-way question of ADR 0020. The meaning of UNKNOWN in ADR 0015 stays.

## Context
Sometimes nobody can say whether a message went out: no answer came, the answer made no sense, or Sinyal was closed in between. Sinyal called that "Unknown outcome". That is true and useless: the reader learns neither what happened nor what to do. Most such entries were also avoidable, because the usual reason was closing a few seconds too early.

## Decision
- **Fewer of them.** The question while a live message is being sent offers "Close after the answer", "Close now" and Cancel, which stays the default. Waiting ends with the provider's time limit: 15 seconds, or up to 60 for Gammu. If the provider took the message, Sinyal closes by itself, after the question about unsaved changes if there are any. Every other result keeps it open, with the result in view. A notice stands above every page while it waits; dismissing it, or Cancel at a further question, keeps Sinyal open.
- **One name for people:** "Not confirmed". No screen says "unknown" about a message.
- **Three facts with it,** in the result and, after a restart, in History under the selected entry: that the message may have been sent and why nobody knows; where to look it up for this provider; a short code.
- **The code** is one of `no-answer`, `unclear-answer`, `partly-taken`, `closed-early`, `ended-early` (`Unconfirmed`). It is saved as `why` beside the entry and never changes its meaning. Entries without it, or with one this version does not know, are read as before. The schema number stays 1, because an older Sinyal ignores the field.
- **An unsent text on Compose** counts as an unsaved change when closing. A text that was sent or simulated as it stands does not.
- In the code the status stays `UNKNOWN`. Only it carries a reason, and it always does.

## Where to look
| Provider | Place | Source, read 2026-12-26 |
|---|---|---|
| Twilio | Console, Monitor, Logs, Messaging | [Programmable Messaging Logs](https://www.twilio.com/docs/messaging/features/messaging-logs) |
| Vonage | API Dashboard, Monitor, Logs, SMS API Logs | [SMS API Logs](https://developer.vonage.com/en/dashboard/monitor/logs/sms-logs) |
| Jasmin | `messages.log` on the server | seen in Jasmin 0.11.0 |
| SMS Gateway for Android | message list of the app | its documentation; not tried |
| Gammu SMSD | outbox and sent folders | its documentation; not tried |

## Limits
- A killed process, a crash or a power cut still leaves nothing. The saved queue of phase 2 is the answer to that.
- Sinyal cannot look the message up by itself. That comes with delivery reports in phase 2.
