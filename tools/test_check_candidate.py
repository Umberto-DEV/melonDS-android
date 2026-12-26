"""Small in-memory candidate fixtures. No SDK, Git writes, keys or APK builds."""
import hashlib
from io import BytesIO, StringIO
import json
import subprocess
from pathlib import Path
import unittest
from unittest.mock import patch
import zipfile

import check_candidate as check
from release_bundle import APP_BASE, CORE_BASE


APP, CORE, PRIOR, CERT = "1" * 40, "2" * 40, "3" * 40, "ab" * 32
TAG = "ud-nightly-2.1.1"
NAME = "app-gitHub-nightly-release.apk"
BUNDLE = "melonDS-UD-nightly-2.2.zip"
SOURCE = "melonDS-UD-nightly-2.2-source.zip"
CONFIG = '    const val versionName = "2.2-UD"\n    const val versionCode = 55\n'
BADGING = "package: name='me.magnum.melonds.nightly' versionCode='55' versionName='2.2-UD GH (NIGHTLY)' platformBuildVersionCode='37'\n"
BADGING += "application-label:'melonDS Nightly'\napplication-label-it:'melonDS Nightly'\n"
SIGNER = "Signer #1 certificate SHA-256 digest: " + CERT + "\n"


def archive(files):
    stream = BytesIO()
    with zipfile.ZipFile(stream, "w") as out:
        for name, data in files.items():
            out.writestr(name, data)
    return stream.getvalue()


def sha(data):
    return hashlib.sha256(data).hexdigest()


def sums(files):
    return "".join(f"{sha(data)}  {name}\n" for name, data in files.items()).encode()


class SourceTest(unittest.TestCase):
    def setUp(self):
        self.current = CONFIG
        self.link = CORE
        self.docs = {}
        self.tags = TAG

    def git(self, repo, *args):
        if args[0] == "rev-parse":
            return (PRIOR + "\n").encode()
        if args[0] == "merge-base":
            return b""
        if args[0] == "tag":
            return self.tags.encode()
        if args[0] == "ls-tree":
            return f"160000 commit {self.link}\tmelonDS-android-lib\n".encode()
        self.assertEqual("show", args[0])
        revision, path = args[1].split(":")
        if path.endswith("AppConfig.kt"):
            if revision == PRIOR:
                return CONFIG.replace("55", "54").replace("2.2-", "2.1.1-").encode()
            self.assertEqual(APP, revision)
            return self.current.encode()
        self.assertEqual(APP, revision)
        return self.docs.get(path, "UD Nightly 2.2/55\nEarlier public UD Nightly 2.1.1/54").encode()

    def validate(self):
        with patch.object(check, "git", self.git), patch.object(check, "exact_commit", side_effect=lambda _, rev: rev):
            return check.check_source(Path("."), APP, CORE, TAG)

    def test_reads_version_and_allows_later_historical_reference(self):
        self.assertEqual(("2.2", 55), self.validate())

    def test_mismatched_pin(self):
        self.link = PRIOR
        with self.assertRaisesRegex(ValueError, "gitlink"):
            self.validate()

    def test_version_must_advance(self):
        for old in [CONFIG.replace("55", "54"), CONFIG.replace("2.2-", "2.1.1-")]:
            with self.subTest(old=old), self.assertRaisesRegex(ValueError, "increase"):
                self.current = old
                self.validate()

    def test_reused_release_tag(self):
        self.tags += "\nud-nightly-2.2"
        with self.assertRaisesRegex(ValueError, "already"):
            self.validate()

    def test_stale_current_document_even_with_later_correct_reference(self):
        for path in ["README.md", "docs/current/README.md", "docs/maintenance/README.md", "docs/user-guide/UD-NIGHTLY.md"]:
            with self.subTest(path=path), self.assertRaisesRegex(ValueError, path):
                self.docs = {path: "UD Nightly 2.1/53\nUD Nightly 2.2/55"}
                self.validate()


class ApkTest(unittest.TestCase):
    def validate(self, badging=BADGING, signer=SIGNER, channel="public"):
        check.check_manifest(badging, signer, channel, CERT, "2.2", 55)

    def test_exact_channel(self):
        self.validate()
        private = BADGING.replace("nightly'", "nightly.perf'").replace("(NIGHTLY)", "(NIGHTLY) (PROFILING)")
        self.validate(private, channel="private")
        with self.assertRaises(ValueError):
            self.validate(private)
        with self.assertRaises(ValueError):
            self.validate(BADGING, channel="private")
        for old in [private.replace("melonDS Nightly", "melonDS Nightly Perf"),
                    private.replace("label-it:'melonDS Nightly'", "label-it:'melonDS Nightly Perf'")]:
            with self.subTest(badging=old), self.assertRaisesRegex(ValueError, "launcher"):
                self.validate(old, channel="private")

    def test_localized_launcher_name_must_preserve_the_channel(self):
        with self.assertRaisesRegex(ValueError, "launcher"):
            self.validate(BADGING.replace("label-it:'melonDS Nightly'", "label-it:'melonDS'"))
        with self.assertRaisesRegex(ValueError, "launcher"):
            self.validate(BADGING.split("application-label:")[0])

    def test_wrong_code_version_or_channel(self):
        for text in [BADGING.replace("55", "54"), BADGING.replace("2.2", "2.1"),
                     BADGING.replace(" GH ", " PS "), BADGING.replace("nightly'", "nightly.dev'")]:
            with self.subTest(text=text), self.assertRaises(ValueError):
                self.validate(text)

    def test_wrong_or_ambiguous_signer(self):
        for signer in ["", SIGNER.replace(CERT, "cd" * 32), SIGNER + SIGNER.replace("#1", "#2")]:
            with self.subTest(signer=signer), self.assertRaisesRegex(ValueError, "certificate"):
                self.validate(signer=signer)

    def test_frontend_abi_must_match_elf_header_and_channel(self):
        libs = {}
        for abi, width, machine in [("arm64-v8a", 2, 183), ("armeabi-v7a", 1, 40), ("x86_64", 2, 62)]:
            libs[f"lib/{abi}/libmelonDS-android-frontend.so"] = (
                b"\x7fELF" + bytes([width, 1]) + bytes(10) + bytes([3, 0, machine, 0]))
        check.check_abis(BytesIO(archive(libs)), "public")
        arm = next(iter(libs))
        check.check_abis(BytesIO(archive({arm: libs[arm]})), "private")
        with self.assertRaisesRegex(ValueError, "ABI"):
            check.check_abis(BytesIO(archive({arm: libs[arm]})), "public")
        libs[arm] = libs["lib/x86_64/libmelonDS-android-frontend.so"]
        with self.assertRaisesRegex(ValueError, "ELF"):
            check.check_abis(BytesIO(archive(libs)), "public")


class DownloadTest(unittest.TestCase):
    def setUp(self):
        self.files = {NAME: b"my apk", SOURCE: b"test source", "LICENSE": b"license", "README.txt": b"test",
                      "melonDS-UD-2.2-app-source.patch": b"app", "melonDS-UD-2.2-core-source.patch": b"core"}
        self.manifest = {"schema_version": 1, "version": "2.2", "app": {"revision": APP, "base": APP_BASE},
                         "core": {"path": "melonDS-android-lib", "revision": CORE, "base": CORE_BASE},
                         "apk": {"file": NAME, "sha256": sha(b"my apk"), "size": 6},
                         "source": {"file": SOURCE, "sha256": sha(b"test source")}}

    def validate(self, damage=False, wrong_sum=False):
        self.files["BUILD-MANIFEST.json"] = json.dumps(self.manifest).encode()
        self.files.pop("SHA256SUMS", None)
        self.files["SHA256SUMS"] = sums(self.files)
        if damage:
            self.files["LICENSE"] = b"changed"
        bundle = archive(self.files)
        outer = sums({NAME: b"my apk", BUNDLE: bundle if not wrong_sum else b"old"})
        check.check_bundle(BytesIO(bundle), outer, sha(b"my apk"), 6, "2.2", APP, CORE)

    def test_consistent_download(self):
        self.validate()

    def test_wrong_bases_with_recomputed_checksums(self):
        for component in ("app", "core"):
            with self.subTest(component=component):
                original = self.manifest[component].pop("base")
                with self.assertRaisesRegex(ValueError, component):
                    self.validate()
                self.manifest[component]["base"] = PRIOR
                with self.assertRaisesRegex(ValueError, component):
                    self.validate()
                self.manifest[component]["base"] = original

    def test_stale_external_checksum(self):
        with self.assertRaisesRegex(ValueError, "DOWNLOADS"):
            self.validate(wrong_sum=True)

    def test_stale_inner_checksum(self):
        with self.assertRaisesRegex(ValueError, "SHA256SUMS"):
            self.validate(damage=True)

    def test_wrong_embedded_apk_even_with_recomputed_checksums(self):
        self.files[NAME] = b"wrong!"
        with self.assertRaisesRegex(ValueError, "APK"):
            self.validate()

    def test_wrong_manifest_pin(self):
        self.manifest["core"]["revision"] = PRIOR
        with self.assertRaisesRegex(ValueError, "manifest"):
            self.validate()

    def test_extra_payload_even_if_checksummed(self):
        self.files["unrelated.apk"] = b"wrong"
        with self.assertRaisesRegex(ValueError, "payload"):
            self.validate()


class CommandTest(unittest.TestCase):
    args = ["check_candidate.py", "--revision", APP, "--core", CORE, "--previous-tag", TAG,
            "--apk", __file__, "--certificate-sha256", CERT, "--channel"]

    def test_refuses_private_downloads_before_reading_any_package(self):
        with patch("sys.argv", self.args + ["private", "--downloads", "."]), \
                patch("sys.stderr", new_callable=StringIO) as errors, self.assertRaises(SystemExit) as result:
            check.main()
        self.assertEqual(2, result.exception.code)
        self.assertIn("--downloads", errors.getvalue())

    def test_packaging_uses_checked_identity_and_reads_output_back(self):
        args = self.args + ["public", "--package-to", "new", "--verification-report", "proof.json",
                            "--release-date", "2026-12-25"]
        with patch("sys.argv", args), patch.object(check, "check_source", return_value=("2.2", 55)), \
                patch.object(subprocess, "check_output", side_effect=[BADGING, SIGNER]), \
                patch.object(check, "check_abis"), patch.object(check, "package", create=True) as build, \
                patch.object(check, "verify_downloads", create=True) as verify, patch("sys.stdout", new_callable=StringIO):
            check.main()
        build.assert_called_once()
        job = build.call_args.args[0]
        self.assertEqual((job.revision, job.app_base, job.core_base, job.version, job.output, job.verification_report),
                         (APP, APP_BASE, CORE_BASE, "2.2", Path("new"), Path("proof.json")))
        verify.assert_called_once()
        self.assertEqual(verify.call_args.args[0], Path("new"))

    def test_refuses_ambiguous_or_incomplete_packaging(self):
        for options in (["private", "--package-to", "new"], ["public", "--package-to", "new"],
                        ["public", "--verification-report", "report.json"],
                        ["public", "--package-to", "new", "--downloads", "old"]):
            with self.subTest(options=options), patch("sys.argv", self.args + options), \
                    patch("sys.stderr", new_callable=StringIO), patch.object(check, "check_source") as source, \
                    self.assertRaises(SystemExit):
                check.main()
            source.assert_not_called()

    def test_failed_signature_verification_stops_validation(self):
        def sdk(args, **kwargs):
            if args[:3] == ["aapt", "dump", "badging"]:
                return BADGING
            if args[:3] == ["apksigner", "verify", "--print-certs"]:
                raise subprocess.CalledProcessError(1, args)
            self.fail(f"Unknown SDK command {args[0]}")

        with patch("sys.argv", self.args + ["public"]), patch.object(check, "check_source", return_value=("2.2", 55)), \
                patch.object(subprocess, "check_output", sdk), patch("sys.stderr", new_callable=StringIO) as errors, \
                self.assertRaises(SystemExit) as result:
            check.main()
        self.assertEqual(2, result.exception.code)
        self.assertIn("apksigner", errors.getvalue())

    def test_abbreviated_revision_rejected_before_accessing_any_tag(self):
        with self.assertRaisesRegex(ValueError, "exact commit SHA"):
            check.check_source(Path("."), APP[:8], CORE, TAG)


class SignedPackagePrivacyTest(unittest.TestCase):
    def test_native_paths_are_rejected_after_channel_validation(self):
        for leak in (b"/Users/sample/checkout/test.c", b"/home/sample/test.cpp",
                     rb"C:\Users\sample\app\foo.cc", b"C:/Users/sample/project/foo.cc"):
            for channel in ("public", "private"):
                with self.subTest(channel=channel, leak=leak):
                    entries = {}
                    for abi, width, machine in [("arm64-v8a", 2, 183), ("armeabi-v7a", 1, 40), ("x86_64", 2, 62)]:
                        if channel == "public" or abi == "arm64-v8a":
                            entries[f"lib/{abi}/libmelonDS-android-frontend.so"] = (
                                b"\x7fELF" + bytes([width, 1]) + bytes(10) + bytes([3, 0, machine, 0]))
                    entries["lib/arm64-v8a/libextra.so"] = b"\x00melonDS-android-lib/src/test.cpp\x00"
                    check.check_abis(BytesIO(archive(entries)), channel)
                    entries["lib/arm64-v8a/libextra.so"] += leak
                    with self.assertRaisesRegex(ValueError, "build path") as error:
                        check.check_abis(BytesIO(archive(entries)), channel)
                    self.assertNotIn("sample", str(error.exception))

    def test_failed_sdk_diagnostics_do_not_print_local_paths(self):
        args = CommandTest.args + ["public"]
        failure = subprocess.CalledProcessError(1, ["apksigner", "verify", "/Users/sample/ud.apk"])
        with patch("sys.argv", args), patch.object(check, "check_source", return_value=("2.2", 55)), \
                patch.object(subprocess, "check_output", side_effect=[BADGING, failure]), \
                patch("sys.stderr", new_callable=StringIO) as errors, self.assertRaises(SystemExit):
            check.main()
        self.assertIn("apksigner", errors.getvalue())
        self.assertNotIn("sample", errors.getvalue())

    def test_public_candidate_needs_the_requested_app_revision(self):
        files = {}
        for abi, width, machine in [("arm64-v8a", 2, 183), ("armeabi-v7a", 1, 40), ("x86_64", 2, 62)]:
            files[f"lib/{abi}/libmelonDS-android-frontend.so"] = (
                b"\x7fELF" + bytes([width, 1]) + bytes(10) + bytes([3, 0, machine, 0]))
        name = "META-INF/version-control-info.textproto"
        good = f'  revision: "{APP}"\n'.encode()
        for data in (b"", good.replace(APP.encode(), PRIOR.encode()), good * 2):
            files[name] = data
            with self.assertRaisesRegex(ValueError, "revision"):
                check.check_abis(BytesIO(archive(files)), "public", APP)
        files[name] = good
        check.check_abis(BytesIO(archive(files)), "public", APP)
