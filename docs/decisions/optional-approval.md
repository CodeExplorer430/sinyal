# Decision: optional round approved, phase 1 approved

2026-12-27, by the owner and reviewer.

- The optional round is accepted. `optional-round` becomes `main` and is pushed.
- The push of `main`, the tag `classic-b2` and the round branches was approved and done on the same day. GitHub had stopped it because of an invented test value; the owner allowed that value there ("used in tests").
- Phase 1 of the [roadmap](../roadmap.md), SQLite and contacts, may start. This includes the library `sqlite-jdbc` and local commits. It does not include a push, a pull request, a hosted run, an SMS or real credentials.

Decided for phase 1:
- **Encryption:** none of our own. The database is private to the user's account; the guide recommends an encrypted disk. Looked at again together with saved passwords.
- **History:** keeps masked numbers and a link to the contact. Deleting the contact removes the link.
- **Consent missing:** a warning, no refusal, for a message to one person. Bulk sending in phase 2 will require consent.
- **Filipino interface and saved passwords:** not in phase 1.
