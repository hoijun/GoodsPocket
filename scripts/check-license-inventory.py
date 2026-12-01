#!/usr/bin/env python3
"""Compare bundled notices with fresh Gradle dependency reports.

Generate reports with :composeApp:dependencies for releaseRuntimeClasspath and
iosArm64CompileKlibraries, then pass both report paths to this script. Updating
the inventory requires reviewing upstream license/NOTICE changes as well.
"""

import argparse
import re
from pathlib import Path


def resolved_coordinates(report):
    coordinates = set()
    for line in report.read_text().splitlines():
        if "(c)" in line:
            continue
        match = re.search(r"(?:\+---|\\---) ([\w.-]+):([\w.-]+)(?::([^\s]+))?", line)
        if not match:
            continue
        version = line.split(" -> ")[-1].split()[0] if " -> " in line else match[3]
        if version and not version.startswith("{"):
            coordinates.add(f"{match[1]}:{match[2]}:{version}")
    if not coordinates or "BUILD SUCCESSFUL" not in report.read_text():
        raise ValueError(f"Incomplete dependency report: {report}")
    return coordinates


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("android_report", type=Path)
    parser.add_argument("ios_report", type=Path)
    args = parser.parse_args()
    expected = resolved_coordinates(args.android_report) | resolved_coordinates(args.ios_report)
    root = Path(__file__).resolve().parents[1]
    notices = root / "composeApp/src/commonMain/composeResources/files/licenses"
    bundled = set()
    identifiers = set()
    for line in (notices / "index.tsv").read_text().splitlines():
        identifier, title, version, license_name, filename = line.split("\t")
        if identifier in identifiers or not title or not license_name:
            raise ValueError(f"Invalid license index entry: {identifier}")
        identifiers.add(identifier)
        if Path(filename).name != filename:
            raise ValueError(f"Invalid notice path: {filename}")
        text = (notices / filename).read_text()
        if len(text) < 500:
            raise ValueError(f"Missing license text: {filename}")
        bundled.update(re.findall(r"^[\w.-]+:[\w.-]+:[\w.+-]+$", text, re.MULTILINE))
    missing, stale = expected - bundled, bundled - expected
    if missing or stale:
        raise SystemExit(f"Missing notices: {sorted(missing)}\nStale coordinates: {sorted(stale)}")
    print(f"Verified {len(expected)} dependency coordinates across {len(identifiers)} notice groups.")


if __name__ == "__main__":
    main()
