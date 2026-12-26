# Design review (B1 and B2)

Method: the Impeccable skill (native-desktop adaptation, Operate mode) set the direction contract (`ui-direction.md`). Screens were rendered with synthetic data in three themes and four window sizes, plus state captures. An `impeccable-finish-reviewer` pass (read-only) reviewed about 15 of the 60 matrix renders against the contract before the state captures existed. No external design service (Stitch, Figma) was used and nothing left this machine. Web-only tooling (browser shot, detector, live mode) was skipped because this is not a web surface.

Before: `.tools/evidence/b0/` (16 images, B0 foundation). After: `.tools/evidence/b1-native-*`, `b1-maintained-final`, `b1-xephyr-final` (90 images per lane: 60 matrix + 30 states). **Everything under `.tools/evidence/` in this document is private, local evidence of the author: it is not in the repository.** The test classes `ScreenshotMatrixTest` and `StatesScreenshotTest` make the same kind of pictures from today's program in `target/screenshots/`.

## Findings and what was done

| # | Finding | Outcome |
|---|---|---|
| 1 | Simulated bar segments for rejected/timeout looked identical to real ones; "dashed" was not the contracted hatch | Fixed: diagonal-hatch gradients (`stage-sim*`), solid colours only for real submissions |
| 2 | "Unknown outcome" amber collided with LIVE amber | Fixed: new `-sy-unsure` token (slate blue) for UNKNOWN/UNAVAILABLE chips, ladder and bars; amber now means LIVE. Warning banners still use the warm tone; contrast tested |
| 3 | Classic theme kept round pills and dots | Fixed: square chips, dots and swatches |
| 4 | Truncated labels/buttons at 800x600 (Compose, Templates, dialogs, mode link) | Fixed with preferred-size minimums, wrapping button rows, wider dialogs |
| 5 | Overview chart and gateway grid clipped at 800 | Fixed: panels stack below 700 px; chart labelled "simulated and live"; day labels horizontal |
| 6 | Hollow shield icon low-contrast in the rail | Fixed |
| 7 | Content stretched to 1300 px at 1920 | Fixed: page capped at 1180 px, left-aligned |
| 8 | Panel radius 12 vs contract 8 | Kept 12: the owner's brief specifies 12 px radii and outranks the contract wording. Closeout: `ui-direction.md` now says 12 px (small controls 8 px) |
| 9 | Disabled buttons used opacity | Fixed: explicit colours |
| 10 | Settings tabs clipped at 800 | Fixed: tab renamed "Privacy", tighter padding |
| 11 | Mint used for nav selection | Fixed: mint is now only the accepted/signal colour |
| 12 | No evidence for live, outcome, dialog, empty, large-text states | Added `StatesScreenshotTest` (30 images) incl. a real confirmation dialog |

## Closeout pass (2026-12-23)
Captures re-taken on lane C in a nested display (`.tools/evidence/closeout/shots-c/`, 90 images, plus contact sheets), then the targeted `impeccable-finish-reviewer` pass over them. Material fixes made:

| # | Finding | Outcome |
|---|---|---|
| C1 | Overview chart title truncated | Fixed: wraps, min height is its preferred height |
| C2 | History Result chip clipped ("Simulated: unknown outcom...") | Fixed: wider Result column |
| C3 | Templates search prompt clipped; disabled-reason hint far from its buttons | Fixed: prompt "Search" with accessible text; hint in the action row |
| C4 | Settings, General was two banners and a reset button | Fixed: "current" panel (selected provider, live state, allowed destinations) and a separate "Start over" danger panel |
| C5 | Disabled Templates/History actions gave no reason | Fixed: hint label while disabled |
| C6 | Live band with an empty allow-list said "armed" without saying nothing can be sent | Fixed: explains it and where to add a destination |
| C7 | Rail "Collapse menu" and Compose fact labels clipped under large text | Fixed: wider rail under large text; fact column keeps its preferred width |
| C8 | Provider form buttons ("Check settings", "Discard changes", "Save changes") clipped beside the profile list | Fixed: wrapping rows, preferred-size minimums |
| C9 | Confirm dialog: the action button was the default | Fixed in `FxDialogs`: Cancel is default and focused (verified with a real `Alert` in `InteractionFlowTest`) |
| C10 | No capture of Allowed destinations, Android Advanced options, or the confirm dialog in dark and classic | Added to `StatesScreenshotTest` (bottom of provider form, Android advanced, dialog x 3 themes) |

Also verified: real 125 / 150 / 200 % output scale (`-Dglass.gtk.uiScale`, `ScaledLayoutTest`: no truncated single-line label outside tables on five screens, two themes, two sizes; screenshots in `target/screenshots-scaled`, copied to evidence).
Judged fine by review: General current-state panel, danger separation, live band copy, hatch versus solid bars in all themes, classic stays square and flat.
Reversed by the audit pass below: Send SMS stayed enabled with an empty allow-list.

## Audit pass (2026-12-24)
Focused refinement on lane C, nested display; no redesign.

| # | Finding | Outcome |
|---|---|---|
| A1 | The whole provider page scrolled, so the profile, server and live state left the screen (SIN-22) | Fixed summary panel; list and form scroll on their own; unsaved edits survive tab changes and trusting a server |
| A2 | Send could be pressed for a blocked number (SIN-10) | Disabled with the reason beside it and a link that opens the allowed list; the service still checks |
| A3 | The confirmation showed the full number (SIN-10) | Masked, with "Show full number" for that dialog only and a note when two allowed numbers look alike |
| A4 | Attempts were counted as submissions (SIN-09) | "Live attempts" with accepted or queued, rejected, unknown and not sent kept apart |
| A5 | A narrow History hid the result behind sideways scrolling (SIN-20) | Provider and Parts move to the line under the table for the selected row |
| A6 | Quiet, danger and live buttons had no focus ring: a later rule won over `:focused` | Fixed and tested in all themes |
| A7 | `labelFor="$id"` in FXML pointed at controls declared further down and was silently null; lists and the table had no name | Every focusable control has a name, tested on every screen |
| A8 | White icon on the amber and the disabled Send button | Icon follows the text colour |
| A9 | The truncation check skipped tables and wrapping labels | Included at 100, 125, 150 and 200 % |

A read-only finish review of the captures then found eight more, all fixed and recaptured:

| # | Finding | Outcome |
|---|---|---|
| R1 | At 800x600 the line with Provider and Parts, and both buttons, sat below the window | Shorter table when narrow; the line and whole button labels are on screen (tested) |
| R2 | The allowed list belongs to the provider in use, while the summary above may name another one | The list names its provider in the title; the link from Compose opens the provider in use (tested) |
| R3 | The live confirmation had no width limit | 480 px, text wraps; one background colour |
| R4 | Ring invisible on Simulate SMS (light) and at 1.2:1 on "Turn live sending off" (dark) | Ring outside filled buttons with a gap; the test now measures 3:1 against what is behind the ring |
| R5 | Classic: no visible focus on the selected rail item; rail items jumped by 4 px | Thicker black border only on focus; the border space is always reserved |
| R6 | Large text: "Use example" crossed the panel edge, "About" was cut | Buttons wrap, tabs are tighter (tested) |
| R7 | Overview axis dropped the busiest day and turned the labels | Smaller labels, all 14 days horizontal |
| R8 | "Advanced options" had the default JavaFX gradient | Flat surface and line tokens |

## Gate B2 accessibility and interface audit (2026-12-24)
Method: the Impeccable native audit, applied to JavaFX; 144 new captures (every provider form top and bottom, every Settings tab, every page with the longest profile name; three themes at 1040x720, 800x600, and 800x600 with large text); the automated name, truncation, focus, keyboard and contrast tests; a private accessibility bus. No redesign.

| # | Finding | Outcome |
|---|---|---|
| V1 | A long profile name was cut in the provider list without an ellipsis, together with its "LIVE" or "in use" mark | Fixed: names wrap (`FormCoverageTest`) |
| V2 | Settings, 800x600 with large text: the line under the title was cut, "Duplicate" and "Remove" half hidden | Fixed; the list may shrink to one row there |
| V3 | Theme choices were square with a dot, so they looked like check boxes | Fixed: round, as radio buttons are |
| V4 | The Gammu, Jasmin and Vonage forms had no name check, no truncation check and no capture | Covered now; no unnamed control found |

| Area | Judgement | Basis |
|---|---|---|
| Names of controls | Good | Every focusable control on every page, form and tab has a name |
| Keyboard and focus | Good | Tab order, arrow keys, whole form by keyboard, ring at 3:1 or more in three themes, focus returns after a dialog, Cancel is the default |
| Text size and scaling | Good on Linux; cramped at 800x600 with large text | 125, 150, 200 % and large text without cut labels. The Settings tabs then need their menu arrow |
| Colour | Good | Contrast tests on tokens in three themes; state is always written, never colour alone |
| Reduced motion | Good | Tested. "Environment variable" reduces motion with `SINYAL_REDUCED_MOTION=1`: JavaFX 21 cannot read the system's setting |
| Announcing changes | Weak | JavaFX has no live regions. A send result appears as text on the page and is not spoken by itself |
| **Screen readers** | **NOT VERIFIED** on Windows and macOS. On Linux **no accessible child controls exposed in the tested setup** | See below |

**After the completion audit** (captures `state-settings-credential-source`, `state-tab-*`, `state-empty-history`):

| # | Finding | Outcome |
|---|---|---|
| W1 | A credential field did not say which source counts | A line under it does; the field is off while the variable is chosen |
| W2 | A field that is off looked almost like one that is on | Same colours as a button that is off |
| W3 | History without entries: the sentence was cut at 800x600 | Shorter sentence |

**Linux screen readers.** On a private accessibility bus, with a screen reader announced as running, a GTK control window showed its label and its button. Sinyal showed one entry, its window title, and no child. The JavaFX jars used here contain accessibility classes for Windows and macOS (`WinAccessible`, `MacAccessible`) and none for Linux, which fits the result. This describes one setup (Ubuntu 24.04, virtual display, lane C) on an earlier B2 candidate, not every JavaFX environment.

## Repair round, screens (2026-12-25)
Same direction, tokens and components. The numbers are the rows in [spec.md](../spec.md).

| # | Finding | Outcome |
|---|---|---|
| UI-04 | Notices about saving stood on some pages only, and one could hide another | One area above every page, one line per subject, each with its own dismiss button |
| UI-05, UI-19 | Long names ran out of their panel; button and check box texts were cut. The truncation check had never looked inside a scroll pane | Names wrap; the check now sees scrolled content and found five more cuts |
| UI-04, after review | The notices pushed the buttons of the providers tab out of a small window; a single notice was clipped by its own border | That tab scrolls when the window is too low, its list shows two rows or more; several notices are numbered ("1 of 3") and dismissing by keyboard goes on to the next one, then to the page |
| UI-14 | The narrow menu showed the sending mode as an icon only | LIVE, SIM or OFF under the icon |
| UI-16 | Setup steps and keys were only in files that an installed Sinyal does not have | Sixth page, Help (F1), one part open at a time |
| REQ-07 | The ruler divided the units evenly and could show an empty last part | It shows what each part really holds |
| REQ-11 | A7 gave names to the controls but did not tie the visible labels to them | Every label beside a field is tied to it; a test walks all pages |

Notices are not spoken by themselves (no live regions in JavaFX); the dismiss button carries the text for a screen reader.

## Not done / open
- Typeface: system stack only (decision 7: kept). A bundled font would need TTF/OTF licence review.
- Dialogs: only the live confirmation is captured, at its own size. The others use the same class.
- `DESIGN.md` is an index only. `ui-direction.md` and this file are the design record.
- Screen readers on Windows and macOS: NOT VERIFIED. Windows and macOS rendering: NOT VERIFIED.
