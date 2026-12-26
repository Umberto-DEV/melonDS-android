# Official source integration

## UD Nightly 2.2.1/56

The [official app](https://github.com/rafaelvcaetano/melonDS-android/commit/909647ba95ce903797e0112fedae570732bfd9cc)
and [official core](https://github.com/rafaelvcaetano/melonDS-android-lib/commit/240e514e9978a1bd3c9c50e00230075f5bf85072)
remain the patch bases. The [UD core](https://github.com/Umberto-DEV/melonDS-android-lib/commit/0301a8a40a0808551c7ed4031d3c023d890025ec) differs from 2.2
only in its README.

UD adds update channel selection to the existing Android installer. Starting
with 2.2.1, the public UD Nightly checks the fork’s latest release. Official
Nightly builds keep the upstream channel. Debug, profiling and other signing
identities get no in-app Nightly update. Keep the existing installation and
[update from UD 2.2 manually](../user-guide/UD-NIGHTLY.md#installation-and-data-preservation).

For [clock sync on resume](bugs/rtc-resume.md), an existing UD choice
takes priority. If only the upstream choice exists in the same settings
file, melonDS uses that value. Sync stays off by default.

On a cold launch, the Android app checks both open file descriptors when
a frontend passes a ROM under a different path. Matching device and inode
numbers identify the same regular file. A name match alone can’t link a
second copy to the first copy’s save. A provider that only exposes a stream
may prevent a match. See [setup](../user-guide/ES-DE.md),
[validation](VALIDATION.md) and [external launch credits](FEATURES.md).

## UD Nightly 2.2/55

The official [Nightly build](https://github.com/rafaelvcaetano/melonDS-android/actions/runs/44652748378)
uses [app 909647ba](https://github.com/rafaelvcaetano/melonDS-android/commit/909647ba95ce903797e0112fedae570732bfd9cc)
and the [Android core at 240e514e](https://github.com/rafaelvcaetano/melonDS-android-lib/commit/240e514e9978a1bd3c9c50e00230075f5bf85072).
UD merges both histories with app `aadd80ad` and core `83d443c5`.
The merged core at `71a1adf4` is followed by UD core
`485ef16249bdc7f05ca13f35bccae422c1d8f22c`, which frees the SPU output
buffer on destruction. Core `18a82444f447fc484a2bf1a6748365305518038b`
sets Android JIT shared memory size once at creation. Both the [NDK API](https://developer.android.com/ndk/reference/group/memory)
and the legacy ashmem path already specify the size. It reserves ftruncate
for POSIX shared memory and reports errors from creation and mapping.

The app uses Oboe's shared callback ownership directly
and sets the existing clock correction once before emulation starts.
The [Oboe wrapper](https://github.com/google/oboe/blob/main/src/common/StabilizedCallback.cpp)
previously added work to short callbacks. Check low-latency output and
disconnect recovery separately on each audio route.

UD also submits the display fence before returning to the producer and
checks the wait result in both contexts. See the [EGL fence specification](https://registry.khronos.org/EGL/extensions/KHR/EGL_KHR_fence_sync.txt).
Android builds map checkout paths to relative paths in native diagnostics.
The candidate check rejects common home directory prefixes in packaged
libraries and checks the public APK revision against the selected commit.

| Official change | Integration in UD |
| --- | --- |
| Rafael Caetano, `6ab2186e` | Keep one unbuffered dispatch on touch down, plus existing cancellation and pointer handoff. Discard motion left over after replacing a handler. |
| Rafael Caetano, `663bc688` | Remove the large heap request. Keep streamed cheat imports, bounded work and transaction rollback. |
| Rafael Caetano, `577ed570` | Defer the notification prompt to background progress. Retain the single lifecycle observer and the existing import worker. |
| Rafael Caetano, `aaf263d2` | Integrate search and row changes with UD selectors, location, pending edits and search cancellation. The global toolbar matches folder names and their contents. Inside a folder, only matching entries and selector labels appear. |
| Rafael Caetano, `909647ba` | Offer Compute on GLES 3.2. Retain software fallback after an initialization failure. |
| NeytotheNey, `af6834c9`, merged by Rafael Caetano in [core PR 21](https://github.com/rafaelvcaetano/melonDS-android-lib/pull/21) | Use scalar atomic storage for bin counts, with matching prefix reads and unchanged buffer layout. Mali driver behavior requires hardware testing. |

The frame coordinator puts the two halves of the deadline in the existing
[message arguments](https://developer.android.com/reference/android/os/Message#arg1).
The render thread retains its previous scheduling policy. Each display separately
remembers a [surface destruction](https://developer.android.com/reference/android/view/SurfaceHolder.Callback)
until the renderer can release the old target. This protects the transition
even if Android reuses a wrapper at the same size. No game-specific checks
or resolution, palette, timing or filtering overrides are involved.

## Cheat search reconciliation — 8 November 2026

UD Nightly 2.1/53 (and its successor 2.1.1/54, which keeps the same official app) integrates official app
`273211564bea8f9da0c9fe71b4006a06f5d4a2b5` from fork parent
`a2668004e75d5f90f921d3a971f1c079a867a144`. The four incoming commits are
[takanuva15's PR #1677](https://github.com/rafaelvcaetano/melonDS-android/pull/1677)
and Rafael Caetano's merge. Their authorship and commits are retained.
Core `83d443c5` is unchanged; this integration changes no save or database format.

The upstream toolbar search, shared cheat options menu and pending-toggle
snapshots are retained. Toolbar search reuses UD's indexed selector destinations:
plain cheat rows support toggle/edit/delete, while family and generated option
rows open the explicit picker. Finding an option does not enable it.
The prior folder search and its navigation remain available. Index creation and
toolbar filtering run on Dispatchers.Default. A folder-name match includes its
cheats; folder-scoped searches use IDs so equal folder names remain separate.
Deletion retains effective pending state, removes obsolete pending IDs and undo
restores into the result's original folder with the existing exclusion rules.

Initial focused tests reproduced the missing toolbar and stale pending-folder
snapshot. The first integration additionally reproduced missing generated
options and results crossing identical folder names. An initial checkbox
assertion was an invalid test assumption about passive semantics, not a product
defect. [Current release evidence](RELEASE.md) records final checks and limits.
Cold-cache builds exposed missing dependency metadata checksums; each added
artifact was compared byte for byte with official Maven Central while strict
Gradle verification stayed enabled. Dependency versions were unchanged.

The cumulative app source patch starts at the current official app revision and
includes the full app tree, fork submodule configuration and exact core gitlink.
[Patch instructions](../user-guide/SOURCE-PATCHES.md) use indexed application.
The release packaging tool checks complete temporary-index tree equality and
reads back recursive source archives against committed Git objects.

## Earlier official reconciliation — 6 November 2026

6 November 2026. Source integration joins UD `e5184229bf90c45b1762fcca132f9987813f73c7` with official `feab12e597402565d245796669b2d0597f4b860d`, including its six commits after `fa214944`. The pinned core remains `06f3df985f67416368e0716174b7f06934a10229`; no native-core change is part of this integration.

## Resulting behavior

- Integrate the official PackageInstaller session update flow, explicit download-failure status, localized download label, cursor lifetime and complete removal of the old UpdateContentProvider/manifest/XML paths. Retain ContextCompat receiver registration. Android remains responsible for package/version/signing compatibility.
- Integrate archive failure messages with the selected ROM URI and the upstream large-heap request. Retain serialized extraction, heap-aware SevenZ memory limits, expanded-byte limits, nullable ZIP-size handling, bounded traversal and transactional cache replacement. A large-heap request does not establish that a device grants additional memory or that arbitrary archives will fit.
- Retain immutable Action revisions and minimal explicit SDK provisioning in all workflows, already implementing the official setup-android v4 change with the pinned v4.0.4 action. Keep fork verification, signing and publication boundaries.
- Retain default-off, forward-only RTC correction and the stopped-session resume guard. Preserve library removal, save/import recovery, settings and all earlier UD corrections.

## Verification

Local verification passed with Java21 and the configured Android SDK: **367 app +4 API tests,371 total**, zero failures/errors/skips; ARM64 GitHub Nightly debug APK assembled; lint reported zero errors and 479 warnings. The changed source/configuration stayed unchanged throughout the accepted run. The source diff against the UD parent, excluding documentation, has SHA-256 `c7fedafbaf62ba3f4abd109d91e839b4a43c8ef6f9daff85993204f4d6dbcc37`.

The first integration test run exposed four API28 fixture failures: Robolectric did not grant the app's declared/requested signature-level dynamic-receiver permission. The fixture now verifies that declaration/request and grants exactly that permission in the shadow; all eight updater cases then passed before the full run. Production receiver guards were unchanged. Archive component tests cover URI/name/throttle behavior, decoder closure and best-effort notification failure handling on API28/35. Updater callback tests cover API28/33; they do not execute real APK copy/fsync/commit or Android signing decisions.

The source checks above belong to integration `7f8b9026`, which subsequently
passed its exact CI. [Current release](RELEASE.md) and [post-release smoke](POST-RELEASE-SMOKE.md)
record the packaged successor and later execution. Earlier candidate evidence
is retained under its exact identities in the [library-entry dossier](bugs/library-entry-removal.md).
