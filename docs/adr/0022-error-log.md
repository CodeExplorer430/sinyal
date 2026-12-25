# ADR 0022: Unexpected errors give one message and a line in a small log without contents

Status: accepted for the repair round, 2026-12-25 (audit items CODE-06, BUILD-31). The owner chose the two libraries.

## Context
Nothing handled an error that nobody caught. It went to standard error, which a packaged program does not show: a button did nothing, or Sinyal vanished at the start, and nobody could say why. A log is the usual answer, but Sinyal handles numbers, texts and credentials, and the text of an exception can repeat any of them.

## Decision
- **Handler.** `UnexpectedErrors` is the default handler of every thread, the JavaFX thread included. It writes one entry and shows one plain message. One message is open at a time and none follows for ten seconds, so an error that repeats does not lock the user in. If the message cannot be shown, that is noted and nothing more is tried. A start that fails shows a window with the reason and ends with exit code 1.
- **Content.** Time, thread name, one of two fixed words, class names and stack frames, also of causes and suppressed exceptions. Never `getMessage()` or `toString()` of an exception. The message on screen says neither.
- **One writer.** Only `ErrorLog` may use a logger; a test forbids it elsewhere.
- **Libraries.** The interface is SLF4J 2.0.20, the writer Logback 1.6.10. `ErrorLog` makes a Logback context of its own in code. It never asks SLF4J for one, because that start-up would look for configuration files, a system property and services. No status output, no JMX, no network.
- **Files.** `error.log`, `error.1.log` and `error.2.log`, 256 KB each, in the data folder, with owner-only permissions set before the first byte. An entry has at most 40 frames per exception and 30 exceptions. The log is open only while this process holds the lock of the folder. Rotation is a few lines of ours: Logback's own policy reads a `%` in the name of the folder as a pattern.
- **Failures of the log** are swallowed. If a new file cannot be started, the log stops for good, so that no file grows without limit. A symbolic link under one of the three names is never followed: there is no log then. Without a log Sinyal works the same, the message says that no details were saved, and only the class name of the error goes to standard error.

## Limits
- Errors that Sinyal does catch, such as a failing provider call or a failing write, have their own words on screen and are not in the log.
- The packaged program carries no line numbers (`jlink --strip-debug`), so its entries name class and method only.
- If the toolkit cannot start, for example without a display, there is no window. Java writes that to the console.
- A process that is killed, or crashes in native code, leaves nothing here.
