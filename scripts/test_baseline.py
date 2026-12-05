"""Inventory Java tests and optionally summarize Maven test and JaCoCo XML reports."""

import argparse
from collections import Counter
import json
from pathlib import Path
import re
import xml.etree.ElementTree as ET


ROOT = Path(__file__).resolve().parents[1]
JAVA_NON_CODE = re.compile(
    r'//[^\n]*|/\*[\s\S]*?\*/|"""(?:\\[\s\S]|(?!""")[\s\S])*"""'
    r"""|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'"""
)
TEST_ANNOTATION = re.compile(
    r"@\s*(?:org\.junit\.jupiter\.(?:api|params)\.)?"
    r"(Test|ParameterizedTest|RepeatedTest|TestFactory|TestTemplate|Nested|DisplayName)\b"
)
ANNOTATIONS = (
    "Test", "ParameterizedTest", "RepeatedTest", "TestFactory", "TestTemplate",
    "Nested", "DisplayName",
)


def java_inventory(directory):
    files = {}
    totals = Counter(dict.fromkeys(ANNOTATIONS, 0))
    for path in sorted(directory.rglob("*.java")):
        source = JAVA_NON_CODE.sub(" ", path.read_text(encoding="utf-8-sig"))
        counts = Counter(TEST_ANNOTATION.findall(source))
        files[path.relative_to(directory).as_posix()] = dict(counts)
        totals.update(counts)
    return {"java_files": len(files), "annotations": dict(totals), "files": files}


def surefire_inventory(directory):
    suites = {}
    totals = Counter(dict.fromkeys(("tests", "failures", "errors", "skipped"), 0))
    for path in sorted(directory.glob("TEST-*.xml")):
        suite = ET.parse(path).getroot()
        counts = {key: int(suite.attrib[key]) for key in totals}
        suites[suite.attrib["name"]] = counts
        totals.update(counts)
    if not suites:
        raise ValueError(f"No Surefire XML reports in {directory}")
    return {"totals": dict(totals), "suites": suites}


def coverage_inventory(path):
    report = ET.parse(path).getroot()

    def counters(element):
        return {
            counter.attrib["type"]: {
                key: int(counter.attrib[key]) for key in ("covered", "missed")
            }
            for counter in element.findall("counter")
        }

    packages = {}
    for package in report.findall("package"):
        classes = {}
        for cls in package.findall("class"):
            methods = {
                method.attrib["name"] + method.attrib["desc"]: {
                    "line": int(method.attrib["line"]) if "line" in method.attrib else None,
                    "counters": counters(method),
                }
                for method in cls.findall("method")
            }
            classes[cls.attrib["name"]] = {"counters": counters(cls), "methods": methods}
        packages[package.attrib["name"]] = {"counters": counters(package), "classes": classes}
    return {"counters": counters(report), "packages": packages}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--surefire", type=Path, help="Directory with fresh TEST-*.xml reports")
    parser.add_argument("--jacoco", type=Path, help="JaCoCo XML report")
    args = parser.parse_args()
    inventory = {
        "backend": java_inventory(ROOT / "src/test/java"),
        "keycloak_spi": java_inventory(ROOT / "keycloak-spi/src/test/java"),
    }
    if args.surefire:
        inventory["surefire"] = surefire_inventory(args.surefire)
    if args.jacoco:
        inventory["jacoco"] = coverage_inventory(args.jacoco)
    print(json.dumps(inventory, ensure_ascii=True, indent=2))


if __name__ == "__main__":
    main()
