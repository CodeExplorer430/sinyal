# ADR 0004 — Settings and secrets

Status: accepted, applies from B1. B0 keeps settings in memory only.
Decision: Non-secret settings go to a per-user OS app-data directory as versioned JSON, written atomically (temp file + move) with owner-only permissions; a malformed file is set aside and defaults are used; a file from a newer version, or one that cannot be read or set aside, is left alone and not written in that session. Secrets are never written: password fields hold session-only values or name a fixed environment variable per provider. Every launch starts on the Local Simulator; the selection is not saved. Since the repair round (REQ-04) the id of the profile a send was last started with is saved, so that Compose can offer it. Accepting the offer selects the profile and nothing more; saving a profile never arms live mode, and any provider or sensitive change disarms it.
B0 state: `AppSettings` (applied) + `SettingsDraft` (edited) with a revision counter for stale-edit detection.
