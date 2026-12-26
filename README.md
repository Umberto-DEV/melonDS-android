# melonDS Android UD Nightly

UD Nightly is an independent fork of [Rafael Caetano’s Android port](https://github.com/rafaelvcaetano/melonDS-android) of [melonDS](https://melonds.kuribo64.net/), the Nintendo DS and DSi emulator.

**UD Nightly 2.2.1/56** fixes an issue where launching a game from ES-DE with
melonDS closed could leave you looking at a new game instead of your save.
When Android exposes the same ROM through two different paths, melonDS can
now match the file to your library entry and use its save location.
[ES-DE setup and troubleshooting](docs/user-guide/ES-DE.md)

**Updating from UD 2.2?** Install 2.2.1 manually from this fork.
Starting with 2.2.1, the public UD build checks this fork for newer releases.
You can turn that off in **Settings → General → Check for updates**.

[Latest release and complete ZIP](https://github.com/Umberto-DEV/melonDS-android/releases/latest) · [Latest APK](https://github.com/Umberto-DEV/melonDS-android/releases/latest/download/app-gitHub-nightly-release.apk) · [SHA-256 checksums](https://github.com/Umberto-DEV/melonDS-android/releases/latest/download/DOWNLOADS-SHA256SUMS)

Check the release title before downloading. The source on `main` can be ahead
of the published APK. The APK includes the [Android core](https://github.com/Umberto-DEV/melonDS-android-lib/commit/0301a8a40a0808551c7ed4031d3c023d890025ec).
If you already use the official Nightly, keep it installed and use the
[Dev build](#building) to try this fork alongside it. The two release APKs
use different signing keys.

[Install or update](#install-or-update) · [Player guide](docs/user-guide/UD-NIGHTLY.md) · [Builds and test results](docs/current/RELEASE.md) · [Changes and credits](docs/current/FEATURES.md)

<a id="what-is-new-compared-with-official-nightly"></a>
## What's new

The original comparison starts from official app `c42995ca` and core `431ab4bd`. Current source integrates official `909647ba`, including [Benjamin BONVARLET/Komalis's RTC PR #1664](https://github.com/rafaelvcaetano/melonDS-android/pull/1664), archive notices and the update installer. [Features and contributor provenance](docs/current/FEATURES.md) distinguish upstream work, adapted patches and UD implementations; [upstream reconciliation](docs/current/UPSTREAM.md) records the source checks.

- **Guided BIOS and firmware setup.** Select a folder, see separate DS/DSi results and retry a failed copy before adopting its files. UD implementation; existing firmware requirements still apply. [Setup details](docs/user-guide/UD-NIGHTLY.md#bios-and-firmware-setup) · [Implementation](https://github.com/Umberto-DEV/melonDS-android/commit/db986311)
- **Firmware Wi-Fi controls.** Edit three connection slots, names and DNS settings; enable or disable slots from the pause menu. UD implementation; successful configuration does not establish game/server connectivity. [Connection settings](docs/user-guide/UD-NIGHTLY.md#online-connection-settings) · [Implementation](https://github.com/Umberto-DEV/melonDS-android/commit/0b5810e1)
- **Cheat search and grouped choices.** Use the integrated official toolbar search or UD folder search. Plain toolbar results support toggle/edit/delete; selector results open an explicit picker. Finding an option does not enable it. Supported families provide species, level, nature and starter choices. Search adapts and extends [takanuva15's #1677](https://github.com/rafaelvcaetano/melonDS-android/pull/1677); grouped selectors are UD work. The supported Sacred Gold Plus profile retains its in-game L+R encounter toggle; compatibility depends on the exact ROM/code set. DAT support already existed upstream. [Cheat guide](docs/user-guide/UD-NIGHTLY.md#cheat-search-and-import) · [Selector scope and UI checks](docs/current/FEATURES.md)
- **Settings and layout backup access.** Expose the existing upstream backup manager, validate restored values and refresh controller settings. This retains the original implementation and addresses the access requested in [#264](https://github.com/rafaelvcaetano/melonDS-android/issues/264). [Backup and restore](docs/user-guide/UD-NIGHTLY.md#settings-and-controls)
- **Remove one library entry.** The ROM details page can forget a selected entry and its per-game settings/history while keeping ROMs, saves, cheats and other entries. The confirmation identifies its exact URI. A file still present can be rediscovered by a later scan. Included in current UD Nightly; selected-entry removal and cold persistence passed on the named ARM64 emulator and Thor candidates. [Behavior, regression tests and limits](docs/current/bugs/library-entry-removal.md)
- **Combination hotkeys and hold to fast-forward.** Adapt [WailAbou's #1606](https://github.com/rafaelvcaetano/melonDS-android/pull/1606) and [#1608](https://github.com/rafaelvcaetano/melonDS-android/pull/1608), with interrupted-input controls. Optional fast-forward mute adapts [dysprosium's #1625](https://github.com/rafaelvcaetano/melonDS-android/pull/1625); it is a listening option, not an audio-fidelity fix. [Controls](docs/user-guide/UD-NIGHTLY.md#settings-and-controls)
- **External launches and sleep/lid handling.** Adapt [N3MI-DG's #1648](https://github.com/rafaelvcaetano/melonDS-android/pull/1648) and [DLCSharp's #1589](https://github.com/rafaelvcaetano/melonDS-android/pull/1589), with selected lifecycle fixes from [corigne's #1666](https://github.com/rafaelvcaetano/melonDS-android/pull/1666). Complete recovery after process death is not claimed. [Adaptation scope](docs/current/FEATURES.md)
- **Optional forward-only clock correction.** Resume synchronization is now upstream via Benjamin BONVARLET/Komalis's [#1664](https://github.com/rafaelvcaetano/melonDS-android/pull/1664). UD honors a previous clock sync choice in the same settings file. Sync defaults to off and only advances a clock that is at least 30 seconds behind. [Policy and limits](docs/current/bugs/rtc-resume.md)

DS/DSi emulation, OpenGL/Compute rendering, high-resolution 3D, DAT import and the underlying backup manager retain their upstream authorship. The [core overview](https://github.com/Umberto-DEV/melonDS-android-lib#whats-new) describes the optional hostname-override API and shared-core changes; the firmware Wi-Fi editor does not call that API.

## Screenshots

These are actual UD Nightly 2.1.8 screens on an Android 15 emulator, using synthetic data. The cheat examples remain disabled. [Capture identity and checksums](docs/images/ud-nightly/provenance.json)

| Guided BIOS setup | Cheat search | Level selector |
| --- | --- | --- |
| ![Guided BIOS setup instructions](docs/images/ud-nightly/guided-bios-setup.png) | ![Search results for Level in synthetic cheats](docs/images/ud-nightly/cheat-search.png) | ![Level choices with level-specific search text](docs/images/ud-nightly/cheat-level-selector.png) |

| Species selector | Firmware connection slots |
| --- | --- |
| ![Species choices in a synthetic cheat database](docs/images/ud-nightly/cheat-species-selector.png) | ![Editable second and third firmware Wi-Fi slots](docs/images/ud-nightly/wfc-slots.png) |

## Bug fixes

Each dossier records the affected path, before/after behavior, source identity, tests and limits. **High/Medium/Low** below reproduce the linked security record's rating; other impact labels describe functional consequences without assigning a security score. Historical test results apply to their named candidates, not every later build.

| Correction | Impact | Evidence and remaining limits |
| --- | --- | --- |
| Keep pending save writes after an I/O failure; report failure and permit retry. | Progress loss risk | [SaveManager/file-mode tests and raw-save checks](docs/current/bugs/save-write-retry.md). Some SAF fallback providers can still truncate; this is not universal atomic replacement. |
| Preserve the previous cheat database during failed/cancelled XML or DAT import; read fragmented input completely and stop at invalid offsets/EOF. | Database loss, hang | [C1/C2 before/after and JVM/ART/SQLite checks](docs/current/bugs/cheat-import-transaction.md). Provider cancellation has the documented cooperation limits. |
| Reject incomplete BIOS/TMD files and clean up failed NAND imports before adopting them. | Invalid data adoption | [N1/N2 reproductions](docs/current/bugs/nand-import-integrity.md) and [setup lifecycle/SAF checks](docs/current/bugs/bios-guided-copy.md). DSi HOME and logical quota remain separate. |
| Saturate amplified microphone samples and keep capture cursors with their owning buffers; serialize source/session changes. | Distorted input, crash | [A1/A2 numeric and lifecycle controls](docs/current/bugs/microphone-saturation.md), [concurrency evidence](docs/current/bugs/microphone-concurrency.md). Physical microphone sensitivity and Bluetooth are not certified. |
| Release interrupted touches/controller state, update stationary multi-touch coordinates and restore both DS screens after display disconnect. | Stuck input, missing display | [D1/I1 JVM/Android regressions](docs/current/bugs/touch-pointer-transition.md). New casting controls, hardware display behavior and input latency are not established. |
| Handle failed audio opens/resume, renderer fallback and session teardown with explicit ownership. | Crash, silent or blank output | [Lifecycle/renderer controls](docs/current/bugs/renderer-fallback.md). Component/AVD evidence does not close every driver-specific resume report. |
| Serialize scans, persist the newly selected sort order, load icons independently and bound 7z heap use/archive traversal. | Crash, blocked library, wrong ordering | [Library/archive/sort controls](docs/current/bugs/library-scan.md). Oversized archives may need manual extraction. Current source also integrates the upstream [#1524](https://github.com/rafaelvcaetano/melonDS-android/pull/1524) heap/OOM handling and extraction-failure notices while retaining the fork's tighter budgets. [Source reconciliation](docs/current/UPSTREAM.md). |
| Remove a selected obsolete ROM entry without resetting the library; serialize removal with scanning and persist the retained entries atomically. | Stale entries, missing selective cleanup | [Library-entry dossier](docs/current/bugs/library-entry-removal.md): three initial RED failures plus two invalidation regressions; 16 focused and 355 full JVM/API tests passed. Exact-candidate updates, native UI removal and cold persistence passed within the recorded emulator/Thor coverage; provider faults and power-loss durability remain unproven. |
| Keep selector actions visible with large text and the keyboard; use option-specific labels and a single radio action. | Clipped or misleading controls | [UI regressions/captures](docs/current/bugs/selector-layout.md) · [Final release selector labels](docs/current/bugs/selector-labels.md). These correct fork-added UI; spoken TalkBack and physical gamepad acceptance remain separate. |
| Check ROM sizes, cache destinations and derived save names before access. | Medium: storage exhaustion or file overwrite | [Cache-size case](docs/current/security/README.md#occ_9423bc5a581f219396ba5434) · [Save-name case](docs/current/security/README.md#occ_198b7bfed24d33a6f5a9703a). Per-case source/regression evidence does not certify every provider. |
| Accept granted external-launch URIs instead of trusting serialized ROM authority; reject malformed/null launch fields. | High: unintended file access; Low: launch crash | [Authority boundary](docs/current/security/README.md#occ_0ead515f26677112d1f828d6) · [Malformed launch](docs/current/security/README.md#occ_a58108db986cc45682121731). Scoped-storage restrictions still apply. |
| Disable unauthenticated DSiWare metadata sources by default and require the validated transport/size contract. | Medium: untrusted metadata adoption | [Transport correction and proof](docs/current/security/README.md#occ_7912862fc50149068674e372). This does not authenticate arbitrary title content or provide a production metadata service. |
| Bound imported cheat data and validate restored settings/firmware before adopting them. | Medium/Low: allocation or startup failure; High at the firmware/native boundary | [Cheat allocation](docs/current/security/README.md#occ_bc26e0f9273443d666f51fd1) · [Settings](docs/current/security/README.md#occ_1211210d24906e23b17d51f2) · [Firmware](docs/current/security/README.md#occ_3b5415742d7ddbfad77786f5). Dynamic evidence varies by card. |
| Validate savestate length and state invariants, restoring the previous state when load fails. | Medium/High: allocation, partial state or native memory access | [Length](docs/current/security/README.md#occ_4ab7c23e479f23f205e15b1f) · [Rollback](docs/current/security/README.md#occ_277d6d22695d3f279a0df1f1) · [Invariants](docs/current/security/README.md#occ_54a7deb0ad08a3fafebc1726). Old savestate/game compatibility remains bounded to the tested inputs. |
| Release JNI references/string leases and retain NAND enumeration ownership; handle provider write exceptions. | Medium/Low: resource exhaustion, lifetime or failed save retry | [JNI](docs/current/security/README.md#occ_a28be96fd4601332ade34084) · [NAND lifetime](docs/current/security/README.md#occ_95f95be3047a6de20473771d) · [Save exceptions](docs/current/security/README.md#occ_b8800026c2c1514ac6cf77e3). Tests retain their ART/component distinctions. |
| Keep RetroAchievements credentials out of URL logs/platform backup; bound responses and close retry resources. | Medium/Low: credential exposure or resource exhaustion | [Logging](docs/current/security/README.md#occ_f39613af9fae3c25d83a0055) · [Backup](docs/current/security/README.md#occ_6cb1c55ef7aff5b4986102aa) · [Responses](docs/current/security/README.md#occ_f49486b60787daa20317b351). These do not fix game-specific achievement rules. |
| Preserve the native DS pixel grid for LCD/scanline filters and stop dispatching resume for a stopped session. | Visual error, invalid lifecycle callback | [LCD/scanline grid correction](docs/current/bugs/lcd-scanline-grid.md) · [Eight resume RED/GREEN cases](docs/current/bugs/rtc-resume.md). The current release includes the resume guard. |
| Pin CI dependencies and restrict signing/publication to the intended repository/event. | Low: release dependency integrity | [Repository correction](docs/current/security/README.md#occ_dec38863aa79dfd2f944a501). External release-environment/tag controls remain unverified. |
| Recover failed NAND save replacement; correct JIT ownership/literals, cartridge/peripheral bounds and cheat work limits. | Data integrity, native memory safety, hang | [Shared-core bug dossiers](https://github.com/Umberto-DEV/melonDS-android-lib#bug-fixes), with separate host/Android evidence and compatibility limits. |

The [complete finding index](docs/current/security/README.md) contains 35 + 66 **occurrences**, not 101 independent bugs. The register records 97 occurrences with code corrections, two with repository corrections but unverified external controls, one Android-not-applicable case and one informational reconciliation. A source correction, an individually reproduced failure and a passing aggregate suite are different evidence levels.

The [issue and PR coverage register](docs/current/ISSUE-COVERAGE.csv) distinguishes complete local fixes, partial coverage and work not integrated. A fix in this fork does not close an upstream issue or merge another contributor's PR.

## Install or update

Save in-game and back up your saves, settings, layouts, cheats and system
files first. Check the APK against `DOWNLOADS-SHA256SUMS` from the same
[release](https://github.com/Umberto-DEV/melonDS-android/releases/latest).

| Your installation | What to do |
| --- | --- |
| First UD install | Install the standalone APK and grant access to your game and system files. |
| Public UD Nightly, including 2.2/55 | Open the new UD APK and choose **Update**. Keep the existing app, files and folder permissions. Get UD updates from this fork. |
| Official Nightly | Keep the official app. The UD release shares its package ID but uses a different signing key. Use **melonDS Nightly Dev** with copies of your files for testing. |
| Local profiling or debug build | Update only with a build signed for that same package. Check the package ID, since the Nightly profiling and release builds share a launcher name. |

If Android refuses the update, stop and check the package and certificate.
Keep your app data intact. The UD release package is `me.magnum.melonds.nightly`
and its signing certificate SHA-256 is `832a0223e29802245c0e9f8ca24c8358e7d21cfe0dbea347845fda751f950d86`.
[Installation and data preservation](docs/user-guide/UD-NIGHTLY.md#installation-and-data-preservation)

The complete ZIP includes the same APK, recursive source, [source patches](docs/user-guide/SOURCE-PATCHES.md),
licenses and build details. Supply your own game and system files. The source
includes the upstream freely redistributable BIOS replacement and its license.

## Supported behavior and limits

DS/DSi emulation, supported ROM archives and the existing renderers remain available. Local multiplayer, DSi SD-card support, new casting controls and broad device-specific compatibility are not claimed by these changes. Online settings do not guarantee that a game, access point or community server will connect.

Testing includes JVM/API checks, native sanitizers, Android native tests on ARM64 4 KiB and 16 KiB environments, and real-app tests on Android emulators. Physical-device results and skipped checks are recorded separately in the [verification reports](docs/maintenance/README.md). Test success does not certify every game, Android version or device. No measured battery, CPU, GPU, RAM or frame-rate improvement is claimed without a corresponding comparison.

## Building

Both fork repositories use `main`. The app pins the exact core revision as a Git submodule and compiles it into the APK; end users do not install the core separately.

```sh
git clone --recurse-submodules --branch main https://github.com/Umberto-DEV/melonDS-android.git
cd melonDS-android
sh ./gradlew :app:assembleGitHubNightlyDebug
```

GitHub's automatic source ZIP does not contain submodule contents. The complete source ZIP inside the UD distribution ZIP includes the pinned dependencies; extract it and build from its `source/` directory. In an existing checkout, use `git submodule update --init --recursive`; do not use `--remote` when reproducing a pinned build. The debug build has a separate `.dev` ID and is not the release update.

Use Java 21 and the SDK, NDK and CMake versions declared by the project. Release builds use `:app:assembleGitHubNightlyRelease` and require an owner-controlled signing key configured in untracked `local.properties`:

```properties
MELONDS_KEYSTORE=/path/to/keystore
MELONDS_KEYSTORE_PASSWORD=<store password>
MELONDS_KEY_ALIAS=<key alias>
MELONDS_KEY_PASSWORD=<key password>
```

Keep signing material and passwords out of Git, artifacts and logs. Published UD updates must preserve their signing identity.

## Credits and license

Rafael Caetano maintains the upstream Android port; melonDS and its contributors provide the core. This fork preserves their licenses and credits. Adapted app work includes takanuva15 (cheat search), WailAbou (hotkeys and hold to fast-forward), dysprosium (fast-forward mute), N3MI-DG (external launches), DLCSharp (sleep/lid behavior), selected fixes by corigne, and Benjamin BONVARLET/Komalis (RTC PR #1664). The evidence documents retain the corresponding PR links and scope.

See [LICENSE](LICENSE), the [core contributor guide](https://github.com/Umberto-DEV/melonDS-android-lib/blob/main/CONTRIBUTING.md) and the original projects for licensing and contributor information. Game and system files are not distributed here.
