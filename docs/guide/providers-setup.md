# Setting up each provider

The setup guide is inside Sinyal: open **Help**, press **F1**, or press "How to set this up" in a provider's form. Its text is the file [help.md](../../src/main/resources/io/github/codeexplorer430/sinyal/help/help.md), the only place where the steps are written. A test checks that every provider type has a part there.

This page keeps the background that the short text leaves out. What is and is not verified is in [providers.md](../providers.md): live use of every external provider is NOT VERIFIED.

## Live sending
The switch refuses while something is missing (a setting, a credential, the trusted server, the approved Gammu command) and names it. **Test connection…** (Twilio, Vonage, Jasmin) asks the provider once whether it accepts the saved credentials; it sends no message and does not turn anything on. **Check settings** shows the same list, and Overview counts it. With an empty list of allowed destinations live sending stays blocked. Theme, text size and history settings do not touch the list or the switch. The question before each send shows every option that changes where the message goes. The number is masked there; tick **Show full number** to check it.

## Credentials
- A password field or the environment variable, **one or the other**: saving with "Read it from an environment variable instead" ticked wipes the typed value, and if the variable is missing nothing is sent. The line "In use:" under the field says which source counts now and what Save will change.
- Sinyal fixes the variable name (for example `SINYAL_P_1A2B3C4D_AUTH_TOKEN`) and reads only that one.
- Before December 2026 a typed value won even with the option ticked. If you relied on that, untick it and type the value again. Profiles saved by an older version that used a custom name are marked "set up the credentials again", and the old name is never read.

## Gammu SMSD
Sinyal runs `gammu-smsd-inject` without a shell and passes the message on stdin. It checks again before every send that the approved program and config file are unchanged. The program may be a full path or a bare name found on PATH, and group and others must not be able to write to it. You or root must own the config. Where the system cannot say who owns it, Sinyal refuses it.

## SMS Gateway for Android
- Instead of USB, `ssh -L 8080:<phone>:8080 <host>` does the same through another host; the part between that host and the phone is then not encrypted.
- Sinyal has no setting to trust a private certificate or to skip the check.
- A profile saved earlier with `http://192.168…` is kept but cannot be used until you change the address.
- A reply with an `id` means the phone accepted the message. Sinyal cannot check that the chosen SIM exists and never switches to another one.

## Jasmin
The HTTP API takes the username and password in the request body. Priority is 0 to 3; tags are numbers separated by commas. If your deployment accepts only some tags, list them under "Approved tags" and Sinyal refuses any other.

- Jasmin takes 1 to 16 characters for the username and for the password. Its documentation speaks of 30, but the server refuses longer ones with HTTP 400. Sinyal does not check the length.
- HTTP 403 can mean a wrong username or password, a rate limit, or a balance that is too low. Jasmin's own log says which.

**Test connection** checks the username and password only with the address of Jasmin's REST API, a second server of the same installation (service `jasmin-restapi`, normally port 8080). Without it, Sinyal only asks whether a Jasmin answers. Good to know: when its REST API is used, Jasmin writes the password to its own access log on the server. Messages never go to the REST API.

## Twilio and Vonage
The steps with Twilio's test credentials, and what each test number answers, are in [uat-plan.md](../uat-plan.md). `ACCEPTED` means that Twilio created the message resource; it is not delivery. When Twilio refuses a message, Sinyal shows Twilio's own number, for example "Twilio code 21211"; look it up in [Twilio's error dictionary](https://www.twilio.com/docs/api/errors). The question before sending calls `+15005550006` "Twilio's test sender". Vonage can report an error inside an HTTP 200 reply; Sinyal reads the status of each message.

## Philippines
Rules change, so check them with your provider before you pay.

- Twilio says that since 7 April 2025 messages with an unregistered sender name are blocked, and that names with TEST, MESSAGE or SMS in them are refused. Registration goes through your provider and takes about two weeks.
- Twilio delivers a text with a link only from a registered name and only when the link is registered too; shortened links are not allowed. The hint in Compose is only a hint: you can still send.

Source: [Twilio, SMS guidelines for the Philippines](https://www.twilio.com/en-us/guidelines/ph/sms), read on 2026-12-25; more in [providers.md](../providers.md).

## "Not confirmed"
Nobody can say whether the message went out: no answer came, it made no sense, or Sinyal was closed before it came. Select the entry in History: it says why, where to look the message up at your provider, and a short code for a problem report.

Sinyal warns you before the same text goes to the same number again, as long as it stays open and also when you choose another provider. After a restart it no longer knows. A changed text counts as a new message.
