# Applying the UD source patches

These instructions cover [UD Nightly 2.2.1/56](../current/RELEASE.md). For older packages follow the instructions bundled with that version.

Verify the complete ZIP against `DOWNLOADS-SHA256SUMS`, then extract it
and verify the inner `SHA256SUMS`. Use the app revision and core gitlink in
`BUILD-MANIFEST.json`. A local commit may be unavailable from the remotes.
In that case use the complete recursive source archive included in the ZIP.

## Exact starting revisions

| Component | Official source revision |
| --- | --- |
| Android app | `909647ba95ce903797e0112fedae570732bfd9cc` |
| Android core | `240e514e9978a1bd3c9c50e00230075f5bf85072` |

**Use just the app patch to build the full app.** It sets the submodule URL
and pins [the core at `0301a8a4`](https://github.com/Umberto-DEV/melonDS-android-lib/commit/0301a8a40a0808551c7ed4031d3c023d890025ec). Start with a clean checkout of
the stated Android app base. Keep your working project and its data backed up.

```sh
git apply --check --index /path/to/melonDS-UD-2.2.1-app-source.patch
git apply --index /path/to/melonDS-UD-2.2.1-app-source.patch
git submodule sync --recursive
git submodule update --init --recursive
```

Indexed patch application updates the core gitlink as well as files. The submodule
commands synchronize fork URLs and fetch the exact pinned core and other dependencies.
Check that `git submodule status --recursive` lists the expected core and
that every line starts with a space. Applying the core patch again would
repeat changes you already have.

The separate core patch is an alternative for developers working directly
from the official core revision listed above.

```sh
git apply --check --index /path/to/melonDS-UD-2.2.1-core-source.patch
git apply --index /path/to/melonDS-UD-2.2.1-core-source.patch
```

Stop if a check fails. Do not force patches onto a different revision.
For a reproducibility check, compare `git write-tree` to the corresponding
tree in `BUILD-MANIFEST.json`. This includes the staged file modes and the
app’s core gitlink.

To use the complete source instead of patches, extract
`melonDS-UD-nightly-2.2.1-source.zip` from the bundle. Its `source/` directory
includes the pinned core and other submodule sources, with their licenses.
A GitHub automatic source ZIP does not include submodule contents.

## Build and sign

Run the build from the extracted `source/` directory or the patched app checkout.
Use Java 21 and the SDK, NDK and CMake versions declared by the source.
To try it alongside the official Nightly, run
`sh ./gradlew :app:assembleGitHubNightlyDebug`. Give the separate `.dev`
package copies of your files.

For a release build, configure your signing key in untracked
`local.properties` as described in the [build instructions](../../README.md#building).
Then run the release task.

```sh
sh ./gradlew :app:assembleGitHubNightlyRelease
```

The GitHub release uses version code 56 and the display version
`2.2.1-UD GH (NIGHTLY)`. Reproduce the exact source/build metadata in the bundle's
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
