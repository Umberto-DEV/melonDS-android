"""ES-DE Android override generation on small, synthetic systems."""
from pathlib import Path
import tempfile
import unittest
import xml.etree.ElementTree as ET

import esde_config

NIGHTLY = "%EMULATOR_MELONDS-NIGHTLY% %EXTRA_uri%=%ROMSAF%"
INPUT = f"""<systemList>
<system><name>other</name></system>
<system><name>nds</name><extension>.nds</extension>
<command label="Other">unchanged</command>
<command label="Nightly">{NIGHTLY}</command><platform>nds</platform></system></systemList>"""


class OverrideTest(unittest.TestCase):
    def test_exact_package_and_single_system_override(self):
        for package in ("me.magnum.melonds.nightly", "me.magnum.melonds.nightly.perf"):
            rules, systems = esde_config.generate(ET.fromstring(INPUT), package)
            self.assertEqual([x.text for x in rules.iter("entry")],
                             [package + "/me.magnum.melonds.ui.emulator.EmulatorActivity"])
            self.assertEqual([x.text for x in systems.iter("name")], ["nds"])
            self.assertEqual([x.text for x in systems.iter("command")],
                             ["unchanged", f"%EMULATOR_MELONDS-NIGHTLY% %ACTION%={package}.LAUNCH_ROM %DATA%=%ROMPROVIDER%"])
            self.assertEqual(systems.findtext("system/extension"), ".nds")

    def test_refuses_unrelated_or_ambiguous_destinations(self):
        with self.assertRaises(ValueError):
            esde_config.generate(ET.fromstring(INPUT), "me.magnum.melonds.nightly.dev")
        for text in (INPUT.replace(NIGHTLY, "unknown"), INPUT.replace("other", "nds"),
                     INPUT.replace("unchanged", NIGHTLY)):
            with self.assertRaises(ValueError):
                esde_config.generate(ET.fromstring(text), "me.magnum.melonds.nightly")

    def test_existing_directory_untouched(self):
        with tempfile.TemporaryDirectory() as root:
            with self.assertRaises(FileExistsError):
                esde_config.write(Path(root), ET.fromstring(INPUT), "me.magnum.melonds.nightly")
            self.assertEqual([], list(Path(root).iterdir()))
