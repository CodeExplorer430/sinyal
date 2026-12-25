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
| Jasmin | `POST {base}/balance` | form body, because with GET the password would be in the address | 200 with `balance` and `sms_count` | [HTTP API](https://docs.jasminsms.com/en/latest/apis/http/index.html) |

- **Nothing typed becomes a path**, apart from the address prefix of a Jasmin server, which passes the same checks as for sending, and the Account SID, whose form is checked. The request carries no recipient and no text.
- **Same rules as sending:** address and trust before any credential is read, no redirect, bounded answer, a deadline of 15 seconds, saved settings only, and only in the build that can send (ADR 0014).
- **`SendService` runs it** in the single place that a send takes. A send and a test exclude each other, and neither waits in a queue. Closing the window interrupts a test without a question.
- **It asks first** and names the server and the credentials that go there. Cancel contacts nobody. It never runs by itself.
- **It changes nothing:** no arming, no allowed number, no history, no file, no "last used". The result stays on the form until the settings or credentials change. If they change while the test runs, the result is dropped.
- **Words are fixed.** An accepted answer says that it does not prove that messages can be sent. Balance, account data and provider text are never shown. Twilio's answer contains the account's token; it is read for the SID and then forgotten.

## Not tested
- **Gammu** is a program on this computer, so there is nothing to connect to.
- **SMS Gateway for Android:** its [page about the local server](https://docs.sms-gate.app/getting-started/local-server/) names only the request that sends. Its [health check](https://docs.sms-gate.app/features/health/) describes the phone and is not documented as a check of the password.
- Jasmin's `/ping` needs no credentials, so it would prove only that a server answers.

## Limits
- Twilio answers test credentials with 403 here, even when they are right ([its page](https://www.twilio.com/docs/iam/test-credentials)). Sinyal says so.
- Jasmin answers 400 when the user may not ask for the balance (seen in its source, `protocols/http`). Sinyal does not call that a wrong password.
- The pages name no cost for these requests. That is all the question claims.
- Tested with loopback servers and doubles only, never against a real service.
