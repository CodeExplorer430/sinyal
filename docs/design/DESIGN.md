# Design record index

Sinyal's design is recorded in two files, not a generated system document.

| File | Holds |
|---|---|
| [ui-direction.md](ui-direction.md) | The direction contract: themes (light, dark, classic), tokens, radii (12 px panels, 8 px small controls), motion, copy rules |
| [review.md](review.md) | Findings from rendered screenshots, what was fixed, what is still open |
| `../../PRODUCT.md` | Users, purpose and tone |

Rules in force: system font stack only; native JavaFX/FXML/CSS, no WebView, no external design service; corner radii are literals (JavaFX 17 logs a ClassCastException for looked-up lengths); colour is never the only signal (hatch versus solid, labels with chips); amber means LIVE.
