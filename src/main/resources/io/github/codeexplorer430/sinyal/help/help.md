<!-- Sinyal shows this file on its Help page: one line is one paragraph, "- " a point, "1. " a step. A provider's title is its name in the program. -->

## First steps
Sinyal starts with the local simulator. Nothing leaves this device until you set up a provider and turn live sending on.
1. Open Compose, enter a number and a message, and press "Simulate SMS". This costs nothing.
2. For real messages open Settings, "SMS providers", press "Add provider" and fill in the form. The parts below say what each provider needs.
3. Press "Check settings" and then "Save changes". The check looks at the fields only. It does not prove that the account works. For Twilio, Vonage and Jasmin (with the address of its REST API), "Test connection…" asks the provider once whether it accepts the saved credentials. It sends no message, and it does not prove that messages can be sent.
4. Press "Use this provider". Under "Allowed destinations" add each number you may send to.
5. Press "Enable live sending…". If something is missing, Sinyal names it. You are asked again before every message, because live sending can cost money.
After a restart Sinyal is in the simulator again. Compose then offers the provider you last sent with; accepting only selects it.
Live sending and the allowed numbers last for this session at most. They are also gone when you switch providers, edit the one in use, remove any, or forget credentials.
Passwords and tokens stay in memory until you close Sinyal. Instead of typing one, you can let Sinyal read it from the environment variable that the form names. Set the variable before you start Sinyal.

## Gammu SMSD
Sends through a modem and SIM card of your own. The cost is that of your phone plan.
1. Install Gammu and set up gammu-smsd with your modem, so that it runs.
2. In the form enter the command gammu-smsd-inject, or its full path. On Windows add the ending .exe. The config file is optional.
3. Save, then press "Approve this command…" and compare the program and the file that Sinyal shows. Sinyal checks before every send that they did not change.
- The program must not be writable by other users. The config file must belong to you or to the system and be on a normal local disk.
- "Queued" means that Gammu took the message, not that it was sent.
- While the command runs, other users of this computer can see the recipient's number.

## SMS Gateway for Android
Sends through your own Android phone with the app "SMS Gateway for Android". The cost is that of your phone plan.
1. Install version 1.39.0 or later of the app and start its local server. It shows a username and a password.
2. Connect the phone by USB and run: adb forward tcp:8080 tcp:8080 (adb belongs to the Android SDK Platform-Tools)
3. In the form enter http://127.0.0.1:8080, the username and the password. Save, and confirm that you trust this address.
- Without the cable you need an https address in front of the phone, with a certificate that Java trusts. Plain http works only for this computer, because the password goes with every message.
- "Advanced options" lets you choose the SIM card by its number. Empty means the phone's own setting.

## Jasmin
Sends through a Jasmin gateway that you run, with a route and a connector. What a message costs depends on the route.
1. In the form enter the address of the HTTP API, normally http://127.0.0.1:1401, and the username and password of a Jasmin user.
2. Save, and confirm that you trust this address.
- A gateway on another computer needs an https address or an SSH tunnel to this computer.
- "Queued" means that Jasmin took the message.
- Priority and routing tags are under "Advanced options". Leave them empty unless your gateway asks for them.

## Twilio Messages
Start with Twilio's test credentials. With them Twilio sends no message and charges nothing.
1. In the Twilio Console look for "Test credentials" under Account management, API keys & tokens. If there are none, stop. The live ones can cost money, and Sinyal cannot tell them apart.
2. In the form enter the test Account SID, the test Auth Token, and +15005550006 as sender.
3. Save, use the provider, allow your own number, turn live sending on and send. Sinyal should say "Accepted by provider", and no message arrives.
- "Test connection…" answers "Request refused" for test credentials, even when they are right. Twilio allows them for few things only.
- A trial account does not work with Sinyal: it allows only Twilio's own texts.
- Real messages need a paid account and a sender that Twilio registered for you: a number, a name, a short code or a Messaging Service SID. You pay for each part.

## Vonage SMS
1. Copy the API key and the API secret from your Vonage dashboard into the form.
2. Enter a sender that is registered for you: a number without +, or a name of up to 11 letters and digits.
- You pay for each message.

## Philippine numbers
- Twilio delivers to Philippine numbers only from a registered sender name. Foreign numbers do not work as senders. Ask Vonage for its own rules.
- Networks often block a message with a link.
- A blocked message can still say "Accepted" or "Queued" here, and it can still cost money. Look into your provider's own log.
- With your own SIM (Gammu, Android) you need no registered name.

## What the results mean
- Simulated: nothing left this device.
- Accepted or Queued: the provider took the message. Sinyal cannot see whether it arrived.
- Rejected: the provider refused the message.
- Unavailable: Sinyal is sure that the provider did not take the message.
- Not confirmed: the message may or may not have been sent. Select the entry in History to see why and where to look it up before you send it again.
Sinyal never sends a message a second time by itself and never changes to another provider.

## If something goes wrong
- "Something went wrong" means an error in Sinyal itself. If you were sending a message, look into History and at your provider before you send it again. If Sinyal behaves strangely afterwards, close it and start it again.
- Sinyal notes the time and the place in the program in error.log, in its data folder. Settings, Privacy opens that folder. There are at most three small files: error.log, error.1.log and error.2.log.
- They hold no numbers, texts, addresses or credentials, and Sinyal sends them to nobody. You can look at them and delete them at any time, best while Sinyal is closed.
- A second window on the same data folder writes no such file.
- If a file was damaged, Sinyal kept a copy of it in the data folder. "Delete leftover files" in Settings, Privacy lists those copies and deletes them after one question.

## Keys
On a Mac use Cmd instead of Ctrl.
- F1 on any page: this page. From a provider's form it opens the part about that provider. It does nothing while a question is open.
- Ctrl+1 to Ctrl+6: Overview, Compose, Templates, History, Settings, Help.
- Tab and Shift+Tab: next and previous field, also out of the message fields.
- Space: press the button that has the focus.
- Arrow keys: move in lists, filters, tabs and between the parts of this page.
- Ctrl+C in History: copy the selected entries. Shift or Ctrl with a click selects several.
- Enter or Esc in a question: Cancel. Nothing is sent or deleted by Enter alone.
- "Undo" after a deletion: Tab leads to it from the last button of the page. It stays for ten seconds, and longer while it has the focus.
- In the template list of Compose: type to search, Down to choose, Enter or one click to insert, Esc to close.
