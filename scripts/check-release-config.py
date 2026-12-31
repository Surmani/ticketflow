#!/usr/bin/env python3
"""Fails if a Maven module's version would be left behind by release-please.

release-please changes only the files listed in release-please-config.json. The root pom holds the version and every
module pom repeats it as its parent version, so all of them must be listed; otherwise the release PR bumps some poms
and the build breaks ("Non-resolvable parent POM"). Nested aggregator poms are followed recursively.
Run from the repository root: python3 scripts/check-release-config.py
"""

import json
import posixpath
import sys
import xml.etree.ElementTree as ET

NS = {"m": "http://maven.apache.org/POM/4.0.0"}


def load_json(path):
    with open(path, encoding="utf-8") as file:
        return json.load(file)


def text(root, path):
    node = root.find(path, NS)
    return None if node is None else (node.text or "").strip()


class PomError(Exception):
    pass


def parse(pom):
    try:
        return ET.parse(pom).getroot()
    except FileNotFoundError:
        raise PomError(f"{pom} not found (listed as a module)") from None
    except ET.ParseError as e:
        raise PomError(f"{pom} is not valid XML: {e}") from None


def module_poms(pom):
    """Every module pom under pom, depth first, as paths relative to the repository root."""
    found = []
    base = posixpath.dirname(pom)
    for module in parse(pom).findall("m:modules/m:module", NS):
        child = posixpath.normpath(posixpath.join(base, (module.text or "").strip(), "pom.xml"))
        found.append(child)
        found.extend(module_poms(child))
    return found


def main():
    try:
        return check()
    except PomError as e:
        print(f"::error::{e}")
        return 1


def check():
    version = load_json(".release-please-manifest.json")["."]
    listed = {f["path"] for f in load_json("release-please-config.json")["packages"]["."]["extra-files"]}
    root_version = text(parse("pom.xml"), "m:version")

    errors = []
    if "pom.xml" not in listed:
        errors.append("pom.xml is not in release-please-config.json extra-files (project version xpath)")
    if root_version != version:
        errors.append(f"pom.xml has version {root_version}, the release manifest says {version}")
    modules = module_poms("pom.xml")
    for pom in modules:
        parent_version = text(parse(pom), "m:parent/m:version")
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
