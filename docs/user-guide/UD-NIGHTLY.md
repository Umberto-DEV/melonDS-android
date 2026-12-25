# UD Nightly: features, fixes and updates

## UD Nightly 2.2/55 candidate

Open a game's details to select and copy its full filename. A custom name can
use two lines in the library. Clear it to display the original title. Renaming
a title leaves the file and save paths alone.

When you hide the touch controls, they stay hidden if you reconnect a second
display. If you closed the DS lid manually, waking the phone keeps it closed
until you use the lid control again. Your button mappings stay in place.
If you leave the game screen during a vibration, rumble stops. Returning
to the game waits for a new vibration from the game.

Use the search field in the folder list to find a folder or jump to a
matching cheat or selector option. The toolbar searches across all folders
and includes the entries of any folder whose name matches. Open a folder
first to search just its entries and options. Typing leaves selections
unchanged. Tapping an individual cheat in toolbar results toggles it.

On Android 13 and later, the import dialog asks for notification access
when you send progress to the background if permission is still needed.
You can keep watching the import in the app.

On devices advertising OpenGL ES 3.2 you can select Compute under video
settings. Start at 1×. If graphics look wrong, select Software again. Support
for the API alone cannot establish that a specific GPU driver renders correctly.

The [2.2 candidate](../current/UPSTREAM.md) integrates Android Nightly
app `909647ba` and core `240e514e`. Check the release notes for the exact
source and APK included in a download.

The current public release is [UD Nightly 2.1.1/54](../current/RELEASE.md),
including official app `27321156` and upstream RTC PR #1664. Resume
synchronization exists upstream; UD retains its existing default-off,
forward-only, 30-second policy and preference key.

## Frontend launches

[Check the ES-DE setup](ES-DE.md) if a frontend cannot find the correct
package or if it passes the file without read access. When the same regular
file returns under another readable URI, the running game stays open.
An unavailable storage tree keeps its cached game names and play history
until the provider can be checked again.

## BIOS and firmware setup

Guided setup checks the files selected for DS and DSi mode and reports the results separately. A failed or incomplete copy is rejected before it becomes the active setting. Errors identify the failed step and allow retry.

Provide your own valid dumps. File checks do not authenticate a dump or provide missing system files. DSi setup and DS direct boot have different requirements; a successful DS game does not validate a DSi NAND.

[Setup implementation and tests](../current/FEATURES.md) · [Incomplete-copy checks](../current/VALIDATION.md)

## Online connection settings

The app exposes the firmware's three Nintendo WFC connection slots. You can name each connection, change its primary and secondary DNS, and enable or disable it. The pause menu provides connection toggles. Changes are written to the applicable firmware configuration.

This is configuration support, not a new multiplayer implementation. Game compatibility, access-point behavior and server availability require separate testing. Keep a backup of custom firmware before editing it.

[Wi-Fi feature scope and tests](../current/FEATURES.md)

## Cheat search and import

In toolbar search, press Back once to clear a nonempty query and again to
close search. To jump to a cheat without toggling it, use the field in the
folder list.

For supported Action Replay code families, grouped selectors replace long lists of similar codes with a species, level or nature choice. Compatibility depends on the ROM revision and code set; a selector does not make arbitrary codes safe for another ROM.

XML and DAT imports have size and work limits. Failed or cancelled imports
roll back the replacement. A successful reimport replaces the imported
entries and resets their selections. Keep your existing database when
updating the app.

[Search, selector and contributor details](../current/FEATURES.md) · [Database preservation and retry](../current/VALIDATION.md) · [Additional parser limits](../current/security/README.md)

## Settings and controls

The existing upstream settings/layout backup manager is available from the app. Restore validates imported settings, and controller settings are refreshed afterward. Keep game saves and system files in a separate verified backup: a settings export is not a complete backup of every file the emulator can use.

Additional options include hold to fast-forward, combination hotkeys and fast-forward mute. Sleep/wake handling follows the emulated lid sequence. Optional clock synchronization only moves time forward and is off by default. Fast-forward mute does not fix every audio timing or resampling problem.

[Features and original contributors](../current/FEATURES.md) · [Save and lifecycle regressions](../current/VALIDATION.md)

## What the fixes change

| Area | Previous behavior | Corrected behavior and evidence |
| --- | --- | --- |
| Cheat imports | A failed import could replace or damage the old database | Import is committed as a transaction; parse/write/cancel failures retain old contents. [Checks](../current/VALIDATION.md) |
| Save writes | Failures could truncate a file or lose pending writes | Existing non-truncating access is preferred, failures are reported and pending work can be retried. Some provider fallbacks retain limits. [Checks](../current/VALIDATION.md) |
| NAND save replacement | Failed replacement could leave the previous generation inconsistent | Staging, rollback and recovery preserve the previous generation in tested failure cases. [Before/after](../current/bugs/core-nand-rename-fault.md) |
| ROM library | Errors could leave scanning active or mutate lists already shown | Scans are serialized, state returns to idle on failure and emitted lists remain stable. [Evidence](../current/FEATURES.md) |
| Input, audio and display | Interrupted input, source changes and renderer failure could leave stale state | Session ownership, input release, bounded microphone samples and actual-renderer fallback are corrected. [Evidence](../current/bugs/README.md) |
| Files and native state | Some sizes, indices and work requests reached native consumers unchecked | Input limits and state validation reject affected paths before buffer access or unbounded work. [Individual details](../current/security/README.md) |

The finding register counts reports separately from underlying causes. Proof levels distinguish source analysis, focused regression tests and Android execution. These fixes do not establish that every game or device is free of defects.

## Installation and data preservation

An APK update preserves an existing installation only when Android accepts its package name, signer and version. Public UD Nightly follows upstream's `.nightly` application ID, but its certificate belongs to this fork. It cannot update Nightly signed by the original author. The earlier Thor package `.nightly.perf` needs its own matching update.

The persistent UD release certificate's SHA-256 fingerprint is `832a0223e29802245c0e9f8ca24c8358e7d21cfe0dbea347845fda751f950d86`. Release notes must identify the exact APK digest and certificate; verify both before installing.

Use this fork's [release downloads](https://github.com/Umberto-DEV/melonDS-android/releases) for UD updates. The inherited in-app update checker follows the original project and does not distribute fork-signed updates. An official APK cannot replace the UD signer; it also has a different package from the legacy `.nightly.perf` installation.

For a supported same-package, same-signer update:

1. Complete an in-game save and close the game normally.
2. Back up current raw saves, savestates, settings, layouts, cheat data and firmware/NAND that may be written. Verify that copies are readable and match current originals.
3. Check the release APK's checksum, package, signing fingerprint and version code. Keep the installed app and its data.
4. Install the matching update in place. Compare the library, settings, cheat selections and document access, then test on a named working ROM/save copy before continuing original progress.

Never uninstall or clear app data to make a mismatched update install. A differently named package has separate private databases and permissions. Export/import across packages is a separate migration and must be tested; document permissions may need to be granted again.

A source patch applies to documented app/core revisions. It does not modify an installed APK or preserve the original author's signature. The author can review the patch, build it and sign an official update with their own key.

[Public release identities and Android checks](../current/RELEASE.md) · [Current public-package execution and limits](../current/POST-RELEASE-SMOKE.md)

## Contributor and issue status

Selected contributor work is adapted with attribution. The [issue/PR coverage register](../current/ISSUE-COVERAGE.csv) records links and the exact scope of each adaptation. Locally corrected code, a closed upstream issue and a merged PR are different states. Partial DSi HOME, microphone, casting and game-specific reports are not claimed fully resolved.
