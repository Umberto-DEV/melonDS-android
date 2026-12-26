package me.magnum.melonds.ui.emulator

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.DocumentsContract
import android.view.accessibility.AccessibilityNodeInfo
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.ViewModelProvider
import androidx.preference.PreferenceManager
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.gson.Gson
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import me.magnum.melonds.MelonDSApplication
import me.magnum.melonds.R
import me.magnum.melonds.common.BiosGuidedSetupTestProvider
import me.magnum.melonds.common.romprocessors.NdsRomFileProcessor
import me.magnum.melonds.di.DatabaseModule
import me.magnum.melonds.domain.model.Cheat
import me.magnum.melonds.domain.model.CheatFolder
import me.magnum.melonds.domain.model.Game
import me.magnum.melonds.domain.model.rom.Rom
import me.magnum.melonds.domain.model.rom.config.RomConfig
import me.magnum.melonds.domain.repositories.CheatsRepository
import me.magnum.melonds.domain.repositories.RomsRepository
import me.magnum.melonds.impl.RoomCheatsRepository
import me.magnum.melonds.impl.dtos.rom.RomDto
import me.magnum.melonds.impl.emulator.SramProvider
import me.magnum.melonds.ui.emulator.model.EmulatorState
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Opt-in, fresh disposable AVD only. The test owns its entire .dev sandbox. */
@RunWith(AndroidJUnit4::class)
class FrontendLaunchTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = ApplicationProvider.getApplicationContext<MelonDSApplication>()
    private val testPackage = instrumentation.context.packageName
    private val authority = "$testPackage.bios-guided-fixture"
    private val control = Uri.parse("content://$authority")
    private val roots = mutableListOf<String>()
    private val processor = NdsRomFileProcessor(app, app.uriHandler)
    private val name = "Città di prova.nds"

    private data class Fixture(val rom: Rom, val save: Uri, val bytes: ByteArray, val alias: Uri)

    private fun fixture(homebrew: ByteArray, marker: Int, mode: String = "normal"): Fixture {
        val registration = app.contentResolver.call(control, "fixture-register", mode, Bundle().apply {
            putString("name", name)
            putByteArray("bytes", homebrew)
        })
        val id = requireNotNull(registration?.getString("id"))
        roots.add(id)
        val tree = requireNotNull(DocumentFile.fromTreeUri(app, DocumentsContract.buildTreeDocumentUri(authority, id)))
        val document = requireNotNull(tree.findFile(name))
        val rom = Rom("Fixture", "Homebrew", name, document.uri, tree.uri,
            RomConfig(customName = "Partita $marker"), isDsiWareTitle = false, retroAchievementsHash = "")
        val alias = Uri.parse("content://$testPackage.frontend-fixture").buildUpon()
            .appendPath(DocumentsContract.getDocumentId(document.uri)).appendPath(name).build()
        val save = requireNotNull(tree.createFile("application/octet-stream", "Città di prova.sav"))
        val bytes = ByteArray(8192) { (it + marker).toByte() }
        requireNotNull(app.contentResolver.openOutputStream(save.uri)).use { it.write(bytes) }
        return Fixture(rom, save.uri, bytes, alias)
    }

    private fun launch(uri: Uri, read: Boolean = true) = Intent(app, EmulatorActivity::class.java).apply {
        action = "${app.packageName}.LAUNCH_ROM"
        data = uri
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION
        if (read) addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    @Test(timeout = 60000)
    fun coldAndWarmFrontendIntentsPreserveDocumentIdentity() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("frontendLaunch") == "true" && args.getString("dedicatedFixtureAvd") == "true")
        check(app.packageName == "me.magnum.melonds.nightly.dev" && Build.HARDWARE in setOf("ranchu", "goldfish"))
        val cache = File(app.filesDir, "rom_data.json")
        check(!cache.exists() || cache.readText().trim() == "[]") { "Requires a fresh test sandbox" }
        check(!File(app.filesDir, "rom_data.json.bak").exists())
        check(app.settingsRepository.getRomSearchDirectories().isEmpty())
        val homebrew = instrumentation.context.assets.open("fallback-homebrew.nds").use { it.readBytes() }
        assertEquals("e298b528668165047d8bb4d7dfa0df038ddb9a6d91289b6f7a84b55e8b2bd5f4",
            MessageDigest.getInstance("SHA-256").digest(homebrew).joinToString("") { "%02x".format(it) })
        val saf = BiosGuidedSetupTestProvider.GrantReceiver::class.java
        val frontend = FrontendAliasProvider.GrantReceiver::class.java
        grant(saf, BiosGuidedSetupTestProvider.GrantReceiver.GRANT)
        try {
            val a = fixture(homebrew, 1, mode = "frontend-move")
            val b = fixture(homebrew, 2)
            assertEquals(android.content.pm.PackageManager.PERMISSION_DENIED,
                app.checkUriPermission(a.alias, android.os.Process.myPid(), android.os.Process.myUid(),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION))
            grant(frontend, "grant")
            assertEquals(android.content.pm.PackageManager.PERMISSION_GRANTED,
                app.checkUriPermission(a.alias, android.os.Process.myPid(), android.os.Process.myUid(),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION))
            // Deliberately put the wrong homonym first. The content is also identical.
            cache.writeText(Gson().toJson(listOf(b.rom, a.rom).map { RomDto.fromModel(it) }))
            check(PreferenceManager.getDefaultSharedPreferences(app).edit()
                .putBoolean("use_custom_bios", false).putString("console_type", "ds")
                .putBoolean("enable_jit", false).putBoolean("show_bios", false)
                .putString("video_renderer", "software").putString("video_internal_resolution", "1")
                .putBoolean("enable_rewind", false).putBoolean("sound_enabled", false)
                .putString("mic_source", "none").putBoolean("use_rom_dir", true)
                .putBoolean("cheats_enabled", true).commit())
            val enabled = seedCheat(a.rom)
            val cold = launch(a.alias)
            assertEquals(0x10010001, cold.flags)
            ActivityScenario.launch<EmulatorActivity>(cold).use { scenario ->
                lateinit var vm: EmulatorViewModel
                val received = LinkedBlockingQueue<Intent>()
                scenario.onActivity { activity ->
                    vm = ViewModelProvider(activity)[EmulatorViewModel::class.java]
                    activity.addOnNewIntentListener { received.add(it) }
                }
                try {
                    val first = running(vm, a.rom.uri)
                    verify(vm, a, enabled)
                    fun warm(intent: Intent) {
                        app.startActivity(intent)
                        val actual = requireNotNull(received.poll(5, TimeUnit.SECONDS)) { "No onNewIntent" }
                        assertEquals(intent.action, actual.action)
                        assertEquals(intent.data, actual.data)
                        assertEquals(intent.flags and 1, actual.flags and 1)
                        instrumentation.waitForIdleSync()
                    }
                    warm(launch(b.alias, read = false))
                    assertFalse(dialogVisible())
                    assertSame(first, vm.emulatorState.value)
                    warm(launch(a.alias))
                    // Give the off-main descriptor comparison time to reach the UI.
                    val deadline = SystemClock.elapsedRealtime() + 1500
                    do {
                        assertFalse("Identical document requested a switch", dialogVisible())
                        assertSame(first, vm.emulatorState.value)
                        SystemClock.sleep(60)
                    } while (SystemClock.elapsedRealtime() < deadline)
                    verify(vm, a, enabled)
                    warm(launch(b.alias))
                    await("Distinct homonym requires confirmation") { dialogVisible() }
                    assertSame(first, vm.emulatorState.value)
                    val ok = requireNotNull(instrumentation.uiAutomation.rootInActiveWindow)
                        .findAccessibilityNodeInfosByText(app.getString(R.string.ok))
                        .single { it.isClickable && it.text.toString().equals(app.getString(R.string.ok), true) }
                    assertTrue(ok.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                    running(vm, b.rom.uri)
                    verify(vm, b, enabled)
                    scenario.onActivity {
                        assertSame(vm, ViewModelProvider(it)[EmulatorViewModel::class.java])
                        assertEquals(b.alias, it.intent.data)
                    }
                } finally {
                    scenario.onActivity {
                        // ActivityScenario filters lifecycle callbacks against the initial Intent.
                        // Restore it only after checking the intent of the confirmed switch.
                        it.intent = cold
                        vm.exitEmulator(force = true)
                    }
                }
            }
            for (file in listOf(a, b)) {
                assertArrayEquals(file.bytes, requireNotNull(app.contentResolver.openInputStream(file.save)).use { it.readBytes() })
                val tree = requireNotNull(DocumentFile.fromTreeUri(app, requireNotNull(file.rom.parentTreeUri)))
                assertEquals(listOf(file.save), tree.listFiles().filter { it.name?.endsWith(".sav") == true }.map { it.uri })
            }
        } finally {
            try {
                grant(frontend, "revoke")
                roots.forEach { app.contentResolver.call(control, "fixture-remove", it, null) }
            } finally {
                grant(saf, BiosGuidedSetupTestProvider.GrantReceiver.REVOKE)
            }
        }
    }

    private fun seedCheat(rom: Rom): Cheat {
        val info = requireNotNull(processor.getRomInfo(rom))
        val db = DatabaseModule.provideDatabase(app, setOf(DatabaseModule.provideCustomCheatDatabaseCreationCallback()))
        try {
            val repo = RoomCheatsRepository(app, db)
            return runBlocking {
                withTimeout(5000) {
                    check(repo.getGames().isEmpty())
                    val id = requireNotNull(repo.addCheatDatabase("Fixture").id)
                    val marker = Cheat(null, id, "Fixture", null, "D2000000 00000000", false)
                    val game = repo.addGameCheats(Game(null, "Fixture", info.gameCode, info.headerChecksumString(),
                        listOf(CheatFolder(null, "Fixture", listOf(marker)))))
                    val stored = repo.getAllGameCheats(game).first().single().cheats.single().copy(enabled = true)
                    repo.updateCheatsStatus(listOf(stored))
                    assertEquals(listOf(stored), repo.getRomEnabledCheats(info))
                    stored
                }
            }
        } finally {
            db.close()
        }
    }

    private fun verify(vm: EmulatorViewModel, expected: Fixture, enabled: Cheat) {
        val rom = (vm.emulatorState.value as EmulatorState.RunningRom).rom
        assertEquals(expected.rom.uri, rom.uri)
        assertEquals(expected.rom.parentTreeUri, rom.parentTreeUri)
        assertEquals(expected.rom.config, rom.config)
        assertEquals(expected.save, SramProvider(app.settingsRepository, app.uriHandler).getSramForRom(rom))
        val cheats = field(vm, "cheatsRepository") as CheatsRepository
        val library = field(vm, "romsRepository") as RomsRepository
        val info = requireNotNull(processor.getRomInfo(rom))
        assertTrue(app.settingsRepository.areCheatsEnabled())
        runBlocking {
            withTimeout(5000) {
                assertEquals(listOf(enabled), cheats.getRomEnabledCheats(info))
                val indexed = library.getRoms().first()
                assertEquals(2, indexed.size)
                assertEquals(rom.config, indexed.single { it.uri == rom.uri }.config)
            }
        }
    }

    private fun field(vm: EmulatorViewModel, name: String) =
        EmulatorViewModel::class.java.getDeclaredField(name).apply { isAccessible = true }.get(vm)

    private fun running(vm: EmulatorViewModel, expected: Uri): EmulatorState {
        await("Expected RunningRom for $expected") {
            val state = vm.emulatorState.value
            check(state !is EmulatorState.RomLoadError && state !is EmulatorState.RomNotFoundError) { state.toString() }
            state is EmulatorState.RunningRom && state.rom.uri == expected
        }
        return vm.emulatorState.value
    }

    private fun dialogVisible() = instrumentation.uiAutomation.rootInActiveWindow
        ?.findAccessibilityNodeInfosByText(app.getString(R.string.message_stop_emulation))?.isNotEmpty() == true

    private fun await(message: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 10000
        while (SystemClock.elapsedRealtime() < deadline) {
            if (condition()) return
            SystemClock.sleep(40)
        }
        fail(message)
    }

    private fun grant(receiver: Class<*>, action: String) {
        val done = CountDownLatch(1)
        var result = Activity.RESULT_CANCELED
        val intent = Intent(action).setComponent(ComponentName(testPackage, receiver.name))
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        app.sendOrderedBroadcast(intent, null, object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                result = resultCode
                done.countDown()
            }
        }, Handler(Looper.getMainLooper()), Activity.RESULT_CANCELED, null, null)
        assertTrue(done.await(5, TimeUnit.SECONDS))
        assertEquals(Activity.RESULT_OK, result)
    }
}
