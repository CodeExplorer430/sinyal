# ADR 0020: Quitting during a live send asks, and leaves one honest entry

Status: accepted for the repair round, 2026-12-25 (audit item UI-02). Adds to ADR 0015 and ADR 0018. Amended by [ADR 0023](0023-not-confirmed.md): the question has a third way, and the entry is called "Not confirmed" and says why.

## Context
Closing the window cancelled a running send without a word. The request could already be with the provider, but neither a result nor a history entry was kept. After a restart nothing warned against sending the same message again.

## Decision
- The close request asks when a **live** send is running: the message may already be on its way and cannot be recalled. Cancel is the default and keeps Sinyal open. A simulated send needs no question.
- The send goes on behind the question. If it ends there, its result counts and nothing else is recorded.
- Whoever quits leaves one entry. An answer that had arrived but was not shown yet is recorded as it is; otherwise the entry says UNKNOWN. It is recorded after the send thread has stopped and before the writer stops, and Sinyal tries to save it when saving is on. The question says "tries to keep it", because that write can still fail. When saving is off, the file is protected, or the last write failed and none has worked since, the question says that history is not saved right now.
- `CurrentSend` alone owns the running send and its entry, on the JavaFX thread. The late end of an interrupted send finds that its entry exists and does nothing.
- While one of the questions about closing is on screen, another close request asks nothing and closes nothing.

## Limits
- Ending the process from outside (kill, power loss, log-out by force) asks nothing and records nothing.
- With saving off, nothing survives the restart. The warning before a repeat (ADR 0018) also ends with the session.
