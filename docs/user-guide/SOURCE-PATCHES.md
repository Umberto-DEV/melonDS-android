# Applying the UD source patches

These instructions cover the UD Nightly 2.2/55 candidate. For the
[published 2.1.1 package](https://github.com/Umberto-DEV/melonDS-android/releases/tag/ud-nightly-2.1.1)
use its own embedded build instructions, filenames and bases.

Verify the candidate ZIP against `DOWNLOADS-SHA256SUMS`, then extract it
and verify the inner `SHA256SUMS`. Use the app revision and core gitlink in
`BUILD-MANIFEST.json`. A local commit may be unavailable from the remotes.
In that case use the complete recursive source archive included in the ZIP.

## Exact starting revisions

| Component | Official source revision |
| --- | --- |
| Android app | `909647ba95ce903797e0112fedae570732bfd9cc` |
| Android core | `240e514e9978a1bd3c9c50e00230075f5bf85072` |

The Android app patch includes `.gitmodules` and the core gitlink, so it
reconstructs the complete app source revision. Start with a clean checkout of
the stated Android app base. Keep your working project and its data backed up.

```sh
git apply --check --index /path/to/melonDS-UD-2.2-app-source.patch
git apply --index /path/to/melonDS-UD-2.2-app-source.patch
git submodule sync --recursive
git submodule update --init --recursive
```

Indexed patch application updates the core gitlink as well as files. The submodule
commands synchronize fork URLs and fetch the exact pinned core and other dependencies.
Verify `git submodule status --recursive`; no entry should begin with `+` or `-`.
Do not then apply the core patch to that already updated core checkout.

The separate core patch is an alternative for developers working directly
from the official core revision listed above:

```sh
git apply --check --index /path/to/melonDS-UD-2.2-core-source.patch
git apply --index /path/to/melonDS-UD-2.2-core-source.patch
```

Stop if a check fails. Do not force patches onto a different revision. Each
patch was applied to a temporary index at its stated base; the resulting
complete index, including file modes and app gitlinks, matched the fork.

To use the complete source instead of patches, extract
`melonDS-UD-nightly-2.2-source.zip` from the bundle. Its `source/` directory
includes the pinned core and other submodule sources, with their licenses.
A GitHub automatic source ZIP does not include submodule contents.

## Build and sign

Run the build from the extracted `source/` directory or the patched app checkout.
Use Java 21 and the SDK, NDK and CMake versions declared by the source. Configure
your own signing key in untracked `local.properties`, following the main
[build instructions](../../README.md#building), then run:

```sh
sh ./gradlew :app:assembleGitHubNightlyRelease
```

The GitHub candidate uses version code 55 and the display version
`2.2-UD GH (NIGHTLY)`. Reproduce the exact source/build metadata in the bundle's
`BUILD-MANIFEST.json`; do not lower the version code of an existing installation.

Use the existing signing identity for the installation you intend to update.
The original developer can sign the patched source with their official key;
another developer's key cannot update that official installation. UD downloads
use the persistent UD key. An APK also needs the same application ID and an
allowed versionCode to update an existing package.

Before distributing a rebuilt APK, repeat the release checks and data-preserving
update tests. A successfully applied source patch is not Android runtime
acceptance. Commercial ROMs, personal saves, BIOS/firmware/NAND dumps, private keys and personal backups
are not part of these patches or source packages.
