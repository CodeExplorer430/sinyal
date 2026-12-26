# Privacy, costs, limitations and recovery

## What is stored, where
| Data | Default | If you opt in | Never |
|---|---|---|---|
| Settings (theme, motion, text size, history settings, profiles without secrets, size and position of the window, whether it fills the screen and whether the menu is collapsed, and the internal id of the provider a send was last started with) | user data folder, `settings.json` | | secrets, live mode, which provider is selected |
| Templates | `templates.json`, plain text (do not put secrets in them) | | |
| History | memory only, gone when Sinyal closes | `history.json`: an internal id, the time, provider name and type, **masked** number, number of parts, result and, if it was not confirmed, why (a short code), for 1-365 days then deleted, also while Sinyal stays open. Only sends made **after** you turn it on; earlier ones of the session are not added | full number, message text, credentials, raw provider replies |
| Unexpected errors | `error.log`, `error.1.log` and `error.2.log` in the user data folder, about 256 KB each, readable only by you: the time, the name of the thread, a fixed word, the class names of the errors and the places in the program | | the text of any error message, numbers, message text, provider names, addresses, credentials; nothing is sent anywhere |
| Secrets | session memory only | a boolean "read from environment" (the variable name is derived, never typed). Saved with it, the typed value is wiped | disk, logs, history, URLs |
| Allowed destinations, live state, approvals of a Gammu command, trusted server origins | session memory only | | disk, logs, history |
| Live sends that were not confirmed, to warn before a repeat | session memory only, as a hash that cannot be read back | | number, text, disk, logs |

On Linux and macOS every file Sinyal writes can be read and changed by you only, from its first byte. A data folder that Sinyal makes is yours alone too. A folder that was there before, for example one you name with `--data-dir`, keeps its rights: if others may write in it, they cannot read these files but can delete or replace them, so choose a private one. On Windows the rights of the user folder apply.

No accounts, no usage tracking, no sync. The Overview page counts your own history on this device; nothing about it is sent anywhere. Sinyal contacts a provider in two cases only: when you press Send with live sending on, to a destination on your allowed list, and when you press "Test connection" for Twilio, Vonage or Jasmin and confirm it. The test sends the credentials to that provider and asks about the account; for Jasmin without the address of its REST API it sends no credentials and only asks whether a Jasmin answers. Sinyal shows and keeps nothing of the answer except whether the credentials were accepted, and that only until you change the provider or close Sinyal (ADR 0021).

Each saved entry holds exactly those facts. The internal id is random and only tells entries apart; the type says which kind of provider it was, for example Twilio or the simulator.

A template is deleted without a question, also in the file. "Undo" in the message about it writes the same template again; after that message only a copy of the file helps.

You can delete one or several history entries (no question, but "Undo" for a few seconds), clear all (with confirmation), or switch persistence off (which deletes the file; this session's entries stay on screen until you close Sinyal and are not saved if you turn it on again). If a `history.json` is found while saving is off, Sinyal says so and leaves it alone. Turning saving on uses it again and deletes entries older than the limit in use; the notice names that limit. Clearing with saving off names such a file too. Choosing a shorter age limit first says how many saved entries that deletes and asks; later, entries that reach the limit go without a question. "Undo" puts entries back where they were, except those that have reached the limit since. An entry that was never saved is not saved by it either, nor is one whose saved history you deleted in the meantime. "Deleted" appears once the file on disk is changed; if that fails, a notice says so and Sinyal tries again.

**Copies you make are yours to look after.** "Copy" on a result and "Copy selected" in History put text on the clipboard, which other programs can read and which some systems keep or share between devices. "Export CSV…" writes what the filters show to a file you choose. Both hold the time, provider name, masked number, parts, result and the short reason code of a send that was not confirmed, never the full number or the message text. Sinyal does not track either: clearing history, the age limit and "Delete leftover files" do not touch them. In both, the masked number stands without its "+", and a text that a spreadsheet could take for a formula starts with an apostrophe.

"Open data folder" (Settings, Privacy) asks the file manager of your system to show the folder. "Copy path" copies where it is. "Delete leftover files…" lists the copies of damaged files, and a `history.json` from before while saving is off, and deletes them after one question. It takes nothing else and follows no links.

The id of the provider last used is there so that Compose can offer that provider after a start. Sinyal still starts in the simulator, and accepting the offer only selects the provider. Choosing a provider without sending saves nothing about it. Removing the provider or "Reset appearance and providers" deletes the id.

The window's place and the state of the menu are written once, when Sinyal ends. They are not written while there is a notice about the settings, so that this write cannot remove what the notice is about, and never by a window that saves nothing. At the start Sinyal checks them against the screens there are: if the title bar could not be reached, the window opens in its normal size in the middle. Numbers that no window can have are ignored without a notice. "Reset appearance and providers" leaves them as they are.

"Reset appearance and providers" (Settings, General) leaves history, its settings and templates alone. "Forget credentials" (Settings, Privacy) wipes typed credentials, saved or not, but cannot unset an environment variable. Java may keep copies of text in memory for a while, so no complete erasure is promised.

## Costs
Live providers may bill per segment and per carrier. Sinyal shows an estimate of parts and never promises a price or that a number is reachable. Multipart messages can cost more.

## Limitations (honest list)
- Live behaviour of all five external providers is NOT VERIFIED; loopback fixtures and a fake process runner were used, and for Jasmin a real server up to its own queue.
- A submitted message cannot be recalled. Closing Sinyal while a live message is being sent asks first. If you quit anyway, history gets one entry, normally "Not confirmed" with the reason. "Close after the answer" avoids that. After a restart it is there only if saving is on and that last write worked. If the process is killed, nothing is kept.
- The warning before a repeated send covers the same number and text, in this session only. A reworded text or a restart gets none; look into History and at your provider.
- Philippine 08 numbers: only 0813, 0817 and 0895 to 0898, as published in 2026 (ADR 0017). An accepted number may still not exist.
- Delivery is never confirmed. "Accepted" and "Queued" are the strongest words Sinyal uses.
- One recipient, one message, 160 characters; no bulk, scheduled or inbound messages.
- Live sending to a number needs that number on the session's allowed list. The list is lost when you turn live off, switch providers, change the one in use, remove any, forget credentials, reset providers or quit; that is on purpose.
- Gammu trust checks stop a changed or world-writable program or config, not an attacker who already runs as you (a check-then-run window remains). Windows file permissions for the same checks are NOT VERIFIED.
- Windows and macOS runs, installers, screen-reader use, are NOT VERIFIED; 125/150/200% scaling was checked on Linux only.
- Local data privacy law compliance (for example RA 10173) is not claimed.

## Recovery
- **"Something went wrong":** an error in Sinyal itself. Sinyal goes on where it can. `error.log` in the data folder says where in the program it happened. You can delete the three log files at any time, best while Sinyal is closed. If the log cannot be written, Sinyal works without it.
- **"Sinyal could not start":** the window names the reason if it is known, such as a folder name that the system does not allow. Without any display Java says so on the console.
- **Damaged file** (settings, templates, history): Sinyal moves it aside as `<name>.corrupt-<time>`, starts with defaults, and shows a notice. Nothing is deleted. JSON is read strictly, so a comment, single quotes or a repeated name added by hand count as damage too. **These copies stay until you delete them**: turning history off, clearing it or the age limit do not remove a `history.json.corrupt-…` file. "Delete leftover files…" in Settings, Privacy does; "Open data folder" there shows them, if you want to repair one.
- **Damaged entries** in a file that is otherwise fine (templates, history, the providers in `settings.json`): a notice says how many could not be used. Before Sinyal writes that file again it copies the whole file, unchanged, to `<name>.corrupt-<time>`; that copy can also hold entries that were too old. If the copy fails, the file is not written. Templates over the maximum of 200 count too; only a file edited by hand has them. History entries that are too old, or over the maximum of 1000, do not count: they go with the next save, without a copy. An earlier copy is never overwritten.
- **File from a newer Sinyal**, for example after going back to an older version: it is not damaged and stays where it is. Sinyal starts without it, writes nothing to it, and says so. Install the newer version again to use it.
- **File that cannot be read, or damaged and cannot be moved aside:** Sinyal leaves it alone in the same way. If the cause was short, for example a locked file, a restart is enough.
- **While a file is left alone**, what you change lasts for the session only. Closing then asks, but only if you changed something. One thing still removes such a file: clearing history or turning saving off, for `history.json`. The question before it says that entries you cannot see are deleted too, also when the file only holds damaged entries that were not copied yet.
- **"Address that is no longer allowed" notice after an update:** a provider used `http://` on your network. It is kept but blocked; Help (F1) in Sinyal has the two ways to connect.
- **Simulation-only build:** a build without the profile `maintained` cannot send and keeps its files in a separate `sinyal-replay` folder.
- **Full disk or read-only folder:** edits stay in memory for the session and a notice says they were not saved. The previous file is untouched because writes go to a temporary file and are moved into place.
- **"Already running":** only one Sinyal may use a data folder. Close the other one. A leftover `sinyal.lock` file is harmless.
- **Unknown age limit for history:** if `settings.json` cannot be used, or its limit is not a whole number from 1 to 365, Sinyal uses the longest one, 365 days, and says so. A shorter guess could delete entries. Only without a `settings.json`, as at the first start, the limit is 30 days.
- **Forgot a secret:** Sinyal cannot show one. Type it again, or choose the environment option and set the variable shown in the form before you start Sinyal. If the variable is missing, nothing is sent; a value typed earlier is not used instead.
- **"Set up the credentials again" notice after an update:** an older version stored a custom environment variable name. It was dropped and never read; enter the credential or choose the environment option, then save.
- **Where notices are:** above every page, one per subject (settings, templates, history, data folder). What was found at the start (a damaged, copied or newer file, an address that is no longer allowed) stays until you dismiss it. "Could not be saved" goes away by itself when a later save works, and comes back with the next save that fails. "Saved", "Added" and similar messages appear only after the write worked; a window that cannot save adds "for this session only".
- **A second window** cannot save anything, because the first one holds the data folder. It says so, and closing it asks if you changed something.
- **Edits in progress:** closing also names a template or a provider you are still editing. All of this is one question; only a live send has its own, which comes first. A message in Compose that was not sent counts too, because it is never saved; one that was sent or simulated as it stands does not.
- **Saves are queued:** settings, templates and history are written by a background writer. If a write fails you get a notice and the data stays in memory. When you close the window Sinyal tries once more for up to two seconds; if something is still not on disk it names the files and asks whether to stay open or quit without them.
