# Optional live check (for a person, not for tests or agents)

Nothing in this file has been done. It exists so that "hardware-tested" in `providers.md` can one day mean something. Every step uses **your own** account, device and number and needs your own decision at that moment. Every step except the first Twilio one costs money. No agent, script or CI job may run it.

**Before you start:** maintained build only; a fresh data folder (`--data-dir`); one recipient, your own second number, with that person's consent if it is not yours; know the price per message; a way to see the provider's own log.

## Twilio first: test credentials
They reach Twilio, but Twilio sends no message and charges nothing ([its page](https://www.twilio.com/docs/iam/test-credentials), read on 2026-12-25). A **trial account does not work for this**: it allows only Twilio's own texts and does not list the Philippines ([its page](https://www.twilio.com/docs/usage/trials), same day). Nobody has run these steps.

1. Twilio Console, Account management, API keys & tokens: look for **Test credentials**. If there are none, stop. Never use the live ones instead: Sinyal cannot tell them apart, and **live ones can cost money**.
2. In Sinyal add a Twilio provider with the **test** Account SID, the **test** Auth Token and `+15005550006` as sender. A Messaging Service SID (`MG…`) does not work here.
3. Compare the SID with the console once more. Check settings, Save changes (skip "Test connection": Twilio refuses it for test credentials), Use this provider, allow the numbers below, enable live sending, confirm each send.

| From | To | Sinyal should show | The Twilio code that Sinyal should show |
|---|---|---|---|
| `+15005550006` | your own number | Accepted by provider, and **no text arrives** | none, a test reply |
| `+15005550006` | `+15005550001` | Rejected | 21211 invalid number |
| `+15005550006` | `+15005550002` | Rejected | 21612 cannot be routed |
| `+15005550006` | `+15005550003` | Rejected | 21408 no permission for that country |
| `+15005550006` | `+15005550004` | Rejected | 21610 recipient is blocked |
| `+15005550006` | `+15005550009` | Rejected | 21614 cannot receive SMS |

4. Change one character of the token: Rejected, the credentials were refused.
5. Press Forget credentials, or remove the provider. The "Accepted" entry in History was a test; History does not mark it. Only the question before sending names the test sender.

This shows that Sinyal and Twilio understand each other. It says nothing about delivery. A real delivery test needs a **paid account and a registered sender**, and then the steps below.

## Every provider, with real messages
One at a time:

| Step | Write down |
|---|---|
| 1. Set up the profile, press Check settings, then Test connection where there is one | Which fields were unclear |
| 2. Try to send before enabling live sending, then before allowing the number | Both must be blocked, with a reason |
| 3. Allow your number, send one short GSM-7 text | Sinyal's outcome, the provider's log entry, whether it arrived |
| 4. Send one message with an emoji | Same, and the number of parts billed against the estimate |
| 5. Break one thing on purpose (wrong secret, then server stopped) | Sinyal must say rejected or unavailable, and the provider's log must show nothing sent |
| 6. While a slow send runs, try to switch, edit and remove that provider | All refused; turning live sending off works; one history entry |
| 7. Quit, start again | Live sending must be off, the list and secrets gone |

Extra: **Android** the app version (1.39.0 or later is needed) and what the phone shows for an absent SIM number after Sinyal said accepted; **Gammu** exit codes and messages of your version; **Jasmin** a tag your router does not know; **Twilio** only with a paid account and a registered sender; **Vonage** the limits of a new account.

Record provider, app or API version, date and result in `providers.md`, never the number, the text or a credential. One provider passing says nothing about the others.
