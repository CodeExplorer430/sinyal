# Learning notes: one button press, and three exercises

## What happens when you press "Simulate SMS"
1. **View (FXML + CSS).** `compose.fxml` declares the button; `ComposeController.send()` is wired by `onAction`. The event arrives on the JavaFX Application Thread.
2. **Validation (domain).** `PhoneNumber.parse` and `MessageBody.validate` are plain Java with no JavaFX imports, so they are unit tested without a window. Errors appear inline next to the fields.
3. **Snapshot.** `SegmentEstimator` counts parts; the controller builds an immutable `SendRequest` (number, text, estimate, the *selected* profile). Later edits cannot change a send in flight.
4. **Service boundary.** `SendService.submit` takes the single in-flight slot (a second press is refused), wraps the call in a JavaFX `Task`, and runs it on one background thread, `sinyal-send`, so the window stays responsive.
5. **Safety gate.** `SendService.dispatch` refuses any non-simulator send unless `LiveMode` is armed for that profile, the number is on the allowed list **and** exactly this request was confirmed. The simulator needs neither.
6. **Gateway.** `ProviderRegistry` returns the `SmsGateway` for the profile type. The simulator returns a `SendOutcome` without any I/O. The other adapters build an HTTP request for the injected `HttpTransport`, or start a process through `ProcessRunner`.
7. **Outcome.** An exception becomes `UNKNOWN`; the reason never echoes URLs or numbers.
8. **Back to the UI.** `Task.setOnSucceeded` runs on the JavaFX thread: the status ladder and banner update, `AppContext.recordSend` stores a *masked* history entry, the button is enabled again.

Why the boundaries exist: the domain can be tested without a window; the transport can be replaced by a fake so tests never touch the network; the gate sits in the service so no screen can bypass it.

## Exercises (each stands alone)
1. **Add a template validation rule.** In `TemplateBook`, reject names that start with a space (today the space is silently removed). Write the failing test in `BooksTest` first, then the check. Look at how `PhoneNumber` returns a result instead of throwing.
2. **Add a fifth simulator scenario.** Add "slow success" to `SimulatorScenario` (it waits 2 seconds, then succeeds) and see the Compose progress bar. Hint: the wait belongs in the gateway, not the controller. Check the Settings combo box picks it up.
3. **Show the part count in History.** The `Parts` column already exists; add a tooltip that explains when a text needs more than one part, and that each part may cost money. The rule is not "over 160 characters": one part holds 160 units of the GSM-7 alphabet, where `€` counts as two, or only 70 units as soon as one character is outside that alphabet, and most emoji count as two. In a longer text each part holds 153 or 67. `SegmentEstimatorTest` has examples to check your wording against. Find where `StatusChip` sets accessible text and do the same for the column so a screen reader hears it.
