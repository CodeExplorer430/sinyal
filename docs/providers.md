# Providers: capability and verification matrix

Contracts were read from the vendors' public documentation on **2026-12-23**. They describe today's APIs. They are not evidence that the same API existed on 2024-01-26.

**Evidence labels.** *Simulated*: no provider involved. *Fixture-tested*: the adapter sends the request the documentation describes and maps the documented replies, against a throwaway loopback server or a fake process, with synthetic secrets. *Hardware-tested*: a person sent a real message with a real device or account and recorded it. **No provider here is hardware-tested**: no real service, modem, phone or account was ever contacted. A plan for doing that later, with your own accounts: [uat-plan.md](uat-plan.md).

Shared rules (all adapters): simulation at every start; saving never activates live; any change to the provider in use disarms live (list in `spec.md`); only the maintained build can send at all (ADR 0014); live sending also needs the destination on the session-only allowed list and one confirmation bound to that exact request (ADR 0008); the provider in use cannot be switched, edited, removed or reset while a send is in flight; no automatic retry, no failover; one deadline covers the whole call including the reply body (ADR 0013); UNAVAILABLE means it is certain that nothing was submitted, REJECTED means a documented refusal, and everything else after the request left is UNKNOWN (ADR 0015) and Sinyal warns before the same number and text go out again in this session, through whichever provider (ADR 0018); credentials never in URLs, logs, history or settings files; an environment variable is read only under the name Sinyal derives (`SINYAL_<PROFILE-ID>_<FIELD>`, ADR 0009), and then instead of a typed value, never besides it, and a self-hosted server must be trusted for the session before any credential is used with it; responses are capped at 64 KiB; redirects are not followed; TLS defaults are never relaxed; "accepted" or "queued" never means "delivered".

| | Simulator | Gammu SMSD | SMS Gateway for Android | Jasmin | Twilio | Vonage SMS |
|---|---|---|---|---|---|---|
| Transport | none | `gammu-smsd-inject` process (no shell) | HTTP `POST {base}/messages` JSON | HTTP `POST {base}/send` form | HTTPS `api.twilio.com/2010-04-01/Accounts/{sid}/Messages.json` form | HTTPS `rest.nexmo.com/sms/json` form |
| Auth | none | none (local queue) | Basic, user + password | username/password in the form body (Jasmin's documented form; protect the transport) | Basic, SID + token | Basic, key + secret |
| Endpoint rule | n/a | the operator approves the canonical executable and config per session; identity is re-checked before every send (ADR 0010) | https; plain http only for this computer (loopback), for example through a tunnel (`EndpointPolicy`, ADR 0013) | same | fixed host in code | fixed host in code |
| Success maps to | SIMULATED | exit 0 and "Written message with ID" together → QUEUED | 2xx with a text `id` (up to 36 characters) and a documented state that is not failed or cancelled → ACCEPTED | exactly `Success "<uuid>"` → QUEUED | 201 with a `SM…`/`MM…` SID, an expected state and no error code → ACCEPTED (`failed`, `undelivered`, `canceled` → REJECTED) | every part has `status` "0" and an ID, and the count matches → ACCEPTED |
| Failure maps to | scenario | could not start → UNAVAILABLE; exit 1 or 2 with Gammu's matching message → REJECTED; anything else after the start → UNKNOWN | 401/403/other 4xx → REJECTED; 429 → UNAVAILABLE; 408 (whichever SIM is chosen), 5xx → UNKNOWN | `Error "…"`, 403 (credentials, rate limit or balance), 412 (no route or connector) and other 4xx → REJECTED; 429 → UNAVAILABLE | 4xx → REJECTED with Twilio's own numeric code (ADR 0015); 429 → UNAVAILABLE | judged on the whole reply, **inside HTTP 200**: all parts throttled → UNAVAILABLE; all parts refused with a known status → REJECTED; mixed, incomplete, status "5" or unknown → UNKNOWN |
| Verified against | `SimulatorGatewayTest` | `GammuGatewayTest` (fake runner), `SystemProcessRunnerTest` | `GatewayContractTest` (loopback) | `GatewayContractTest` | `GatewayContractTest` | `GatewayContractTest` |
| Connection test (ADR 0021) | none | none: a program on this computer | none: no documented request proves the password without sending | `GET {REST API}/secure/balance`; without that address `GET /ping`, no credentials | `GET …/Accounts/{sid}.json`; test credentials get 403 | `GET rest.nexmo.com/account/get-balance` |
| Evidence label | simulated | fixture-tested | fixture-tested | fixture-tested | fixture-tested | fixture-tested |
| Real-service check | n/a | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED |
| Costs | none | SIM/carrier plan, queue retention in the SMSD store | carrier plan of the phone | upstream SMSC/route costs | per-segment charges; a trial account cannot send your own text | per-message charges |
| Needs | nothing | Gammu SMSD running with a configured modem | an Android phone running the app's local server on the same network or via a tunnel | a running Jasmin with an MT route/connector | account SID, auth token, and a sender: number, registered name, short code or Messaging Service SID | API key, secret, sender |
| Options | none | none; Sinyal always passes `-len 400` | optional SIM number (1 to 3, Advanced); empty omits `simNumber` | optional `priority` 0-3, `tags` and an approved-tags list (Advanced); unset values are omitted | | |
| Known limits | | process arguments (the number) are visible to other local users while it runs; body goes via stdin; same-user attackers can still race the check (ADR 0010) | needs app version 1.39.0 or later; an unusable SIM is found only after the 202; the docs do not say which modes support `simNumber`; Sinyal accepts 1-3 as the published schema does, sends exactly one request and never falls back to another SIM | `tags` format is not specified beyond one example (`1,702,9901`); Sinyal accepts up to 8 comma-separated numbers; tags influence server policy and do not guarantee a route; 412 "No route found" is shown as a rejection; the server takes 1 to 16 characters for username and password, though its documentation says 30, and answers 400 to longer ones (PROV-06, read in its source); Sinyal says so in the form and refuses nothing | | Never mixes with other Vonage products |

Documentation sources used (public pages): Gammu "Injecting messages", Jasmin "HTTP API", SMS Gateway for Android "Local server", Twilio "Message resource", Vonage "Send an SMS". `/message` against `/messages`, Twilio senders, Gammu lengths and Philippine rules: see the sections below.

### Closeout re-read, 2026-12-23
- **SMS Gateway for Android, Multi-SIM page** (<https://docs.sms-gate.app/features/multi-sim/>): "To send an SMS using a specific SIM card, provide the SIM number in the `simNumber` field of your request." Example value is an integer; the device-info table calls it "The SIM card number (1-based)". Not stated: the upper bound, which modes (local, cloud, private) honour it, and what an unusable SIM number returns. When omitted the device's own setting decides (OS default, round robin or random). Sinyal therefore treats "Device default" as an omitted field and never claims a chosen SIM exists. Page dates were shown unlabelled (May 7, 2026 / December 12, 2024).
- **Jasmin HTTP API** (<https://docs.jasminsms.com/en/latest/apis/http/index.html>, no version shown): `priority` is 0, 1, 2 or 3 (default 0); `tags` is text with the example `1,702,9901` ("will tag the routable to help interceptor or router enable specific business logics"); errors arrive as `Error "…"` with HTTP 400, 403 (authentication/authorization/charging), 412 (`No route found`) or 500. The routing and interception pages that define tag matching were not read.

### SMS Gateway for Android: `/message` or `/messages` (read 2026-12-24)
Read from the project's own source at its release tags (`WebService.kt`, `MessagesRoutes.kt`, `PostMessageRequest.kt` in [capcom6/android-sms-gateway](https://github.com/capcom6/android-sms-gateway), 169 tags) and from its cloud server ([android-sms-gateway/server](https://github.com/android-sms-gateway/server), `handlers/3rdparty.go`, main branch). Nothing was contacted or sent.

| App version | `POST /message` | `POST /messages` | Body with `textMessage`, as Sinyal sends it |
|---|---|---|---|
| before 1.2.0 | no | no | no |
| 1.2.0 to 1.27.2 | yes | no | no |
| 1.28.0 (2025-01-02) to 1.38.1 | yes | yes, same handler | no |
| 1.39.0 (2025-06-27) to 1.80.4 (2026-12-23) | yes | yes, same handler | **yes** |

- **Not a contradiction:** the phone app serves both paths with one handler. Its OpenAPI file lists only `/messages`, the newer name; its Local Server page still shows `/message` (read 2026-12-25).
- **Sinyal needs app version 1.39.0 or later**, because of the body, whichever path it uses.
- The cloud server also serves both, with the comment "remove after 2025-12-31" at `/message`. It was still there on the day of reading, but it can go at any time.
- The app answers 202 once the message is in its own queue. An unusable SIM shows up only after that, on the phone. "Accepted" therefore says nothing about the SIM.
- **Done in December 2026 (PROV-07), by the owner's decision:** Sinyal uses `/messages`. Every version that understands Sinyal's body already has it, so no version is lost, and one path stays one path: no fallback, no second request.

A real phone: NOT VERIFIED.

### Gammu: long texts (PROV-01, 2026-12-25)
`gammu-smsd-inject TEXT` without `-len` makes one single SMS in versions before 1.45.0. A longer text is cut (70 characters for Unicode, 160 for GSM-7) and the program still reports success. Its [manual](https://raw.githubusercontent.com/gammu/gammu/1.42.0/docs/manual/smsd/inject.rst) gives `-len 400` for long texts, so Sinyal always passes that. Tried in a throwaway container without a modem: Gammu 1.42.0 kept 1 part of an 80-character Unicode text without the option and 2 parts with it. With a real modem: NOT VERIFIED.

### Twilio: which senders Sinyal accepts (PROV-03, read 2026-12-25)
| Sender | Rule in Sinyal | Source |
|---|---|---|
| Number | `+` and 8 to 15 digits | [Message resource](https://www.twilio.com/docs/messaging/api/message-resource) |
| Name | up to 11 letters, digits, spaces or `+ - _ &`, with at least one letter | [AlphaSender resource](https://www.twilio.com/docs/messaging/api/alphasender-resource): these characters, 11 at most, not only numbers. [International guide](https://www.twilio.com/docs/messaging/guides/sending-international-sms-guide): the same signs; `.` only in some countries, so Sinyal leaves it out |
| Short code | 3 to 7 digits | the same guide and the [glossary](https://www.twilio.com/docs/glossary/what-is-a-short-code) |
| Messaging Service SID | `MG` and 32 hex digits; goes into its own field, everything else into `From` | Message resource |

Twilio's pages differ: its [glossary](https://www.twilio.com/docs/glossary/what-alphanumeric-sender-id) and the page of error 21212 name letters and digits (the glossary also spaces) without the signs. Sinyal takes the wider rule and lets Twilio refuse. Whether a sender belongs to your account or is registered cannot be checked here.

### Philippine networks: names and links (PROV-04, read 2026-12-25)
- [Twilio's page for the Philippines](https://www.twilio.com/en-us/guidelines/ph/sms): sender names must be registered, unregistered ones are blocked since 2025-04-07; foreign numbers are not supported as senders, and Twilio offers no short codes there; a text with a link arrives only from a registered name and with a registered link; shortened links are not allowed.
- The order of the National Telecommunications Commission behind the blocking of links was not read, only news reports about it. Globe's own page about it refused the request (HTTP 403).

Sinyal shows a hint for a text with a link to a `+63` number. It never blocks the send, and it can miss an unusual link.

## Where each contract lives

| Provider | Code | Tests |
|---|---|---|
| Simulator | `provider/SimulatorGateway` | `SimulatorGatewayTest` |
| Gammu | `provider/GammuGateway`, `net/ProcessTrust`, `net/SystemProcessRunner` | `GammuGatewayTest`, `ProcessTrustTest` |
| Android gateway | `provider/AndroidGateway` | `GatewayContractTest`, `ProviderOptionsTest` |
| Jasmin | `provider/JasminGateway` | `GatewayContractTest`, `ProviderOptionsTest` |
| Twilio | `provider/TwilioGateway` | `GatewayContractTest` |
| Vonage | `provider/VonageGateway` | `GatewayContractTest` |
| Connection test | `provider/ConnectionTest`, `provider/SendService` | `ConnectionTestTest`, `ConnectionTestFlowTest` |
| The four HTTP providers against every failed answer | as above | `FailureTableTest`, `OutcomeEvidenceTest` |
| HTTP seam, endpoint rules | `net/JdkHttpTransport`, `net/EndpointPolicy` | `JdkHttpTransportTest`, `EndpointPolicyTest` |
| Live arming, allowed destinations, bound authorization | `provider/LiveMode`, `provider/DestinationAllowList`, `provider/SendService` | `LiveModeTest`, `SendServiceTest`, `LiveSafetyFlowTest` |
| Credential references, origin trust | `provider/SecretStore`, `provider/ProviderField`, `config/ProfileBook` | `ConfigTest`, `LiveSafetyFlowTest` |
| Zero outbound traffic from tests | | `NoNetworkTest` (proxy tripwire) |
