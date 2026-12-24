# ADR 0003 — JSON with Gson 2.10.1 and strict schema checks

Status: accepted, applies from B1 (Gson is not yet in the POM).
Decision: Provider responses and local files are parsed with Gson 2.10.1 (released 2023-01-06, before the cutoff), then checked field by field: required keys, types, size limits, no unknown executable or credential references. Gson never maps straight onto domain classes.
Why not reflection-based binding: untrusted input must fail closed with a safe message.
