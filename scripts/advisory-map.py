#!/usr/bin/env python3
"""One map of everything that runs while building Sinyal or ships with it: path, Maven coordinate, SHA-256, the stages that
use it and the OSV.dev advisories for exactly that version. Only public Maven coordinates are sent.
Run: python3 -I scripts/advisory-map.py [--dist DIR] [--write]
  --dist DIR  unpacked Maven 3.10.3 (default: the lane C copy under .tools/). All its jars are read, boot/ included.
  --write     rewrite docs/advisory-map.tsv; without it the run fails when the file is out of date
A distribution jar without Maven metadata is identified by its SHA-1, compared with the one Maven Central publishes for the
coordinate below. A jar that cannot be identified, or whose bytes differ from the recorded inventory, fails the run."""
import hashlib
import json
import sys
import urllib.request
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DOCS = ROOT / "docs"
OUT = DOCS / "advisory-map.tsv"
CENTRAL = "https://repo.maven.apache.org/maven2/"
STAGES = {"A/B build": "dependency-inventory-historical.tsv", "C build": "dependency-inventory-maintained.tsv",
          "C launcher": "dependency-inventory-maintained-launch.tsv", "C package": "dependency-inventory-maintained-package.tsv"}
DISTRIBUTION = "C Maven itself"
SHIPPED = "shipped in C image"
NO_METADATA = {"aopalliance-1.0.jar": "aopalliance/aopalliance/1.0", "asm-9.11.1.jar": "org/ow2/asm/asm/9.11.1",
               "guice-5.1.0-classes.jar": "com/google/inject/guice/5.1.0", "javax.inject-1.jar": "javax/inject/javax.inject/1",
               "jspecify-1.0.1.jar": "org/jspecify/jspecify/1.0.1"}


def get(url, data=None):
    req = urllib.request.Request(url, data=data, headers={"Content-Type": "application/json"} if data else {})
    with urllib.request.urlopen(req, timeout=60) as r:
        return r.read()


def coordinate(path):
    parts = path.split("/")
    return ":".join((".".join(parts[:-3]), parts[-3], parts[-2]))


def distribution_coordinate(jar):
    with zipfile.ZipFile(jar) as z:
        found = [n for n in z.namelist() if n.startswith("META-INF/maven/") and n.endswith("/pom.properties")]
        if len(found) == 1:
            p = dict(l.split("=", 1) for l in z.read(found[0]).decode().splitlines() if "=" in l and not l.startswith("#"))
            return ":".join((p["groupId"], p["artifactId"], p["version"]))
    folder = NO_METADATA.get(jar.name) or sys.exit(f"cannot identify {jar.name}")
    published = get(f"{CENTRAL}{folder}/{jar.name}.sha1").decode()[:40]
    if hashlib.sha1(jar.read_bytes()).hexdigest() != published:
        sys.exit(f"{jar.name} is not the file Maven Central publishes for {folder}")
    return coordinate(f"{folder}/{jar.name}")


def main(args):
    dist = Path(args[args.index("--dist") + 1]) if "--dist" in args else next(
        (ROOT / ".tools/maven-user-home-c/wrapper/dists/apache-maven-3.10.3").glob("*/lib")).parent
    rows = {}  # (path, coordinate, sha256) -> stages
    for stage, name in STAGES.items():
        for line in (DOCS / name).read_text().splitlines():
            path, digest = line.split("\t")
            if path.endswith(".jar"):
                stages = rows.setdefault((path, coordinate(path), digest), [])
                stages.append(stage)
                ships = path.startswith("com/google/code/gson/gson/") or path.startswith("org/openjfx/") and path.endswith("-linux.jar")
                if stage == "C package" and ships:
                    stages.append(SHIPPED)
    recorded = dict(l.split("\t") for l in (DOCS / "dependency-inventory-maven-3.10.3-distribution.tsv").read_text().splitlines())
    jars = {str(j.relative_to(dist)): j for j in sorted(dist.rglob("*.jar"))}
    if set(jars) != {p for p in recorded if p.endswith(".jar")}:
        sys.exit("the Maven distribution does not hold the recorded jars")
    for path, jar in jars.items():
        digest = hashlib.sha256(jar.read_bytes()).hexdigest()
        if recorded[path] != digest:
            sys.exit(f"{path} differs from the recorded inventory")
        rows[(path, distribution_coordinate(jar), digest)] = [DISTRIBUTION]
    names = sorted({c for _, c, _ in rows})
    queries = [{"package": {"ecosystem": "Maven", "name": c.rsplit(":", 1)[0]}, "version": c.rsplit(":", 1)[1]} for c in names]
    results = json.loads(get("https://api.osv.dev/v1/querybatch", json.dumps({"queries": queries}).encode()))["results"]
    if len(results) != len(names) or any(r.get("next_page_token") for r in results):
        sys.exit("OSV gave an incomplete answer")
    advisories = {n: sorted(v["id"] for v in r.get("vulns", [])) for n, r in zip(names, results)}
    lines = ["path\tcoordinate\tsha256\tstages\tadvisories"] + ["\t".join((p, c, d, ", ".join(s), " ".join(advisories[c]) or "-"))
                                                               for (p, c, d), s in sorted(rows.items())]
    for stage in (*STAGES, DISTRIBUTION, SHIPPED):
        here = {(p, c) for (p, c, _), s in rows.items() if stage in s}
        hit = sorted({c for _, c in here if advisories[c]})
        print(f"{stage}: {len(here)} jars, {len(hit)} coordinates with advisories")
        for c in hit:
            print("  ", c, " ".join(advisories[c]))
    text = "\n".join(lines) + "\n"
    if "--write" in args:
        OUT.write_text(text)
        print(f"wrote {len(lines) - 1} rows to {OUT.relative_to(ROOT)}")
    elif not OUT.is_file() or OUT.read_text() != text:
        sys.exit("docs/advisory-map.tsv is out of date: run with --write and review the difference")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
