#!/usr/bin/env python3
"""Decides whether a Maven test run is complete, from its Surefire reports. A log line can look fine when a suite never ran.
Run: python3 -I scripts/check-reports.py [--no-display] [--target DIR]
     python3 -I scripts/check-reports.py --self-test
Fails on: no reports, unreadable XML, a test class without a report, a report without a test class, two reports for one class,
zero tests, a count that does not match the listed cases, any failure, error or skip, and (on Linux) a missing
display-scale report or one whose toolkit ran at another scale than its folder says.
With --no-display: the same for the suites without @Tag("display") only, and a report of any other suite is a failure too.
That is a part of the checks. The run with a display is the one that counts."""
import re
import sys
import tempfile
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SCALED = "ScaledLayoutTest"
SCALES = ("125", "150", "200")
DISPLAY_TAG = '@Tag("display")'


def expected_suites(base, no_display):
    files = {".".join(p.relative_to(base).with_suffix("").parts): p for p in base.rglob("*Test.java")}
    scaled = next(n for n in files if n.endswith("." + SCALED))
    return {n for n, p in files.items() if n != scaled
            and not (no_display and DISPLAY_TAG in p.read_text(encoding="utf-8"))}, scaled


def read(folder, problems):
    """suite name -> (tests, root element) for every report in a folder."""
    suites = {}
    files = sorted(folder.glob("TEST-*.xml")) if folder.is_dir() else []
    if not files:
        problems.append(f"{folder.name}: no reports")
    for file in files:
        try:
            suite = ET.parse(file).getroot()
            name = suite.attrib["name"]
            tests, failures, errors, skipped = (int(suite.attrib[k]) for k in ("tests", "failures", "errors", "skipped"))
        except (ET.ParseError, KeyError, ValueError) as e:
            problems.append(f"{folder.name}/{file.name}: unreadable ({e})")
            continue
        if name in suites:
            problems.append(f"{folder.name}: two reports for {name}")
        cases = suite.findall("testcase")
        marked = sum(1 for c in cases for tag in ("failure", "error", "skipped") if c.find(tag) is not None)
        if tests == 0 or tests != len(cases):
            problems.append(f"{name}: says {tests} tests, lists {len(cases)}")
        if failures or errors or skipped or marked:
            problems.append(f"{name}: {failures} failed, {errors} errors, {skipped} skipped")
        suites[name] = (tests, suite)
    return suites


def check(target, expected, scaled_name, with_scales):
    problems = []
    suites = read(target / "surefire-reports", problems)
    problems += [f"no report for {n}" for n in sorted(expected - suites.keys())]
    problems += [f"report without a test class: {n}" for n in sorted(suites.keys() - expected)]
    for scale in SCALES if with_scales else ():
        folder = target / f"surefire-reports-scaled-{scale}"
        found = read(folder, problems)
        if set(found) != {scaled_name}:
            problems.append(f"{folder.name}: expected only {scaled_name}, found {sorted(found)}")
            continue
        suite = found[scaled_name][1]
        asked = [p.get("value") for p in suite.iter("property") if p.get("name") == "sinyal.scale"]
        seen = re.findall(r"observed display scale: (\d+)%", "".join(o.text or "" for o in suite.iter("system-out")))
        if asked != [scale] or not seen or set(seen) != {scale}:
            problems.append(f"{folder.name}: asked for {asked}, the toolkit reported {seen}")
    return sum(t for t, _ in suites.values()), problems


def self_test():
    good = '<testsuite name="{0}" tests="1" failures="0" errors="0" skipped="0"><testcase name="a"/>{1}</testsuite>'
    scale = '<properties><property name="sinyal.scale" value="{0}"/></properties><system-out>observed display scale: {1}%</system-out>'

    def run(change):
        with tempfile.TemporaryDirectory() as tmp:
            target = Path(tmp)
            main = target / "surefire-reports"
            main.mkdir()
            for n in ("p.ATest", "p.BTest"):
                (main / f"TEST-{n}.xml").write_text(good.format(n, ""))
            for s in SCALES:
                d = target / f"surefire-reports-scaled-{s}"
                d.mkdir()
                (d / "TEST-p.S.xml").write_text(good.format("p.S", scale.format(s, s)))
            change(target, main)
            return check(target, {"p.ATest", "p.BTest"}, "p.S", True)[1]

    a = "TEST-p.ATest.xml"
    text = good.format("p.ATest", "")
    s125 = "surefire-reports-scaled-125/TEST-p.S.xml"
    assert run(lambda t, m: None) == []
    broken = {
        "missing suite": lambda t, m: (m / a).unlink(),
        "no reports": lambda t, m: [f.unlink() for f in m.iterdir()],
        "malformed": lambda t, m: (m / a).write_text(text[:40]),
        "no counts": lambda t, m: (m / a).write_text('<testsuite name="p.ATest"/>'),
        "failure": lambda t, m: (m / a).write_text(text.replace('failures="0"', 'failures="1"')),
        "error": lambda t, m: (m / a).write_text(text.replace('errors="0"', 'errors="1"')),
        "skipped": lambda t, m: (m / a).write_text(text.replace('skipped="0"', 'skipped="1"')),
        "skip marked on the case only": lambda t, m: (m / a).write_text(text.replace('<testcase name="a"/>', '<testcase name="a"><skipped/></testcase>')),
        "empty suite": lambda t, m: (m / a).write_text(text.replace('tests="1"', 'tests="0"').replace('<testcase name="a"/>', "")),
        "count mismatch": lambda t, m: (m / a).write_text(text.replace('tests="1"', 'tests="2"')),
        "duplicate": lambda t, m: (m / "TEST-copy.xml").write_text(text),
        "unknown suite": lambda t, m: (m / "TEST-p.CTest.xml").write_text(good.format("p.CTest", "")),
        "scale missing": lambda t, m: (t / s125).unlink(),
        "scale of another run": lambda t, m: (t / s125).write_text(good.format("p.S", scale.format("200", "200"))),
        "scale not reached": lambda t, m: (t / s125).write_text(good.format("p.S", scale.format("125", "100"))),
    }
    for name, change in broken.items():
        assert run(change), f"not detected: {name}"
    with tempfile.TemporaryDirectory() as tmp:
        base = Path(tmp)
        (base / "p").mkdir()
        for n, tag in (("ATest", ""), ("BTest", DISPLAY_TAG), (SCALED, DISPLAY_TAG)):
            (base / "p" / f"{n}.java").write_text(f"package p;\n{tag}\nclass {n} {{}}")
        assert expected_suites(base, False) == ({"p.ATest", "p.BTest"}, "p." + SCALED)
        assert expected_suites(base, True) == ({"p.ATest"}, "p." + SCALED)
    print(f"REPORT CHECK self-test: {len(broken)} kinds of incomplete run detected, display suites told apart")


def main(args):
    if args == ["--self-test"]:
        self_test()
        return 0
    no_display = "--no-display" in args
    args = [a for a in args if a != "--no-display"]
    if args and (args[0] != "--target" or len(args) != 2):
        print(__doc__, file=sys.stderr)
        return 2
    target = Path(args[1]) if args else ROOT / "target"
    expected, scaled = expected_suites(ROOT / "src" / "test" / "java", no_display)
    with_scales = sys.platform.startswith("linux") and not no_display
    total, problems = check(target, expected, scaled, with_scales)
    for p in problems:
        print("REPORT CHECK:", p, file=sys.stderr)
    if problems:
        print(f"REPORT CHECK FAILED: {len(problems)} problem(s)", file=sys.stderr)
        return 1
    extra = ", without the display suites" if no_display else f", plus display scales {', '.join(SCALES)}" if with_scales else ""
    print(f"REPORT CHECK PASS: {total} tests in {len(expected)} suites, 0 failed, 0 skipped{extra}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
