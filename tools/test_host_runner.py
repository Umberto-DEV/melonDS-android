"""Exercise the actual Bash runners with stub build tools, no native build."""
from pathlib import Path
import os
import shutil
import subprocess
import tempfile
import unittest


class HostRunnerTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.tools = self.root / "tools"
        self.src = self.root / "app/build/core-host/src"
        for path in ("host-tests.sh", "host-tests/cheats/run.sh", "host-tests/cart/run-nand.sh"):
            dest = self.tools / path
            dest.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(Path(__file__).parent / path, dest)
        for stub in ("microphone/lifecycle", "nand-fat", "rtc-resume"):
            path = self.tools / "host-tests" / stub / "run.sh"
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text("exit 0\n")
        header = self.root / "melonDS-android-lib/src/Platform.h"
        header.parent.mkdir(parents=True)
        header.touch()
        self.core = self.src / "libcore.a"
        self.teak = self.src / "teakra/src/libteakra.a"
        self.teak.parent.mkdir(parents=True)
        self.core.write_text("stale")
        self.teak.write_text("stale")
        self.exec_file(self.tools / "core-host-sanitize.sh", """
echo refresh >> "$TRACE"
if [[ $MODE == fail ]]; then exit 1; fi
echo fresh > "$SRC/libcore.a"
if [[ $MODE != missing ]]; then echo fresh > "$SRC/teakra/src/libteakra.a"; fi
""")
        self.exec_file(self.root / "uname", 'echo arm64\n')
        self.exec_file(self.root / "compiler", """
while (( $# )); do
    case "$1" in
        -o) output=$2; shift ;;
        *.a) echo "link $(cat "$1")" >> "$TRACE" ;;
    esac
    shift
done
printf '#!/bin/bash\\nexit 0\\n' > "$output"
chmod +x "$output"
""")
        self.trace = self.root / "trace"
        self.rom = self.root / "fixture"
        self.rom.write_text("dummy")

    def exec_file(self, path, text):
        path.write_text("#!/bin/bash\nset -eu\n" + text)
        path.chmod(0o755)

    def invoke(self, script="host-tests.sh", mode="ok", rom=None, require="0"):
        self.trace.write_text("")
        env = dict(PATH=str(self.root) + os.pathsep + os.environ["PATH"], CXX=str(self.root / "compiler"),
                   TRACE=str(self.trace), SRC=str(self.src), MODE=mode, REQUIRE_CORE_TESTS="1",
                   MELONDS_TEST_ROM=str(self.rom if rom is None else rom), REQUIRE_JIT_DIFFERENTIAL=require)
        return subprocess.run(["bash", self.tools / script], env=env, text=True, capture_output=True)

    def test_existing_libraries_are_refreshed_before_every_entry_point(self):
        for script in ("host-tests.sh", "host-tests/cheats/run.sh", "host-tests/cart/run-nand.sh"):
            with self.subTest(script=script):
                self.core.write_text("stale")
                self.teak.write_text("stale")
                result = self.invoke(script)
                self.assertEqual(0, result.returncode, result.stderr)
                trace = self.trace.read_text().splitlines()
                self.assertEqual(["refresh"] + ["link fresh"] * (6 if script == "host-tests.sh" else 2), trace)

    def test_failed_refresh_never_links_the_old_archives(self):
        result = self.invoke(mode="fail")
        self.assertNotEqual(0, result.returncode)
        self.assertEqual(["refresh"], self.trace.read_text().splitlines())

    def test_missing_teakra_after_refresh(self):
        self.teak.unlink()
        self.assertNotEqual(0, self.invoke(mode="missing").returncode)
        self.assertEqual(["refresh"], self.trace.read_text().splitlines())

    def test_unset_optional_and_required_fixture(self):
        for required, status in (("0", 0), ("1", 1)):
            result = self.invoke(rom="", require=required)
            self.assertRegex(result.stdout, r"JitDifferentialTest\s+SKIPPED")
            self.assertEqual(status, result.returncode)

    def test_explicit_missing_or_empty_fixture_never_passes(self):
        self.rom.unlink()
        for state in ("missing", "empty"):
            with self.subTest(state=state):
                if state == "empty":
                    self.rom.touch()
                result = self.invoke()
                self.assertNotEqual(0, result.returncode)
                self.assertNotRegex(result.stdout, r"JitDifferentialTest\s+PASS")
