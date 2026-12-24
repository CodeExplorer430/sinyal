# ADR 0017: Six Philippine 08 prefixes count as mobile

Status: accepted by the owner on 2026-12-24. Source read on the same day.

## Context
Sinyal knew Philippine mobile numbers only as 09 plus nine digits. Some mobile numbers start with 08, and Sinyal refused them, also in the form +638….

## Source
Google's public numbering data, libphonenumber release `v9.0.46`, commit `15ae408750dccae67aad8a4ecae13a014da7d3d2`:
- `resources/PhoneNumberMetadata.xml` (SHA-256 `b6fc0945c4e1bf7c95e79ff3086c4a853bb5cd52d167283bdd9c5a18b82f82dd`), territory PH, mobile: `8(?:1[37]|9[5-8])` plus seven digits.
- `resources/carrier/en/63.txt`: 63813 Smart, 6389 Dito.

This describes 2026. It is not evidence about January 2024 and has nothing to do with the historical dependency pins.

## Decision
- Accept exactly 0813, 0817, 0895, 0896, 0897 and 0898 plus seven digits, typed with 0 or with +63. Every other 08 number is refused, and the message names the six.
- The rule for 09 stays as it was: nine more digits, no list of prefixes.
- The data is copied as this one rule. No library is added.
- An accepted number is well formed, nothing more. Sinyal never says that it exists, belongs to a network or can be reached.

## Consequences
The rule can go out of date. To change it: read a newer release, record release, commit and date here, then change `PhoneNumber`, its texts, the Messaging tab and `PhoneNumberTest` together.
