#!/usr/bin/env python3
"""Checks every resolved jar in docs/dependency-inventory-<profile>.tsv against the 2024-01-26 cutoff, using Maven Central's
Last-Modified header. Only public Maven coordinates are sent. Advisories: scripts/advisory-map.py.
Run: python3 -I scripts/cutoff-check.py historical|maintained [--list FILE]
  --list FILE  use another tab-separated inventory (an evidence stage)
historical must be entirely on or before the cutoff (exit 1 otherwise). maintained is post-cutoff by design: it only reports."""
import concurrent.futures as cf
import email.utils
import sys
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

CUTOFF = datetime(2024, 1, 26, 23, 59, 59, tzinfo=timezone(__import__("datetime").timedelta(hours=8)))
BASE = "https://repo.maven.apache.org/maven2/"
PROFILE = sys.argv[1] if len(sys.argv) > 1 and sys.argv[1] in ("historical", "maintained") else "historical"
ARGS = sys.argv[1:]


def option(name):
    return ARGS[ARGS.index(name) + 1] if name in ARGS else None


LIST = Path(option("--list")) if option("--list") else Path(__file__).resolve().parent.parent.joinpath(
    "docs", f"dependency-inventory-{PROFILE}.tsv")
rows = [l.split("\t")[0] for l in LIST.read_text().splitlines()]
jars = [r for r in rows if r.endswith(".jar")]


def modified(path):
    req = urllib.request.Request(BASE + path, method="HEAD")
    with urllib.request.urlopen(req, timeout=30) as r:
        return path, email.utils.parsedate_to_datetime(r.headers["Last-Modified"])


with cf.ThreadPoolExecutor(8) as pool:
    dates = dict(pool.map(modified, jars))
late = {p: d for p, d in dates.items() if d > CUTOFF}
print(f"[{PROFILE}] {len(jars)} jars checked, {len(late)} published after the cutoff")
for p, d in sorted(late.items()):
    print("  AFTER CUTOFF:", d.date(), p)

sys.exit(1 if late and PROFILE == "historical" else 0)
