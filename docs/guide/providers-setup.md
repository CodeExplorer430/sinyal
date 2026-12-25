# Setting up each provider

Everything below is for **your own accounts and devices**. Sinyal never creates accounts, never sends anything on startup, and starts every launch in the simulator. Read `providers.md` for what is and is not verified (live use of every external provider is NOT VERIFIED).

General steps for all providers: Settings, SMS providers, **Add provider**, fill the form, **Check settings** (local checks only: it proves the fields look right, not that the service works), **Save changes**, **Use this provider**, add each number you may send to under **Allowed destinations**, then **Enable live sending…** when you are ready. The switch refuses while something is missing (a setting, a credential, the trusted server, the approved Gammu command) and names it; **Check settings** shows the same list. Live sending needs an allowed number: with an empty list it stays blocked. The list and the live switch are kept in memory only; they empty whenever you switch, edit or remove a provider, forget credentials, turn live off, or restart. Theme, text size and history settings do not touch them. You are asked before every live send, and the question shows every option that changes where the message goes. The number is masked there; tick **Show full number** to check it.

Secrets: type them into the password field (kept in memory for this session only, never written to disk) **or** tick "Read it from an environment variable instead". Sinyal fixes the variable name itself (for example `SINYAL_P_1A2B3C4D_AUTH_TOKEN`, shown in the form) and reads only that one; you cannot type another name. **It is one or the other:** saving with the option ticked wipes the typed value, and if the variable is missing nothing is sent. The line "In use:" under the field says which source counts now and what Save will change. Before December 2026 a typed value won even with the option ticked; if you relied on that, untick it and type the value again. Profiles saved by an older version that used a custom name are marked "set up the credentials again", and the old name is never read. For a self-hosted server (Android, Jasmin), Sinyal asks you to trust the server address once per session before any credential is used with it.

## Gammu SMSD (local modem)
You need Gammu with `gammu-smsd` running and a working modem and SIM. Sinyal runs `gammu-smsd-inject` (path you set) and passes the message on stdin; success means *queued* in the SMSD store, not sent. Before anything runs you must press **Approve this command…** and confirm the exact program and config file shown; Sinyal re-checks that they are unchanged before every send and refuses otherwise. Use a full path or a bare name found on PATH (on Windows with its ending: `gammu-smsd-inject.exe`), files not writable by group or others, and a config you or root own. Keep the config on a normal local disk: where the system cannot say who owns it, Sinyal refuses it. Costs: your SIM plan. Note: the recipient's number is visible in the process arguments to other local users while the command runs.

## SMS Gateway for Android
Run the app's local server on an Android phone. Sinyal sends the username and password with every request, so it accepts plain `http://` only for this computer. Two ways to connect:
- **USB tunnel (simplest):** `adb forward tcp:8080 tcp:8080`, then use `http://127.0.0.1:8080`. For a remote host, `ssh -L 8080:<phone>:8080 <host>` does the same; the part between that host and the phone is then not encrypted.
- **HTTPS:** an `https://` address in front of the phone whose certificate Java already trusts. Sinyal has no setting to trust a private certificate or to skip the check.

A profile saved earlier with `http://192.168…` is kept but cannot be used until you change the address. Username and password are those shown in the app. Costs: the phone's carrier plan. A reply with an `id` means the phone accepted it. Under **Advanced options** you can pick a SIM by number (counted from 1); leave it empty for the phone's own setting. Sinyal cannot check that the SIM exists and never switches to another one.

## Jasmin
Needs a running Jasmin gateway with an MT route and connector. Base URL is the HTTP API (for example `http://127.0.0.1:1401`). Jasmin's HTTP API takes the username and password in the request body, so a server on another computer needs `https://` (a TLS proxy in front of Jasmin) or an SSH tunnel to a loopback address. Success means queued at Jasmin. Under **Advanced options**: optional priority 0-3 and routing tags (numbers separated by commas) that your server's policy may use; if your deployment accepts only some tags, list them under "Approved tags" and Sinyal refuses any other.

## Twilio
Account SID, auth token (typed or from the environment variable), and a sender: a number, a registered name (up to 11 characters), a short code or a Messaging Service SID. For Philippine numbers read "Philippines" below. **Start with Twilio's test credentials** and `+15005550006` as sender: nothing is sent and nothing is charged (steps: [uat-plan.md](../uat-plan.md)). A trial account does not work with Sinyal: it allows only Twilio's own texts, and the Philippines is not on its list. Real messages need a paid account and a registered sender, and cost per segment. `ACCEPTED` means Twilio created the message resource; it is not delivery.

## Vonage SMS
API key, API secret, sender. The sender field starts empty: enter a number or a name that is registered for you. Vonage can report an error inside an HTTP 200 reply; Sinyal reads the per-message status. Costs per message.

## Philippines
Read this before you pay for messages to `+63` numbers. Rules change, so check them with your provider.

- **Sender names must be registered.** Twilio says that since 7 April 2025 messages with an unregistered name are blocked, that names with TEST, MESSAGE or SMS in them are refused, and that foreign numbers do not work as senders. Registration goes through your provider and takes about two weeks. Ask Vonage for its own rules; do not invent a name.
- **Links are often blocked.** Twilio delivers a text with a link only from a registered name and only when the link is registered too; shortened links are not allowed. Compose shows a hint when a text to a Philippine number seems to have a link. It is only a hint: you can still send.
- **A blocked message can still say "Accepted" or "Queued" in Sinyal, and it can still cost money.** Those words mean that the provider took the message. The network decides later, and Sinyal does not learn what it decided. Look into your provider's own log.
- A message from your own SIM (Gammu, Android) needs no registered name, but networks may block links in it as well.

Source: [Twilio, SMS guidelines for the Philippines](https://www.twilio.com/en-us/guidelines/ph/sms), read on 2026-12-25; more in [providers.md](../providers.md).

## Switching and failure
There is no automatic retry and no failover. If a result is "Unknown outcome" the message may or may not have been sent; check with the provider before sending the same text again. Sinyal warns you as long as it stays open, also when you choose another provider; after a restart it no longer knows. A changed text counts as a new message.
