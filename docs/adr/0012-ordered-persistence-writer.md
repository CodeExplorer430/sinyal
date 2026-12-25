# ADR 0012: Ordered, bounded persistence writer

Status: accepted for B1 closeout. Amended: there are no generation numbers. Per file only the newest job waits, and it replaces the older one, also one that failed (`OrderedWriter`; CODE-01 in [spec.md](../spec.md)).

## Context
Settings, templates and history were saved synchronously from FX-thread listeners. Slow disks block the UI, and a later "opt out" could race an earlier queued write.

## Decision
One single-threaded bounded executor writes all files. Each file has a generation number; a write job carries the snapshot taken when it was queued and is skipped if a newer generation exists. Deleting or opting out bumps the generation and removes the file. On exit the writer drains with a timeout. Failures are reported to the UI thread as notices; the in-memory state stays authoritative for the session.

## Amendment, 2026-12-23 (audit SIN-11, SIN-12)
- The writer thread releases the data folder lock itself, after its last write. No write can follow the handover to another process, even when closing timed out.
- The writer knows which files have unsaved or failed work. Closing the window waits up to two seconds, then names those files and asks whether to keep Sinyal open or quit anyway. Files are replaced atomically, so quitting leaves the previous version intact.
- Turning history saving on is prospective: only sends recorded while it is on are written.
