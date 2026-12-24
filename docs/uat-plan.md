# Optional live check (for a person, not for tests or agents)

Nothing in this file has been done. It exists so that "hardware-tested" in `providers.md` can one day mean something. Every step uses **your own** account, device and number, costs money, and needs your own decision at that moment. No agent, script or CI job may run it.

**Before you start:** maintained build only; a fresh data folder (`--data-dir`); one recipient, your own second number, with that person's consent if it is not yours; know the price per message; a way to see the provider's own log.

For each provider, one at a time:

| Step | Write down |
|---|---|
| 1. Set up the profile, press Check settings | Which fields were unclear |
| 2. Try to send before enabling live sending, then before allowing the number | Both must be blocked, with a reason |
| 3. Allow your number, send one short GSM-7 text | Sinyal's outcome, the provider's log entry, whether it arrived |
| 4. Send one message with an emoji | Same, and the number of parts billed against the estimate |
| 5. Break one thing on purpose (wrong secret, then server stopped) | Sinyal must say rejected or unavailable, and the provider's log must show nothing sent |
| 6. While a slow send runs, try to switch, edit and remove that provider | All refused; turning live sending off works; one history entry |
| 7. Quit, start again | Live sending must be off, the list and secrets gone |

Extra: **Android** the app version (1.39.0 or later is needed) and what the phone shows for an absent SIM number after Sinyal said accepted; **Gammu** exit codes and messages of your version; **Jasmin** a tag your router does not know; **Twilio, Vonage** trial-account limits.

Record provider, app or API version, date and result in `providers.md`, never the number, the text or a credential. One provider passing says nothing about the others.
