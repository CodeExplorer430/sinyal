# ADR 0021: "Test connection" asks the provider one fixed question that cannot send

Status: accepted for the repair round, 2026-12-25 (audit item REQ-05). Amended on 2026-12-26: Jasmin has a test too (OWN-2). Adds to ADR 0009, 0013 and 0014.

## Context
Until now the first contact with a provider was the first live message. A wrong token showed only there, after live sending was on and a number was allowed. A test must not become a second way to send, to leak a credential, or to make Sinyal look more certain than it is.

## Decision
`ConnectionTest` holds the whole list of allowed requests, one per provider type:

| Provider | Request | Credentials | Taken as accepted | Source, read 2026-12-25 |
|---|---|---|---|---|
| Twilio | `GET https://api.twilio.com/2010-04-01/Accounts/{Sid}.json` | Basic | 200 with the same account SID | [Account resource](https://www.twilio.com/docs/iam/api/account) |
| Vonage | `GET https://rest.nexmo.com/account/get-balance` | Basic | 200 with a number as `value` | [Account API](https://developer.vonage.com/en/api/account) |
| Jasmin, with a REST API address | `GET {REST API address}/secure/balance` | Basic | 200 with `balance` and `sms_count` in `data` | [REST API](https://docs.jasminsms.com/en/latest/apis/rest/index.html), read 2026-12-26, and Jasmin 0.11.0 itself |
| Jasmin, without one | `GET {HTTP API address}/ping` | none | never: 200 with `Jasmin/PONG` only shows that a Jasmin answers | the same |

- **Nothing typed becomes a path**, apart from the Account SID, whose form is checked. The hosts of Twilio and Vonage are fixed in the code; Jasmin's addresses follow the rules for every typed address (ADR 0013). All requests are GETs without a body, so they carry no recipient and no text.
- **Same rules as sending:** the settings and, for a type with an address of its own, trust are checked before any credential is read, no redirect, bounded answer, a deadline of 15 seconds, saved settings only, and only in the build that can send (ADR 0014).
- **`SendService` runs it** in the single place that a send takes. A send and a test exclude each other, and neither waits in a queue. Closing the window interrupts a test without a question.
- **It asks first** and names the server and the credentials that go there. Cancel contacts nobody. It never runs by itself.
- **It changes nothing:** no arming, no allowed number, no history, no file, no "last used". The result stays on the form until the settings or credentials change or another provider is opened. If that happens while the test runs, the answer is dropped without a word.
- **Words are fixed.** An accepted answer says that it does not prove that messages can be sent. Balance, account data and provider text are never shown. Twilio's answer contains the account's token; it is read for the SID and then forgotten.

## Jasmin
Jasmin's HTTP API, which Sinyal sends through, has no safe question about a password. `/balance` takes it only in the address. `/send` takes it in the body, but looks at it only after the message is complete, so a test there would be a message. Jasmin's REST API is a second server of the same installation, normally on port 8080, and takes the password in the sign-in header. It is optional, and so is its address in Sinyal.

- **Trust covers both addresses.** A change of either ends it, and the question names both, because the password goes to both.
- **One cost, named before the test:** Jasmin's REST API hands the password on to the HTTP API inside the server as an address, and Jasmin normally writes that line to its own `http-accesslog.log`. Seen with Jasmin 0.11.0. It does the same for every use of its REST API. Who does not want that leaves the address empty and gets the plain "Jasmin answers", without a credential.
- **Refused before anybody is contacted:** a colon in the username or password. Jasmin's REST API splits the sign-in at every colon and fails.
- **Checked with a real Jasmin** in throwaway containers without a way to a phone network: `scripts/test-jasmin-container.sh`.

## Not tested
- **Gammu** is a program on this computer, so there is nothing to connect to.
- **SMS Gateway for Android:** its [page about the local server](https://docs.sms-gate.app/getting-started/local-server/) names only the request that sends. Its [health check](https://docs.sms-gate.app/features/health/) describes the phone and is not documented as a check of the password.

## Limits
- Twilio answers test credentials with 403 here, even when they are right ([its page](https://www.twilio.com/docs/iam/test-credentials)). Sinyal says so.
- The pages name no cost for these requests. That is all the question claims.
- Twilio and Vonage are tested with loopback servers and doubles only, never against the real service.
