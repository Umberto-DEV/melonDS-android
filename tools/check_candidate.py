#!/usr/bin/env python3
"""Check an exact UD candidate against its predecessor, signed APK and optional public bundle."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import subprocess
import zipfile

from release_bundle import APP_BASE, CORE_BASE, exact_commit, git, package


CONFIG = "buildSrc/src/main/kotlin/AppConfig.kt"
DOCS = ("README.md", "docs/current/README.md", "docs/maintenance/README.md", "docs/user-guide/UD-NIGHTLY.md")
CORE_DIR = "melonDS-android-lib"
APK = "app-gitHub-nightly-release.apk"
VERSION = r"(?:0|[1-9][0-9]*)(?:\.(?:0|[1-9][0-9]*)){1,2}"


def app_version(repo, revision):
    config = git(repo, "show", revision + ":" + CONFIG).decode()
    names = re.findall(r'^\s*const val versionName\s*=\s*"(' + VERSION + r')-UD"\s*$', config, re.M)
    codes = re.findall(r"^\s*const val versionCode\s*=\s*([1-9][0-9]*)\s*$", config, re.M)
    if len(names) != 1 or len(codes) != 1:
        raise ValueError(f"{revision}: expected one UD versionName and versionCode in {CONFIG}")
    return names[0], int(codes[0])


def check_source(repo, revision, core, previous_tag):
    exact_commit(repo, revision)
    exact_commit(repo / CORE_DIR, core)
    pin = git(repo, "ls-tree", revision, "--", CORE_DIR).decode().strip()
    if pin != f"160000 commit {core}\t{CORE_DIR}":
        raise ValueError("Unexpected core gitlink in the app commit")
    if not re.fullmatch("ud-nightly-" + VERSION, previous_tag):
        raise ValueError("Use the preceding ud-nightly-V tag")
    previous = git(repo, "rev-parse", "--verify", "refs/tags/" + previous_tag + "^{commit}").decode().strip()
    git(repo, "merge-base", "--is-ancestor", previous, revision)
    old_version, old_code = app_version(repo, previous)
    if previous_tag != "ud-nightly-" + old_version:
        raise ValueError("Previous tag disagrees with AppConfig")
    version, code = app_version(repo, revision)

    def number(value):
        parts = [int(n) for n in value.split(".")]
        return parts + [0] * (3 - len(parts))

    if number(version) <= number(old_version) or code <= old_code:
        raise ValueError("Both UD version and versionCode must increase")
    if "ud-nightly-" + version in git(repo, "tag", "--list", "ud-nightly-*").decode().splitlines():
        raise ValueError("Candidate tag already exists locally")
    expected = f"UD Nightly {version}/{code}"
    for path in DOCS:
        text = git(repo, "show", revision + ":" + path).decode()
        first = re.search(r"UD\s+Nightly\s+[0-9.]+/[0-9]+\b", text)
        if not first or first.group() != expected:
            raise ValueError(f"{path}: expected first release identity to be {expected}")
    return version, code


def check_manifest(badging, signer, channel, certificate, version, code):
    private = channel == "private"
    package = "me.magnum.melonds.nightly" + (".perf" if private else "")
    label = version + "-UD GH (NIGHTLY)" + (" (PROFILING)" if private else "")
    headers = re.findall(r"^package: (.*)$", badging, re.M)
    if len(headers) != 1:
        raise ValueError("Missing or ambiguous APK package")
    for field, expected in (("name", package), ("versionName", label), ("versionCode", str(code))):
        if re.findall(r"(?:^| )" + field + r"='([^']*)'", headers[0]) != [expected]:
            raise ValueError(f"Unexpected APK {field}, expected {expected}")
    if re.search(r"^application-debuggable\b", badging, re.M):
        raise ValueError("Debuggable APK is not a candidate")
    launcher = "melonDS Nightly" + (" Perf" if private else "")
    names = re.findall(r"^application-label(?:-[^:]+)?:'([^']*)'$", badging, re.M)
    if f"application-label:'{launcher}'" not in badging.splitlines() or set(names) != {launcher}:
        raise ValueError(f"Every launcher label must be {launcher}")
    expected = certificate.replace(":", "").lower()
    digests = re.findall(r"^Signer #[0-9]+ certificate SHA-256 digest: (\S+)\s*$", signer, re.M)
    if not re.fullmatch(r"[a-f0-9]{64}", expected) or [d.lower() for d in digests] != [expected]:
        raise ValueError("Expected one signer matching the trusted SHA-256 certificate")


def check_abis(apk, channel, revision=None):
    # ELF class and e_machine in each supported little-endian Android ABI.
    expected = {"arm64-v8a": (2, 183)}
    if channel == "public":
        expected.update({"armeabi-v7a": (1, 40), "x86_64": (2, 62)})
    with zipfile.ZipFile(apk) as archive:
        names = archive.namelist()
        abis = {name.split("/")[1] for name in names if re.fullmatch(r"lib/[^/]+/[^/]+\.so", name)}
        if abis != set(expected) or len(names) != len(set(names)):
            raise ValueError("Incorrect APK ABI set or duplicate archive entries")
        for abi, (width, machine) in expected.items():
            name = f"lib/{abi}/libmelonDS-android-frontend.so"
            if name not in names:
                raise ValueError(f"Missing frontend for ABI {abi}")
            with archive.open(name) as lib:
                header = lib.read(20)
            if (header[:6] != b"\x7fELF" + bytes([width, 1])
                    or header[16:20] != bytes([3, 0, machine, 0])):
                raise ValueError(f"Unexpected frontend ELF header for {abi}")

        # Stripping debug symbols does not remove __FILE__ in native diagnostics.
        # Report neither the matched string nor the APK path.
        for name in names:
            if name.endswith(".so"):
                data = archive.read(name)
                if any(marker in data for marker in (b"/Users/", b"/home/", b"\\Users\\", b"/private/var/folders/")):
                    raise ValueError("Embedded local build path in native library")
        if channel == "public" and revision is not None:
            metadata = "META-INF/version-control-info.textproto"
            info = archive.read(metadata) if metadata in names else b""
            if re.findall(rb'^\s*revision:\s*"([^"]+)"\s*$', info, re.M) != [revision.encode()]:
                raise ValueError("Public APK revision mismatch")


def sha256(stream):
    digest = hashlib.sha256()
    for chunk in iter(lambda: stream.read(1024 * 1024), b""):
        digest.update(chunk)
    return digest.hexdigest()


def verify_sums(label, data, hashes):
    expected = sorted(f"{digest}  {name}" for name, digest in hashes.items())
    if sorted(data.decode().splitlines()) != expected:
        raise ValueError(f"{label} mismatch")


def bundle_name(version):
    return f"melonDS-UD-nightly-{version}.zip"


def check_bundle(stream, downloads_sums, apk_hash, apk_size, version, revision, core):
    verify_sums("DOWNLOADS-SHA256SUMS", downloads_sums, {APK: apk_hash, bundle_name(version): sha256(stream)})
    stream.seek(0)
    source = f"melonDS-UD-nightly-{version}-source.zip"
    payload = {APK, source, "BUILD-MANIFEST.json", "LICENSE", "README.txt",
               f"melonDS-UD-{version}-app-source.patch", f"melonDS-UD-{version}-core-source.patch"}
    with zipfile.ZipFile(stream) as archive:
        if sorted(archive.namelist()) != sorted(payload | {"SHA256SUMS"}):
            raise ValueError("Unexpected bundle payload")
        hashes = {}
        for name in payload:
            with archive.open(name) as member:
                hashes[name] = sha256(member)
        verify_sums("SHA256SUMS", archive.read("SHA256SUMS"), hashes)
        if hashes[APK] != apk_hash or archive.getinfo(APK).file_size != apk_size:
            raise ValueError("Bundled APK differs from the signed candidate")
        manifest = json.loads(archive.read("BUILD-MANIFEST.json"))
        if (not isinstance(manifest, dict) or manifest.get("schema_version") != 1
                or manifest.get("version") != version
                or manifest.get("apk") != {"file": APK, "sha256": apk_hash, "size": apk_size}):
            raise ValueError("Bundle manifest version or APK mismatch")
        for key, fields in (("app", {"revision": revision, "base": APP_BASE}),
                            ("core", {"path": CORE_DIR, "revision": core, "base": CORE_BASE}),
                            ("source", {"file": source, "sha256": hashes[source]})):
            record = manifest.get(key)
            if not isinstance(record, dict) or any(record.get(k) != v for k, v in fields.items()):
                raise ValueError(f"Bundle manifest {key} mismatch")


def verify_downloads(directory, apk_hash, apk_size, version, revision, core):
    with (directory / APK).open("rb") as standalone:
        if sha256(standalone) != apk_hash:
            raise ValueError("Standalone public APK mismatch")
    with (directory / bundle_name(version)).open("rb") as bundle:
        check_bundle(bundle, (directory / "DOWNLOADS-SHA256SUMS").read_bytes(),
                     apk_hash, apk_size, version, revision, core)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repo", type=Path, default=Path.cwd())
    parser.add_argument("--revision", required=True, help="exact app commit SHA")
    parser.add_argument("--core", required=True, help="expected core commit SHA")
    parser.add_argument("--previous-tag", required=True, help="preceding published UD tag")
    parser.add_argument("--apk", type=Path, required=True)
    parser.add_argument("--channel", choices=("public", "private"), required=True)
    parser.add_argument("--certificate-sha256", required=True, help="known signer digest for this channel")
    output = parser.add_mutually_exclusive_group()
    output.add_argument("--downloads", type=Path, help="existing public release_bundle.py output directory")
    output.add_argument("--package-to", type=Path, help="create and check a new public bundle here")
    parser.add_argument("--release-date", help="ISO date for a new bundle")
    parser.add_argument("--verification-report", type=Path, help="public JSON evidence for a new bundle")
    args = parser.parse_args()
    if args.channel == "private" and (args.downloads or args.package_to):
        parser.error("--downloads and --package-to are only valid for a public release")
    if args.package_to:
        if not (args.release_date and args.verification_report):
            parser.error("--package-to needs --release-date and --verification-report")
    elif args.release_date is not None or args.verification_report is not None:
        parser.error("Provide a release date and report only with --package-to")
    downloads = args.package_to or args.downloads
    try:
        version, code = check_source(args.repo.resolve(), args.revision, args.core, args.previous_tag)
        apk = args.apk.resolve(strict=True)
        badging = subprocess.check_output(["aapt", "dump", "badging", apk], text=True, stderr=subprocess.PIPE)
        signer = subprocess.check_output(["apksigner", "verify", "--print-certs", apk], text=True, stderr=subprocess.PIPE)
        check_manifest(badging, signer, args.channel, args.certificate_sha256, version, code)
        check_abis(apk, args.channel, args.revision)
        with apk.open("rb") as handle:
            apk_hash = sha256(handle)
        if args.package_to:
            package(argparse.Namespace(repo=args.repo, revision=args.revision, app_base=APP_BASE,
                                       core_base=CORE_BASE, version=version, apk=apk, output=args.package_to,
                                       release_date=args.release_date, verification_report=args.verification_report))
        if downloads:
            verify_downloads(downloads, apk_hash, apk.stat().st_size, version, args.revision, args.core)
    except subprocess.CalledProcessError as exc:
        parser.error(f"{Path(exc.cmd[0]).name} failed (exit {exc.returncode})")
    except OSError as exc:
        parser.error(f"Cannot access candidate inputs or tools ({type(exc).__name__})")
    except (ValueError, zipfile.BadZipFile) as exc:
        parser.error(str(exc) or "Check the predecessor tag and commit ancestry")
    print(f"UD Nightly {version}/{code} {args.channel} APK SHA-256 {apk_hash}")
    print(f"App {args.revision} core {args.core} downloads {'checked' if downloads else 'not checked'}")


if __name__ == "__main__":
    main()
