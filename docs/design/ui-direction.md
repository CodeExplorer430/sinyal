---
version: 1
slug: "docs-design-ui"
primary_target: "docs/design/ui"
related_targets: []
---

# Surface brief: Sinyal desktop UI (all six screens: Help was added in the repair round)

Mode: Operate (native JavaFX desktop). Build path: code-led (Operate). Platform note: not web; web-only tooling not used.
Audience: a student operating a personal SMS tool; job: compose, check, simulate or deliberately submit one SMS; read honest status.
Constraints: native JavaFX/FXML/CSS; 3 themes (light, dark, classic); reduced motion; 800x600 minimum; no external design services; no WebView.
Proof: demonstration data is synthetic and labelled; Overview shows only local history.
Open decisions: bundled typeface (system stack for now); platform-native menu bar on macOS.

## Direction contract

THESIS: The status ladder. Every send is shown on one ladder: Composed, Submitted, Accepted, then a permanently hollow "Delivery not confirmed" rung that Sinyal never fills. The refused category default: the green "Sent / Delivered" tick and the hero-metric dashboard.

OWN-WORLD: Midnight rail and ink, violet for the one primary action, mint only as the live/accepted signal, amber reserved for LIVE mode. Panels are flat with 1px hairlines and 12px radii (the owner's brief; small controls such as the mode band use 8px; CSS must use literals, see AGENTS.md); elevation only on floating things (dialogs, toasts, popovers). Simulated data is drawn with a diagonal hatch fill, real data solid. Icons are one authored 24px stroke set (SVG paths), never glyphs. Classic theme: grey, square (3px), no gradients or shadows.

STORY: The user opens Compose, sees at once whether this is simulation or live, writes a message and sees how it splits into parts, sends, and reads an outcome that says exactly what is known and what is not. Overview then shows the same ladder as counts over their own history.

FIRST VIEWPORT: Compose at 1040x720: a 72px-or-212px collapsible rail; a full-width mode band (neutral for simulation, amber for live) under the page title; two columns: left the recipient and message fields with a segment ruler beneath the text; right a "Before you send" panel (provider, encoding, parts, masked recipient, ladder preview). Primary action (Simulate SMS / Send SMS) bottom-right of the left column.

FORM: Operate app shell: persistent rail + page; panels not cards-in-cards; inline validation; confirmations as modal dialogs only for destructive or live actions. seed: none (unavailable) (existing brand world inherited; no concept tournament run).

FINISH: "unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance"
