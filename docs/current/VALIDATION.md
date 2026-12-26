# Validation commands and evidence levels

## UD Nightly 2.2.1/56 checks

Use disposable data for the signed 55 → 56 update. Compare the package,
signing certificate, UID and first install time. Check saves, library access,
cheat selections, settings and controller layouts before the update and
after two cold starts. On a separate guest, confirm Android rejects the UD
release over a differently signed official Nightly. Verify the original app
is unchanged and the debug APK installs alongside it. Check the update
channel for each signer and package. With checks enabled, only a newer
UD release should trigger an offer in the public UD app. Repeat with
**Check for updates** off and confirm there’s no offer.

### Android regression checks

See [release results](RELEASE.md) for the checks completed on each build. The following instructions also cover checks that require physical hardware.

Run `EmulatorRumbleManagerTest` and `RumbleEventConflatorTest` for pause,
resume, controller changes and late pulses. On devices with two displays,
disconnect one display, pause with both hidden, then resume on one display.
Repeat with a controller attached during rumble. Check for stale frames,
a motor that stays active or a new vibration without input from the game.
Test drivers with and without EGL_KHR_wait_sync. Check for timeouts before
drawing conclusions about frame pacing.

The [package check](../../tools/README.md#candidate-check) records version,
gitlink, certificate, manifest, ABI and download consistency. The bundle records
the tested revision and distinguishes local runtime evidence from packaging checks.

- Run `EmulatorControlsTest`, `InputProcessorTest`, `NdsRomCacheSecurityTest`
  and `FileSystemRomsRepositoryTest` for lid state, hotplug controls, combined
  inputs, archive budgets and unavailable document trees.
- Run `tools/host-tests.sh` with the sanitized core and a homebrew test ROM.
  `SpuOutputLifetimeTest` compares live allocations after warmup and 24
  console lifetimes at 48 kHz. A 4 KiB allowance excludes small runtime
  changes. This isolates an output buffer leak from total process memory.
  On both 4 KiB and 16 KiB Android guests, run `JitInvalidationTest` and
  inspect the process logs after launching the renderer fixture. Check for
  shared memory creation, sizing and mapping errors as well as a passing
  test. The old redundant ftruncate could fail even when the mapping worked.
  Run `tools/host-tests/microphone/lifecycle/run.sh` for delayed disconnects
  and stop, resume and shutdown policy.
- Run `LibraryIdentityTest`, the shared touchscreen contract and the cheat search
  tests on the JVM. Exercise custom titles on narrow screens and enlarged text.
- On a disposable ARM64 Android guest, run `EmulatorSurfaceLifecycleAndroidTest`
  and `FrameMessageAndroidTest`. The first uses real GL, surface objects and a
  recording renderer. The latter measures message construction and decoding
  on ART. Neither measures physical frame presentation or touch latency.
- Run `RendererResourcesAndroidTest` to check two complete context lifetimes,
  repeated surface creation, actual GL background pixels, first-frame EGL and
  immediate teardown. Run `FrontendLaunchTest` alone on a fresh ARM64
  development guest with `frontendLaunch=true` and `dedicatedFixtureAvd=true`.
  The test provider moves one file between opens while keeping the same
  underlying file. Check both cold and warm launches and verify that a second
  file with the same name keeps its own save marker.
- On a fresh guest run `NotificationPromptAndroidTest` with
  `dedicatedPromptAvd=true` before granting notifications in the dedicated
  WorkManager test. Verify the prompt after choosing background progress,
  deny access and check that the pending request remains enqueued.
- Opt in to `LargeImportAndroidTest` with `largeImport=true` to stream 710,000
  generated rows into a disposable Room database under the ordinary heap limit.
  Sampled Java heap and PSS can miss transient peaks. An interrupted replacement
  must leave the previous count and enabled row intact.
- Use `rendererScale=1` and `rendererScale=3` separately in the opt-in GLES
  fallback test. Require two complete color cycles and unchanged preferences.
  An unsupported context exercises fallback only. Validate native GLES 3.2,
  simultaneous physical displays and sustained performance separately.

### Counting Android tests for the 2.2 series

Keep the raw `am instrument -w -r` output for each invocation with the app
and test APK digests, guest API, ABI, page size and runner arguments.
The 2.2/55 baseline reported 68 tests in the default run, including seven
assumptions. Require 61 passes and exactly those seven identities. Review any
change in the test inventory before adjusting the expected count.

```sh
python3 -B tools/check_instrumentation.py default.txt
python3 -B tools/check_instrumentation.py prompt.txt --case prompt
python3 -B -m unittest discover -s tools -p test_instrumentation.py -v
```

Check each isolated log with its own `--case`. A selected assumption fails
the check. The transcript alone cannot attest the installed APK or the flags.

| Case | Runner extras on a disposable guest | Evidence |
| --- | --- | --- |
| `prompt` | `dedicatedPromptAvd=true`, API 33+, before granting notifications | Request and denial |
| `work` | `realWorkManager=true`, fresh process | Cancellation and retry |
| `large` | `largeImport=true` | Streaming and rollback |
| `frontend` | `frontendLaunch=true dedicatedFixtureAvd=true` | Cold and warm caller identity |
| `rows` | `rowCapture=LABEL` | Visual review at each font scale |
| `capture` | `captureUi=true` | Visual review of cheat search and selectors |
| `gles` | `realGlesFallback=true dedicatedFixtureAvd=true rendererRequest=compute rendererScale=1` | Fallback on GLES 3.0/3.1 |

Use a separate `-e KEY VALUE` for each extra. Repeat GLES with software,
opengl and compute at 1× and 3×. Count captures separately from correctness
checks. A successful default run does not cover these seven cases.

## Historical refinement results

The historical refinement results below belong to app
`89053f0fd96ef2bc616849deb15900e1d6b09f43` and core
`fd7582400bb7e35fe0d36dbb0c89b6766c1a8f2e`, APK SHA-256
`72c3e4363f74da95e9e02df44fa3cba523ddf51ca2216e6992d220682926ec1b`.
They are retained to explain the permanent regression contracts.
Current release/build checks are in [RELEASE.md](RELEASE.md), and exact public
APK execution is in [POST-RELEASE-SMOKE.md](POST-RELEASE-SMOKE.md).

Work on `main`. Preserve existing files and run on a dedicated AVD with synthetic
inputs; never target a device by an implicit ADB default. Record APK hashes,
signing certificate, frontend Build ID, source diff and core revision before
claiming equivalence with any historical APK.

## Build and local checks

Use the repository's installed SDK/NDK and JDK21. From the repository root:

```sh
python3 tools/android-tests/renderer-fixture/generate.py
sh ./gradlew :app:testGitHubNightlyDebugUnitTest :app:assembleGitHubNightlyDebug :app:assembleGitHubNightlyDebugAndroidTest :app:lintGitHubNightlyDebug -Pandroid.injected.build.abi=arm64-v8a --max-workers=2 --console=plain
bash tools/host-tests/microphone/lifecycle/run-concurrency.sh
bash tools/host-tests/renderer-fallback/run.sh
bash tools/android-tests/build.sh --abi arm64-v8a
git diff --check
```

The generated original homebrew is only for the opt-in GLES test. No commercial
ROM, BIOS or user save is required by the new regressions. The concurrency and
renderer host harnesses preserve production source provenance and fail on
sanitizer diagnostics. They are not Android runtime or physical-driver evidence.

The final JVM XML contains 267 tests, zero failures/errors/skips. Lint contains
zero errors and 474 warnings. Do not add focused counts to the full suite total.

## Android ART and provider behavior

Install matching app/test APKs on a dedicated ARM64 AVD. Set `REFINEMENT_SERIAL`
explicitly. The tested package names below belong to the GitHubNightlyDebug
variant; confirm the installed runner if using another variant.

```sh
adb -s "$REFINEMENT_SERIAL" shell am instrument -w -r me.magnum.melonds.nightly.dev.test/androidx.test.runner.AndroidJUnitRunner
adb -s "$REFINEMENT_SERIAL" shell am instrument -w -r -e class me.magnum.melonds.common.workers.CheatImportWorkManagerTest -e realWorkManager true me.magnum.melonds.nightly.dev.test/androidx.test.runner.AndroidJUnitRunner
```

Require 52 status-code-zero passes and 3 assumption skips in the default suite,
then one pass in the separate WorkManager invocation. The runner prints 55 cases,
which includes the three opt-in skips. ADB exit zero alone does not establish a
successful test run. The opt-in UI and real-GLES paths are exercised separately.
Apply an outer bounded host watchdog; on timeout preserve evidence and stop only
the selected test/target processes before another run.

The final candidate passes on Android 13/API33 ARM64/4KiB and Android 15/API35
ARM64/4KiB/16KiB. The Android tests cover actual Room/JNI, remote provider opens,
pipes/offset descriptors and four BIOS copy/publication/cancellation cases.
The WorkManager case uses real scheduling, unique KEEP work and foreground
notification lifecycle, with only an isolated database dependency.

The cancellation oracle waits for actual blocked I/O, cancels, and requires
termination before the fixture provides EOF. Database contents must be identical
after failure/cancellation, then a fresh import must succeed. BIOS oracles require
exact bytes, source preservation, both stream closes before rename, an explicit
error on rename refusal, a named noncanonical partial when deletion is refused,
and a subsequent full retry. No provider test promises interruption of arbitrary
unchanged metadata queries or permanently blocked external I/O.

## Native Android and real GLES

After the NDK build, execute each target with an explicit serial:

```sh
bash tools/android-tests/run.sh --serial "$REFINEMENT_SERIAL" --test JitInvalidationTest
bash tools/android-tests/run.sh --serial "$REFINEMENT_SERIAL" --test MicInputGainTest
bash tools/android-tests/run.sh --serial "$REFINEMENT_SERIAL" --test MicSourceSwitchTest
bash tools/android-tests/run.sh --serial "$REFINEMENT_SERIAL" --test NandJniTest
bash tools/android-tests/run.sh --serial "$REFINEMENT_SERIAL" --test StorageNandTest
bash tools/android-tests/run.sh --serial "$REFINEMENT_SERIAL" --test RendererFallbackTest
```

All six targets pass on the three environments above. RendererFallbackTest
executes ten scenarios with exact extracted production function bodies and typed
factory adapters; the original function had seven sanitizer failures and three
success controls. This is distinct from the [whole-app GLES test](../../tools/android-tests/renderer-fixture/README.md),
which invokes the actual compiler/factory through normal Activity/JNI launch.
On a blank GLES3.1 API33 AVD, Software control, Compute failure and OpenGL failure
all pass with two advancing homebrew phases, actual presentation, unchanged
preferences and normal teardown. Follow that README's capability and watchdog
requirements; GLES3.2 or a skipped opt-in does not prove the failure path.

## Visual acceptance and remaining measurements

The native capture diagnostic uses an imported synthetic cheat database and
`-e captureUi true -e captureLabel NAME`, optionally `captureIme true` and
`captureImeDone true`. Inspect pixels and window bounds; a successful screenshot
operation is not a passing layout assertion. The final matrix covers 320dp
portrait, 640dp landscape, IT/EN, light/dark, real IME and large text; earlier
captures also cover 130% text. System-bar contrast was corrected after a real
white-on-white capture. Done returns the explicit actions without confirmation.

Native Activity rotation during external-provider BIOS copy, spoken TalkBack,
physical mic/controller/display behavior, ordinary startup duration and
CPU/GPU/energy comparisons remain separate gates. The selected GPU experiment
has not been executed; no GPU visibility or performance acceptance is claimed.
Do not use emulator timings, logical texture sizes or SurfaceFlinger refreshes
as physical Thor improvements.

Retain one canonical current build and previous verified fallback plus small
logs/XML, source hashes and reproducer scripts. Stop producers before removing
regenerable intermediates. Preserve original ROM/BIOS/save fixtures and the prior
campaign's unique evidence even when stored under a directory named `build`.
