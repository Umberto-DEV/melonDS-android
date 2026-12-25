#!/usr/bin/env python3
"""Generate a local ES-DE Android override from a matching es_systems.xml."""
import argparse
from copy import deepcopy
from pathlib import Path
import xml.etree.ElementTree as ET

PACKAGES = ("me.magnum.melonds.nightly", "me.magnum.melonds.nightly.perf")
TOKEN = "%EMULATOR_MELONDS-NIGHTLY%"


def generate(source, package):
    if package not in PACKAGES:
        raise ValueError("Expected the installed Nightly package")
    systems = [item for item in source.findall("system") if item.findtext("name") == "nds"]
    if len(systems) != 1:
        raise ValueError("Expected exactly one Nintendo DS system")
    nds = deepcopy(systems[0])
    commands = [c for c in nds.findall("command") if (c.text or "").split()[:1] == [TOKEN]]
    if len(commands) != 1:
        raise ValueError("Expected exactly one standalone melonDS Nightly command")
    commands[0].text = f"{TOKEN} %ACTION%={package}.LAUNCH_ROM %DATA%=%ROMPROVIDER%"
    override = ET.Element("systemList")
    override.append(nds)
    rules = ET.Element("ruleList")
    emulator = ET.SubElement(rules, "emulator", name="MELONDS-NIGHTLY")
    rule = ET.SubElement(emulator, "rule", type="androidpackage")
    ET.SubElement(rule, "entry").text = package + "/me.magnum.melonds.ui.emulator.EmulatorActivity"
    return rules, override


def write(directory, source, package):
    rules, systems = generate(source, package)
    directory.mkdir()
    for name, root in (("es_find_rules.xml", rules), ("es_systems.xml", systems)):
        ET.indent(root, space="    ")
        with (directory / name).open("xb") as target:
            ET.ElementTree(root).write(target, encoding="utf-8", xml_declaration=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--systems", required=True, type=Path)
    parser.add_argument("--package", required=True, choices=PACKAGES)
    parser.add_argument("--output", required=True, type=Path, help="new directory for manual review")
    args = parser.parse_args()
    try:
        write(args.output, ET.parse(args.systems).getroot(), args.package)
    except (OSError, ValueError, ET.ParseError) as error:
        parser.error(str(error))


if __name__ == "__main__":
    main()
