#!/usr/bin/env python3
"""Fails if a Maven module's version would be left behind by release-please.

release-please changes only the files listed in release-please-config.json. Every module pom inherits the version of
the parent pom, so each one must be listed; otherwise the release PR bumps the parent alone and the build breaks
("Non-resolvable parent POM"). Run from the repository root: python3 scripts/check-release-config.py
"""

import json
import sys
import xml.etree.ElementTree as ET

NS = {"m": "http://maven.apache.org/POM/4.0.0"}


def text(pom, path):
    node = ET.parse(pom).getroot().find(path, NS)
    return None if node is None else node.text.strip()


def main():
    version = json.load(open(".release-please-manifest.json"))["."]
    root_version = text("pom.xml", "m:version")
    listed = {f["path"] for f in json.load(open("release-please-config.json"))["packages"]["."]["extra-files"]}
    modules = [m.text.strip() for m in ET.parse("pom.xml").getroot().findall("m:modules/m:module", NS)]

    errors = []
    if root_version != version:
        errors.append(f"pom.xml has version {root_version}, the release manifest says {version}")
    for module in modules:
        pom = f"{module}/pom.xml"
        parent_version = text(pom, "m:parent/m:version")
        if pom not in listed:
            errors.append(f"{pom} is not in release-please-config.json extra-files (parent version xpath)")
        if parent_version != root_version:
            errors.append(f"{pom} uses parent version {parent_version}, pom.xml is {root_version}")

    for error in errors:
        print(f"::error::{error}")
    if errors:
        return 1
    print(f"OK: pom.xml and {len(modules)} modules at {root_version}, all listed for release-please")
    return 0


if __name__ == "__main__":
    sys.exit(main())
