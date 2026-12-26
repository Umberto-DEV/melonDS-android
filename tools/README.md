# tools/

## Release bundle

`release_bundle.py` packages an existing APK and an exact committed app revision.
Initialize all recursively pinned submodules locally first; the tool does not
fetch, build, sign, tag or publish. It reads committed blobs, preserving executable
modes and symlinks, and refuses tracked private notes or keys in source or patch
inputs. Untracked work is excluded. Commit the complete intended public source
before selecting its revision.

```sh
python3 tools/release_bundle.py --revision EXACT_APP_COMMIT_SHA \
  --app-base 909647ba95ce903797e0112fedae570732bfd9cc \
  --core-base 240e514e9978a1bd3c9c50e00230075f5bf85072 \
  --apk /path/to/verified.apk --output /path/to/new-empty-release --version 2.2.1 \
  --release-date 2026-12-26 \
  --verification-report /path/to/build-and-test-evidence.json
python3 -m unittest discover -s tools -p test_release_bundle.py -v
```

The optional verification report is a JSON object copied as caller declarations;
it does not cause the tool to accept build, signature or runtime checks. Record
the exact APK hash, app/core revisions, build configuration, version code and
actual checks/limitations in that report. The generated manifest distinguishes
these declarations from the patch/tree and ZIP readback checks it performs.
All app/core source patches include complete Git changes, including gitlinks,
`.gitmodules`, documentation, modes, deletions and binary files. Each patch is
applied at its stated base in a temporary index and must reconstruct the full
target tree. The recursive source ZIP includes all pinned dependency licenses.

Publish exactly these three release assets, selecting each named file explicitly:

- `app-gitHub-nightly-release.apk`
- `melonDS-UD-nightly-2.2.1.zip`
- `DOWNLOADS-SHA256SUMS`

`DOWNLOADS-SHA256SUMS` contains exactly the APK and full ZIP hashes. The complete
ZIP already contains the APK, source ZIP, both app/core source patches, licenses,
README, build manifest and payload `SHA256SUMS`. The tool also retains these
payloads and the legacy `BUNDLE-SHA256SUMS` locally for inspection; upload only
the three named assets above, without a wildcard over the output directory.
Preserve the bytes of already published APKs and ZIPs when simplifying an
existing release's asset list.

The optional release date defaults to the current UTC date. The generated source
recipe applies the app patch with `--index`, synchronizes submodule URLs and then
initializes the exact index pins recursively.
Existing nonempty outputs are refused, and the storage estimate reserves
at least 10 GiB. Packaging success does not establish Android update safety.

## Candidate check

Run this before creating the new tag. The example uses the predecessor of 2.2.1. For the next release, supply the preceding published UD tag and the new exact revisions.

Run with the Android SDK build tools on PATH and a trusted certificate
fingerprint from the preceding installation on the same channel.
Use the exact commit and expected core recorded for the build.

```sh
python3 -B -m unittest discover -s tools -p test_check_candidate.py -v
python3 -B tools/check_candidate.py --revision "$APP_SHA" --core "$CORE_SHA" \
  --previous-tag ud-nightly-2.2 --channel public \
  --certificate-sha256 "$EXPECTED_CERT" --apk "$APK" --downloads "$DOWNLOADS"
```

To prepare the public download directory in one step, replace
`--downloads "$DOWNLOADS"` with `--package-to "$NEW_DIRECTORY" --release-date "$DATE" --verification-report "$REPORT"`.
The command takes the version from the checked commit and the patch bases from
`release_bundle.py`, runs the builder after the signed APK passes, then reopens
and verifies the output. Use a new directory and a public-safe JSON report.

For a local ARM64 profiling build use `--channel private`, the corresponding
certificate and no downloads option. The checker reads committed docs and
AppConfig, checks the preceding tag, and verifies the actual signed package,
frontend ELF headers, and optionally both public downloads. It does not
install the APK or prove its runtime behavior or build provenance.

## ES-DE Android

Use [the frontend guide](../docs/user-guide/ES-DE.md) to prepare an offline
Nintendo DS override with `esde_config.py`. Run the synthetic tests with
`python3 -B -m unittest discover -s tools -p test_esde_config.py -v`.

## Host tests

The [NAND/FatFs](host-tests/nand-fat/README.md) and
[RTC resume](host-tests/rtc-resume/README.md) integration controls link the real
core and also run as Android native executables. Their scope is narrower than
whole-app ART or device validation.

Run the standard host suite on a supported JIT host with a generated fixture.

```sh
python3 tools/android-tests/renderer-fixture/generate.py
REQUIRE_CORE_TESTS=1 REQUIRE_JIT_DIFFERENTIAL=1 \
  MELONDS_TEST_ROM="$PWD/app/src/androidTest/assets/fallback-homebrew.nds" bash tools/host-tests.sh
```

The runner calls `tools/core-host-sanitize.sh` before linking the three tests in
`host-tests/jit/`, including on a warm build. Set `CMAKE_BIN` to your CMake
executable if needed. Failed refreshes or missing archives fail the suite.
Use a fresh build directory after restoring sources with preserved timestamps.
The standalone cart and cheat runners refresh the same core. Serialize these runs.

- `JitInvalidationTest` uses its own synthetic cartridge to check 16-byte
  invalidation and DTCM literal handling.
- `SpuOutputLifetimeTest` checks live ASan allocations over 24 console lifetimes.
- `JitDifferentialTest` compares both screens every 60 frames for 600 frames
  per engine. An explicitly supplied but unreadable or empty fixture fails.

CI requires a supported backend with `REQUIRE_CORE_TESTS=1`. Intel macOS lacks
that backend. Without `MELONDS_TEST_ROM`, the differential test is reported as
skipped. Require it separately with `REQUIRE_JIT_DIFFERENTIAL=1` for acceptance.
Check the runner without a native build using
`python3 -B -m unittest discover -s tools -p test_host_runner.py -v`.
UBSan findings fail the host checks by default. Leak detection remains disabled
in the core harness. DNS packet tests run separately without sanitizers.

## HWASan opt-in (debug builds)

Build with a native sanitizer enabled (e.g. HWASan on device):

```
sh ./gradlew :app:assembleGitHubNightlyDebug -PnativeSanitize=hwaddress -Pandroid.injected.build.abi=arm64-v8a
```

Requirements: an AVD or device with an arm64 ABI running API 34+, and NDK 27+ (HWASan needs
a recent enough runtime and tag-checking support). It only applies to the `debug` build type.

Reading crashes: `adb logcat -b crash` for the HWASan report, then resolve native symbols
with `ndk-stack`, pointing it at the unstripped objects under
`app/build/intermediates/cxx/Debug/*/obj/arm64-v8a`.

On Android 14+ an HWASan-built APK can run on a regular (non-HWASan) device or emulator, but
only if it ships a `wrap.sh` that sets `LD_HWASAN=1` (see
https://developer.android.com/ndk/guides/hwasan and .../wrap-script); without it dlopen fails
with `TLS symbol "(null)" in dlopened libclang_rt.hwasan-aarch64-android.so`. When
`nativeSanitize` is set, the `debug` build type packages `tools/hwasan-resources/lib/arm64-v8a/wrap.sh`
via a `resources` source set (Android Studio only packages `.so` files straight from `lib/`)
and turns on `useLegacyPackaging`, as the guide requires. Before Android 14 this doesn't work
at all: you need an HWASan build of Android (e.g. a prebuilt Pixel image).
