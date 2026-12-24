# Product

<!-- impeccable:product-schema 1 -->

<!-- Provenance: no interview was possible in this unattended session. Every fact below is taken from
docs/spec.md, README.md and the owner's instructions, or marked [inferred]. Confirm or correct on review. -->

## Platform

web

<!-- Impeccable only knows web/ios/android/adaptive. Sinyal is a native JavaFX desktop app (Windows, macOS, Linux):
no HTML, no WebView. Web-only checks (browser shot, first-viewport, detector) do not apply. -->

## Stack
Java 17, OpenJFX (FXML + JavaFX CSS), Maven. Decided by the owner, not delegated.

## Users
Miguel, a student (CCS 103) building and presenting an educational project. Secondary [inferred]: classmates and instructors who run it from source. They send single SMS messages to one recipient at a time, mostly through the offline simulator, occasionally through a self-hosted or commercial gateway they set up themselves.

## Product Purpose
A small, honest desktop client for sending one SMS at a time. Success is that a person can compose, check, simulate and (when deliberately armed) submit a message, and always understand what Sinyal actually knows: submitted, accepted, rejected or unknown. Sinyal never claims a message was delivered.

## Positioning
Most SMS tools show a green "sent". Sinyal's differentiator is truthful status: an offline simulator that is always the startup default, explicit live arming with a per-send confirmation, and a history that stores only masked, minimized facts.

## Operating Context
Local desktop, no server, no account. Settings and templates in a per-user data folder; credentials only in memory (or read from named environment variables). Tests and development never send real SMS.

## Capabilities and Constraints
Screens: Overview, Compose (default at startup), Templates, History, Settings (General, SMS providers, Messaging, Appearance, Privacy and storage, Advanced, About). Six providers: Simulator, Gammu SMSD, SMS Gateway for Android, Jasmin, Twilio, Vonage. Messages up to 160 characters, GSM-7 or Unicode segment estimates. Single-flight sending; no retries; no failover. Light, dark and classic themes; reduced-motion support.

## Brand Commitments
Name Sinyal. Logo and icon SVGs (src/main/resources/.../icons). Brand colours: midnight #1D144F, violet #5234C5, mist #EFECFF, mint #49F2BA. Tagline-free; plain, friendly Taglish-aware copy ("Kumusta!").

## Evidence on Hand
No real users, usage data or analytics exist. Overview shows only data computed from this machine's own history. Do not invent statistics, testimonials or delivery claims.

## Product Principles
1. Say only what is known: acceptance is not delivery.
2. Simulation first: every launch starts offline; going live is deliberate and reversible.
3. Minimal memory: store the least, mask the rest, never keep secrets or message text.
4. Native and keyboard-first: it should feel like a desktop tool, not a web page in a frame.
5. Explain failures with the next step, not a code.

## Accessibility & Inclusion
Keyboard operable throughout, visible focus, contrast at least 4.5:1 for text and 3:1 for UI, status never by colour alone, reduced-motion respected, text scales with larger font settings. Screen-reader support depends on platform assistive tech and is verified separately.
