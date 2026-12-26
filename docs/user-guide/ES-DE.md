# Launching UD Nightly from ES-DE on Android

If a game offers **Continue** in melonDS but looks like a fresh game in ES-DE,
stop before saving. Open the game from your library and back up the working
save. Make sure both apps use the same ROM and that melonDS can read it.

Starting in UD Nightly 2.2.1, a launch from ES-DE can reuse the library
entry even when melonDS is closed and Android shows different paths to the
same file. This happens automatically. Two separate copies can have identical
names and contents and still use different saves.

| Build | Launcher name | Package |
| --- | --- | --- |
| GitHub Nightly release | melonDS Nightly | `me.magnum.melonds.nightly` |
| Local Nightly profiling | melonDS Nightly | `me.magnum.melonds.nightly.perf` |
| Local Nightly debug | melonDS Nightly Dev | `me.magnum.melonds.nightly.dev` |

The two Nightly builds named “melonDS Nightly” have different package IDs.
Check the package ID when configuring ES-DE. Older profiling builds may
display “melonDS Nightly Perf”. Production builds use “melonDS”, “melonDS Dev”
or “melonDS Perf”. Updates must match the installed package and signing key.
Keep the original ROM path and library entry. The [update guide](UD-NIGHTLY.md#installation-and-data-preservation)
covers the official Nightly and UD builds.

## Check the failure first

Read the launch line in the ES-DE log. Check both the system default and the
per-game alternative emulator. The Android component should resolve to
`me.magnum.melonds.ui.emulator.EmulatorActivity` in the selected package.
With the Android SDK and the serial of your test device, check the installed
version and the package or label of a local APK.

```sh
PACKAGE=me.magnum.melonds.nightly
adb -s "$SERIAL" shell dumpsys package "$PACKAGE" | grep -E 'versionCode=|versionName='
adb -s "$SERIAL" shell cmd package resolve-activity --brief \
  -n "$PACKAGE/me.magnum.melonds.ui.emulator.EmulatorActivity"
aapt2 dump badging "$APK" | grep -E '^package:|^application-label'
```

For a local profiling installation set `PACKAGE=me.magnum.melonds.nightly.perf`.
The action must be `$PACKAGE.LAUNCH_ROM`. Android needs a readable
`content://` URI in the intent's data field with the read flag. A custom
`uri` extra alone cannot provide this grant. See the [Android FileProvider
contract](https://developer.android.com/reference/androidx/core/content/FileProvider).

## Prepare the smallest override

Use the Android `es_systems.xml` for the installed ES-DE version and its
current SAF mode. The [ES-DE Android systems](https://gitlab.com/es-de/emulationstation-de/-/tree/v3.5.0/resources/systems/android)
show the 3.5.0 layout. Check for local customizations before editing.
Keep an off-device backup of the current XML, system settings and game list.
From the Android source root run the generator against a local copy.

```sh
python3 -B tools/esde_config.py --systems "$SYSTEMS_XML" \
  --package "$PACKAGE" --output ./review-nds
```

The new directory contains two files. `es_find_rules.xml` defines only
`MELONDS-NIGHTLY`. `es_systems.xml` contains the complete `nds` definition
and preserves its other commands. The chosen command uses
`%DATA%=%ROMPROVIDER%` so the frontend can grant access. The generator
refuses duplicate or missing matches and never writes to a device.

Compare both files with your current `custom_systems` entries. Merge only the
matching rule and Nintendo DS command if overrides already exist. Preserve
other systems and other emulators. Reload ES-DE and select the Nightly entry
for Nintendo DS. Check individual overrides as well.

## Verify and roll back

On a disposable copy, open the game in the library first. Give it a distinct
display name. Check the original save location and enabled cheats. Launch
the same document from the frontend and verify the same name, progress and
save selection. Close melonDS fully and repeat the ES-DE launch. Check
the save again before writing anything. Launching the same file while the
game runs should keep the session.
A different file with the same name should still ask before switching.
Providers exposing only streams may leave the app unable to confirm identity.
Keep the confirmation in that case.

If the test fails, close the test session and restore only the modified
entries from the backup. Remove newly created override files only if unchanged
since the test. Restore any changed per-game selection and reload ES-DE.
Leave app data, URI grants and cheat activation states intact.
