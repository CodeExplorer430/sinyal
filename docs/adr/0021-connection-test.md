# ADR 0021: "Test connection" asks the provider one fixed question that cannot send

Status: accepted for the repair round, 2026-12-25 (audit item REQ-05). Adds to ADR 0009, 0013 and 0014.

## Context
Until now the first contact with a provider was the first live message. A wrong token showed only there, after live sending was on and a number was allowed. A test must not become a second way to send, to leak a credential, or to make Sinyal look more certain than it is.

## Decision
`ConnectionTest` holds the whole list of allowed requests, one per provider type:

| Provider | Request | Credentials | Taken as accepted | Source, read 2026-12-25 |
|---|---|---|---|---|
| Twilio | `GET https://api.twilio.com/2010-04-01/Accounts/{Sid}.json` | Basic | 200 with the same account SID | [Account resource](https://www.twilio.com/docs/iam/api/account) |
| Vonage | `GET https://rest.nexmo.com/account/get-balance` | Basic | 200 with a number as `value` | [Account API](https://developer.vonage.com/en/api/account) |

- **Nothing typed becomes a path**, apart from the Account SID, whose form is checked. Both hosts are fixed in the code. Both requests are GETs without a body, so they carry no recipient and no text.
- **Same rules as sending:** the settings and, for a type with an address of its own, trust are checked before any credential is read, no redirect, bounded answer, a deadline of 15 seconds, saved settings only, and only in the build that can send (ADR 0014).
- **`SendService` runs it** in the single place that a send takes. A send and a test exclude each other, and neither waits in a queue. Closing the window interrupts a test without a question.
- **It asks first** and names the server and the credentials that go there. Cancel contacts nobody. It never runs by itself.
- **It changes nothing:** no arming, no allowed number, no history, no file, no "last used". The result stays on the form until the settings or credentials change or another provider is opened. If that happens while the test runs, the answer is dropped without a word.
- **Words are fixed.** An accepted answer says that it does not prove that messages can be sent. Balance, account data and provider text are never shown. Twilio's answer contains the account's token; it is read for the SID and then forgotten.

## Not tested
- **Gammu** is a program on this computer, so there is nothing to connect to.
- **SMS Gateway for Android:** its [page about the local server](https://docs.sms-gate.app/getting-started/local-server/) names only the request that sends. Its [health check](https://docs.sms-gate.app/features/health/) describes the phone and is not documented as a check of the password.
- **Jasmin** was planned and dropped. Its [documentation](https://docs.jasminsms.com/en/latest/apis/http/index.html) names GET and POST for `/balance`, but its source (0.10.13, 0.11.1 and master, `endpoints/balance.py`) answers GET only. A GET would put the password in the address, where servers and proxies log it. `/ping` checks no credentials, so it would prove only that a server answers. This was read in the source on 2026-12-25, not tried on a server.

## Limits
- Twilio answers test credentials with 403 here, even when they are right ([its page](https://www.twilio.com/docs/iam/test-credentials)). Sinyal says so.
- The pages name no cost for these requests. That is all the question claims.
- Tested with loopback servers and doubles only, never against a real service.
